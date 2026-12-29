package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.model.QueueItem
import com.example.model.RepeatMode
import com.example.model.Track
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class PlaybackUiState(
    val queue: List<QueueItem> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val audioEnergy: Float = 0f,
    val beatImpulse: Float = 0f,
    val beatCount: Int = 0,
    val fadeDurationSec: Float = 1.5f,
    val sleepTimerRemainingSec: Int = 0
) {
    val currentTrack: Track?
        get() = queue.getOrNull(currentIndex)?.track
}

/**
 * Контроллер плеера, умной очереди («Играть далее»), плавного затухания (Fade In/Out)
 * и таймера сна с мягким уменьшением громкости.
 */
class AudioPlayerController(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionTickerJob: Job? = null
    private var fadeJob: Job? = null
    private var sleepTimerJob: Job? = null

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val queueItems = mutableListOf<QueueItem>()
    private var isFadingOutToPause = false

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying) AudioEnergyBus.reset()
            updatePositionTicker(isPlaying)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val ctrl = mediaController ?: return
            _state.update {
                it.copy(
                    durationMs = ctrl.duration.takeIf { d -> d > 0 } ?: it.currentTrack?.durationMs ?: 0L,
                    positionMs = ctrl.currentPosition.coerceAtLeast(0L)
                )
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncCurrentIndex()
            // Плавный вход (Fade In) на начале нового трека
            if (_state.value.fadeDurationSec > 0.1f && mediaController?.playWhenReady == true) {
                animateVolume(from = 0.08f, to = 1f, durationMs = (_state.value.fadeDurationSec * 550f).toLong())
            } else {
                mediaController?.volume = 1f
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            val mapped = when (repeatMode) {
                Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                else -> RepeatMode.OFF
            }
            _state.update { it.copy(repeatMode = mapped) }
        }
    }

    init {
        connectToService()
        scope.launch {
            AudioEnergyBus.pulse.collect { pulse ->
                _state.update {
                    it.copy(
                        audioEnergy = pulse.rms,
                        beatImpulse = pulse.beatImpulse,
                        beatCount = pulse.beatCount
                    )
                }
            }
        }
    }

    private fun connectToService() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(context, token).buildAsync()
        controllerFuture?.addListener({
            runCatching {
                mediaController = controllerFuture?.get()?.also { ctrl ->
                    ctrl.addListener(playerListener)
                    syncCurrentIndex()
                    _state.update {
                        it.copy(
                            isPlaying = ctrl.isPlaying,
                            shuffleEnabled = ctrl.shuffleModeEnabled,
                            positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                            durationMs = ctrl.duration.takeIf { d -> d > 0 } ?: 0L
                        )
                    }
                    updatePositionTicker(ctrl.isPlaying)
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun updatePositionTicker(isPlaying: Boolean) {
        positionTickerJob?.cancel()
        if (!isPlaying) return
        positionTickerJob = scope.launch {
            while (isActive) {
                val ctrl = mediaController
                if (ctrl != null) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val dur = ctrl.duration.takeIf { d -> d > 0 } ?: _state.value.currentTrack?.durationMs ?: 0L

                    // Автоматическое плавное затухание в конце трека (перед следующим)
                    val fadeMs = (_state.value.fadeDurationSec * 1000f).toLong()
                    if (!isFadingOutToPause && fadeMs > 300L && dur > fadeMs * 2L &&
                        _state.value.sleepTimerRemainingSec == 0
                    ) {
                        val remaining = dur - pos
                        if (remaining in 0L..fadeMs) {
                            val vol = (remaining.toFloat() / fadeMs.toFloat()).coerceIn(0.05f, 1f)
                            ctrl.volume = vol
                        } else if (fadeJob?.isActive != true && ctrl.volume < 0.99f && pos > fadeMs) {
                            ctrl.volume = 1f
                        }
                    }

                    _state.update { it.copy(positionMs = pos, durationMs = dur) }
                }
                delay(120L)
            }
        }
    }

    private fun animateVolume(
        from: Float,
        to: Float,
        durationMs: Long,
        onComplete: (() -> Unit)? = null
    ) {
        fadeJob?.cancel()
        val ctrl = mediaController ?: return
        if (durationMs <= 80L) {
            ctrl.volume = to.coerceIn(0f, 1f)
            onComplete?.invoke()
            return
        }
        fadeJob = scope.launch {
            val steps = (durationMs / 40L).toInt().coerceAtLeast(4)
            val stepDelay = (durationMs / steps).coerceAtLeast(16L)
            for (i in 0..steps) {
                val t = i.toFloat() / steps.toFloat()
                // Мягкая квадратичная кривая для естественного звучания
                val vol = from + (to - from) * (t * t * (3f - 2f * t))
                ctrl.volume = vol.coerceIn(0f, 1f)
                if (i < steps) delay(stepDelay)
            }
            onComplete?.invoke()
        }
    }

    fun setFadeDurationSec(seconds: Float) {
        _state.update { it.copy(fadeDurationSec = seconds.coerceIn(0f, 5f)) }
    }

    /**
     * Запускает или отменяет таймер сна с плавным затуханием в последние 10 секунд.
     */
    fun setSleepTimerMinutes(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _state.update { it.copy(sleepTimerRemainingSec = 0) }
            if (!isFadingOutToPause) mediaController?.volume = 1f
            return
        }
        val totalSec = minutes * 60
        _state.update { it.copy(sleepTimerRemainingSec = totalSec) }
        sleepTimerJob = scope.launch {
            var remaining = totalSec
            while (remaining > 0 && isActive) {
                delay(1000L)
                remaining--
                _state.update { it.copy(sleepTimerRemainingSec = remaining) }
                // Мягкое затухание громкости за последние 10 секунд до остановки
                if (remaining in 1..10) {
                    mediaController?.volume = (remaining / 10f).coerceIn(0.05f, 1f)
                }
            }
            if (remaining <= 0) {
                mediaController?.pause()
                mediaController?.volume = 1f
                _state.update { it.copy(sleepTimerRemainingSec = 0) }
            }
        }
    }

    private fun syncCurrentIndex() {
        val ctrl = mediaController ?: return
        val idx = ctrl.currentMediaItemIndex
        val validIdx = if (idx in queueItems.indices) idx else -1
        _state.update {
            it.copy(
                queue = queueItems.toList(),
                currentIndex = validIdx,
                durationMs = ctrl.duration.takeIf { d -> d > 0 }
                    ?: queueItems.getOrNull(validIdx)?.track?.durationMs ?: 0L,
                positionMs = ctrl.currentPosition.coerceAtLeast(0L)
            )
        }
    }

    private fun trackToMediaItem(queueId: String, track: Track): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .apply { if (track.artworkUri != null) setArtworkUri(track.artworkUri) }
            .build()

        return MediaItem.Builder()
            .setMediaId(queueId)
            .setUri(track.contentUri)
            .setMediaMetadata(metadata)
            .build()
    }

    fun playTrack(track: Track, contextTracks: List<Track> = listOf(track)) {
        val ctrl = mediaController ?: return
        isFadingOutToPause = false
        val startList = if (contextTracks.any { it.id == track.id }) contextTracks else listOf(track)
        val startIndex = startList.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

        queueItems.clear()
        val mediaItems = startList.map { t ->
            val qItem = QueueItem(queueId = UUID.randomUUID().toString(), track = t)
            queueItems.add(qItem)
            trackToMediaItem(qItem.queueId, t)
        }

        val fadeSec = _state.value.fadeDurationSec
        ctrl.volume = if (fadeSec > 0.1f) 0.05f else 1f
        ctrl.setMediaItems(mediaItems, startIndex, 0L)
        ctrl.prepare()
        ctrl.play()

        if (fadeSec > 0.1f) {
            animateVolume(from = 0.05f, to = 1f, durationMs = (fadeSec * 650f).toLong())
        }

        _state.update {
            it.copy(
                queue = queueItems.toList(),
                currentIndex = startIndex,
                positionMs = 0L,
                durationMs = track.durationMs
            )
        }
    }

    fun playNext(track: Track) {
        val ctrl = mediaController ?: return
        if (queueItems.isEmpty()) {
            playTrack(track)
            return
        }
        val insertIndex = (ctrl.currentMediaItemIndex + 1).coerceIn(0, queueItems.size)
        val qItem = QueueItem(queueId = UUID.randomUUID().toString(), track = track)
        queueItems.add(insertIndex, qItem)
        ctrl.addMediaItem(insertIndex, trackToMediaItem(qItem.queueId, track))
        _state.update { it.copy(queue = queueItems.toList()) }
    }

    fun addToQueue(track: Track) {
        val ctrl = mediaController ?: return
        if (queueItems.isEmpty()) {
            playTrack(track)
            return
        }
        val qItem = QueueItem(queueId = UUID.randomUUID().toString(), track = track)
        queueItems.add(qItem)
        ctrl.addMediaItem(trackToMediaItem(qItem.queueId, track))
        _state.update { it.copy(queue = queueItems.toList()) }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val ctrl = mediaController ?: return
        if (fromIndex !in queueItems.indices || toIndex !in queueItems.indices || fromIndex == toIndex) return
        val moved = queueItems.removeAt(fromIndex)
        queueItems.add(toIndex, moved)
        ctrl.moveMediaItem(fromIndex, toIndex)
        _state.update {
            it.copy(
                queue = queueItems.toList(),
                currentIndex = ctrl.currentMediaItemIndex.coerceIn(-1, queueItems.lastIndex)
            )
        }
    }

    fun removeQueueItem(index: Int) {
        val ctrl = mediaController ?: return
        if (index !in queueItems.indices) return
        queueItems.removeAt(index)
        ctrl.removeMediaItem(index)
        syncCurrentIndex()
    }

    fun removeTrackById(trackId: Long) {
        val ctrl = mediaController
        var i = queueItems.lastIndex
        var removedAny = false
        while (i >= 0) {
            if (queueItems[i].track.id == trackId) {
                queueItems.removeAt(i)
                ctrl?.removeMediaItem(i)
                removedAny = true
            }
            i--
        }
        if (!removedAny) return
        if (queueItems.isEmpty()) {
            if (ctrl != null) {
                clearQueue()
            } else {
                _state.update {
                    PlaybackUiState(
                        shuffleEnabled = it.shuffleEnabled,
                        repeatMode = it.repeatMode,
                        fadeDurationSec = it.fadeDurationSec
                    )
                }
            }
        } else if (ctrl != null) {
            syncCurrentIndex()
        } else {
            _state.update { it.copy(queue = queueItems.toList()) }
        }
    }

    fun skipToQueueItem(index: Int) {
        val ctrl = mediaController ?: return
        if (index !in queueItems.indices) return
        isFadingOutToPause = false
        ctrl.seekToDefaultPosition(index)
        ctrl.play()
        if (_state.value.fadeDurationSec > 0.1f) {
            animateVolume(from = 0.08f, to = 1f, durationMs = (_state.value.fadeDurationSec * 550f).toLong())
        }
        syncCurrentIndex()
    }

    fun clearQueue() {
        val ctrl = mediaController ?: return
        fadeJob?.cancel()
        sleepTimerJob?.cancel()
        isFadingOutToPause = false
        queueItems.clear()
        ctrl.clearMediaItems()
        ctrl.stop()
        ctrl.volume = 1f
        _state.update {
            PlaybackUiState(
                shuffleEnabled = it.shuffleEnabled,
                repeatMode = it.repeatMode,
                fadeDurationSec = it.fadeDurationSec
            )
        }
    }

    fun togglePlayPause() {
        val ctrl = mediaController ?: return
        val fadeMs = (_state.value.fadeDurationSec * 550f).toLong().coerceAtMost(1800L)

        if (ctrl.isPlaying && !isFadingOutToPause) {
            if (fadeMs > 120L) {
                isFadingOutToPause = true
                animateVolume(from = ctrl.volume, to = 0.0f, durationMs = fadeMs) {
                    ctrl.pause()
                    ctrl.volume = 1f
                    isFadingOutToPause = false
                }
            } else {
                ctrl.pause()
            }
        } else {
            isFadingOutToPause = false
            if (ctrl.playbackState == Player.STATE_ENDED && ctrl.mediaItemCount > 0) {
                ctrl.seekTo(0L)
            }
            if (fadeMs > 120L) {
                ctrl.volume = 0.05f
                ctrl.play()
                animateVolume(from = 0.05f, to = 1f, durationMs = fadeMs)
            } else {
                ctrl.volume = 1f
                ctrl.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val ctrl = mediaController ?: return
        ctrl.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun skipNext() {
        val ctrl = mediaController ?: return
        isFadingOutToPause = false
        if (ctrl.hasNextMediaItem()) {
            ctrl.seekToNextMediaItem()
        } else if (queueItems.isNotEmpty()) {
            ctrl.seekToDefaultPosition(0)
        }
    }

    fun skipPrevious() {
        val ctrl = mediaController ?: return
        isFadingOutToPause = false
        if (ctrl.currentPosition > 3500L) {
            ctrl.seekTo(0L)
        } else if (ctrl.hasPreviousMediaItem()) {
            ctrl.seekToPreviousMediaItem()
        } else if (queueItems.isNotEmpty()) {
            ctrl.seekToDefaultPosition(queueItems.lastIndex)
        }
    }

    fun toggleShuffle() {
        val ctrl = mediaController ?: return
        ctrl.shuffleModeEnabled = !ctrl.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val ctrl = mediaController ?: return
        val nextMode = when (ctrl.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        ctrl.repeatMode = nextMode
    }

    fun updateTrackArtwork(trackId: Long, newArtworkUri: Uri) {
        val ctrl = mediaController
        var changed = false
        for (i in queueItems.indices) {
            val item = queueItems[i]
            if (item.track.id == trackId) {
                val updated = item.track.copy(artworkUri = newArtworkUri)
                queueItems[i] = item.copy(track = updated)
                ctrl?.replaceMediaItem(i, trackToMediaItem(item.queueId, updated))
                changed = true
            }
        }
        if (changed) {
            _state.update { it.copy(queue = queueItems.toList()) }
        }
    }

    fun release() {
        positionTickerJob?.cancel()
        fadeJob?.cancel()
        sleepTimerJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        mediaController = null
    }
}
