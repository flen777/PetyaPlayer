package com.example.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.DotDeckApplication
import com.example.MainActivity
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Фоновый сервис воспроизведения на базе AndroidX Media3 (ExoPlayer).
 * Подключает:
 * - `EnergyAudioProcessor` (анализ бита/громкости для Halftone Dot Matrix без микрофона)
 * - `AudioEffectsBus` (встроенный аппаратный Equalizer + BassBoost по `audioSessionId`)
 * - Локальный сбор статистики (`ListeningStatsRepository`)
 * - Мгновенное обновление виджетов на рабочем столе (`WidgetUpdater`)
 */
class PlaybackService : MediaSessionService() {

    companion object {
        const val ACTION_WIDGET_PLAY_PAUSE = "com.example.action.WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_NEXT = "com.example.action.WIDGET_NEXT"
        const val ACTION_WIDGET_PREV = "com.example.action.WIDGET_PREV"
        private const val STATS_TICK_MS = 5000L
        private const val WIDGET_PULSE_TICK_MS = 60L // ~16.6 FPS только когда экран включён
        private const val WIDGET_SCREEN_OFF_POLL_MS = 600L
    }

    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var statsTickerJob: Job? = null
    private var widgetPulseJob: Job? = null
    private var lastRecordedMediaId: String? = null

    private val statsRepo: ListeningStatsRepository?
        get() = (application as? DotDeckApplication)?.container?.statsRepository

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(EnergyAudioProcessor()))
                    .build()
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        AudioEffectsBus.attachToSession(player.audioSessionId)
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                AudioEffectsBus.attachToSession(audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                pushWidgetUpdate(player)
                updateStatsTicker(player, isPlaying)
                updateWidgetPulseTicker(player, isPlaying)
                if (isPlaying) {
                    val item = player.currentMediaItem
                    if (item != null && item.mediaId != lastRecordedMediaId) {
                        recordStarted(item)
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                pushWidgetUpdate(player)
                if (mediaItem != null && (player.isPlaying || player.playWhenReady)) {
                    recordStarted(mediaItem)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                pushWidgetUpdate(player)
            }
        })

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(pendingIntent)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val player = mediaSession?.player
        when (intent?.action) {
            ACTION_WIDGET_PLAY_PAUSE -> {
                if (player != null && player.mediaItemCount > 0) {
                    if (player.isPlaying) player.pause()
                    else {
                        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                        player.play()
                    }
                    pushWidgetUpdate(player)
                }
            }
            ACTION_WIDGET_NEXT -> {
                if (player != null && player.mediaItemCount > 0) {
                    if (player.hasNextMediaItem()) player.seekToNextMediaItem()
                    else player.seekToDefaultPosition(0)
                    pushWidgetUpdate(player)
                }
            }
            ACTION_WIDGET_PREV -> {
                if (player != null && player.mediaItemCount > 0) {
                    if (player.currentPosition > 3500L) player.seekTo(0L)
                    else if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem()
                    else player.seekToDefaultPosition((player.mediaItemCount - 1).coerceAtLeast(0))
                    pushWidgetUpdate(player)
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun recordStarted(item: MediaItem) {
        val meta = item.mediaMetadata
        val title = meta.title?.toString().orEmpty()
        val artist = meta.artist?.toString().orEmpty()
        val trackId = meta.extras?.getLong("track_id", 0L)?.takeIf { it != 0L }
            ?: item.mediaId.hashCode().toLong()
        if (title.isBlank()) return
        lastRecordedMediaId = item.mediaId
        serviceScope.launch {
            statsRepo?.recordTrackStarted(trackId, title, artist)
        }
    }

    private fun updateStatsTicker(player: Player, isPlaying: Boolean) {
        statsTickerJob?.cancel()
        if (!isPlaying) return
        statsTickerJob = serviceScope.launch {
            while (isActive && player.isPlaying) {
                delay(STATS_TICK_MS)
                val item = player.currentMediaItem ?: continue
                val meta = item.mediaMetadata
                val title = meta.title?.toString().orEmpty()
                val artist = meta.artist?.toString().orEmpty()
                val trackId = meta.extras?.getLong("track_id", 0L)?.takeIf { it != 0L }
                    ?: item.mediaId.hashCode().toLong()
                if (title.isNotBlank() && player.isPlaying) {
                    statsRepo?.recordListeningDelta(trackId, title, artist, STATS_TICK_MS)
                }
            }
        }
    }

    private fun updateWidgetPulseTicker(player: Player, isPlaying: Boolean) {
        widgetPulseJob?.cancel()
        if (!isPlaying) return
        val powerManager = getSystemService(PowerManager::class.java)
        widgetPulseJob = serviceScope.launch(Dispatchers.Default) {
            while (isActive) {
                val screenOn = powerManager?.isInteractive ?: true
                if (!screenOn) {
                    delay(WIDGET_SCREEN_OFF_POLL_MS)
                    continue
                }
                val startMs = android.os.SystemClock.elapsedRealtime()
                if (WidgetUpdater.hasAnyWidget(this@PlaybackService)) {
                    val pulse = AudioEnergyBus.pulse.value
                    WidgetUpdater.updatePulseFrame(
                        context = this@PlaybackService,
                        energy = pulse.rms,
                        beatImpulse = pulse.beatImpulse
                    )
                }
                val elapsed = android.os.SystemClock.elapsedRealtime() - startMs
                val waitMs = (WIDGET_PULSE_TICK_MS - elapsed).coerceAtLeast(16L)
                delay(waitMs)
            }
        }
    }

    private fun pushWidgetUpdate(player: Player) {
        val item = player.currentMediaItem
        if (item == null || player.mediaItemCount == 0) {
            WidgetUpdater.clearTrackAndRefresh(this)
            return
        }
        val meta = item.mediaMetadata
        WidgetUpdater.saveAndRefresh(
            context = this,
            title = meta.title?.toString().orEmpty(),
            artist = meta.artist?.toString().orEmpty(),
            isPlaying = player.isPlaying,
            artworkUri = meta.artworkUri?.toString().orEmpty()
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 ||
            player.playbackState == Player.STATE_ENDED
        ) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        widgetPulseJob?.cancel()
        statsTickerJob?.cancel()
        serviceScope.cancel()
        AudioEffectsBus.release()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        AudioEnergyBus.reset()
        WidgetUpdater.saveAndRefresh(this, isPlaying = false)
        super.onDestroy()
    }
}
