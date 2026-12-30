package com.example.ui

import android.content.IntentSender
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.model.AppTab
import com.example.model.CoverArtResult
import com.example.model.DownloadTask
import com.example.model.Playlist
import com.example.model.RemoteTrackResult
import com.example.model.Track
import com.example.model.TrackSortMode
import com.example.model.UiMessage
import com.example.model.sortTracks
import com.example.network.SiteScraperConfig
import com.example.player.AudioEffectsBus
import com.example.player.EqPreset
import com.example.player.EqualizerState
import com.example.player.ListeningStatsSnapshot
import com.example.player.LocalAudioRepository
import com.example.player.PlaybackUiState
import com.example.theme.AccentColorMode
import com.example.theme.AppearanceSettings
import com.example.theme.DotDeckColors
import com.example.theme.VisualizerPreset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SearchSourceMode {
    BUILTIN_PREVIEWS,
    CUSTOM_DONOR_SITE
}

data class CoverPickerState(
    val isOpen: Boolean = false,
    val targetTrack: Track? = null,
    val query: String = "",
    val isLoading: Boolean = false,
    val isApplying: Boolean = false,
    val results: List<CoverArtResult> = emptyList(),
    val error: String? = null
)

/**
 * Предложенная найденная обложка, ожидающая подтверждения пользователя.
 */
data class PendingCoverProposal(
    val track: Track,
    val cover: CoverArtResult,
    val imageBytes: ByteArray
)

/**
 * Прогресс пакетного поиска обложек для всех треков без фото.
 */
data class BatchCoverState(
    val isRunning: Boolean = false,
    val processed: Int = 0,
    val total: Int = 0,
    val updated: Int = 0,
    val currentTitle: String = "",
    val pendingProposal: PendingCoverProposal? = null
)

data class DownloaderState(
    val query: String = "",
    val sourceMode: SearchSourceMode = SearchSourceMode.BUILTIN_PREVIEWS,
    val donorBaseUrl: String = "",
    val directUrl: String = "",
    val isSearching: Boolean = false,
    val results: List<RemoteTrackResult> = emptyList(),
    val error: String? = null
)

class DotDeckViewModel(private val container: AppContainer) : ViewModel() {

    val appearance: StateFlow<AppearanceSettings> = container.themeManager.settings
    val colors: StateFlow<DotDeckColors> = container.themeManager.colors
    val playback: StateFlow<PlaybackUiState> = container.audioPlayerController.state
    val eqState: StateFlow<EqualizerState> = AudioEffectsBus.state
    val downloadTasks: StateFlow<List<DownloadTask>> = container.downloadManager.tasks

    private val _selectedTab = MutableStateFlow(AppTab.LIBRARY)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _libraryFilter = MutableStateFlow("")
    val libraryFilter: StateFlow<String> = _libraryFilter.asStateFlow()

    private val _sortMode = MutableStateFlow(TrackSortMode.DATE_ADDED)
    val sortMode: StateFlow<TrackSortMode> = _sortMode.asStateFlow()

    private val _groupByLetter = MutableStateFlow(true)
    val groupByLetter: StateFlow<Boolean> = _groupByLetter.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _selectedPlaylistId = MutableStateFlow(Playlist.ALL_TRACKS_FILTER)
    val selectedPlaylistId: StateFlow<String> = _selectedPlaylistId.asStateFlow()

    private val _playlistTrackDialogTarget = MutableStateFlow<Track?>(null)
    val playlistTrackDialogTarget: StateFlow<Track?> = _playlistTrackDialogTarget.asStateFlow()

    private val _isCreatePlaylistDialogOpen = MutableStateFlow(false)
    val isCreatePlaylistDialogOpen: StateFlow<Boolean> = _isCreatePlaylistDialogOpen.asStateFlow()

    private val _renamePlaylistTarget = MutableStateFlow<Playlist?>(null)
    val renamePlaylistTarget: StateFlow<Playlist?> = _renamePlaylistTarget.asStateFlow()

    private val _deleteConfirmTrack = MutableStateFlow<Track?>(null)
    val deleteConfirmTrack: StateFlow<Track?> = _deleteConfirmTrack.asStateFlow()

    private val _pendingDeleteIntentSender = MutableStateFlow<IntentSender?>(null)
    val pendingDeleteIntentSender: StateFlow<IntentSender?> = _pendingDeleteIntentSender.asStateFlow()

    private var trackAwaitingSystemDelete: Track? = null

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _hasAudioPermission = MutableStateFlow(false)
    val hasAudioPermission: StateFlow<Boolean> = _hasAudioPermission.asStateFlow()

    private val _isQueueSheetOpen = MutableStateFlow(false)
    val isQueueSheetOpen: StateFlow<Boolean> = _isQueueSheetOpen.asStateFlow()

    private val _isEqualizerSheetOpen = MutableStateFlow(false)
    val isEqualizerSheetOpen: StateFlow<Boolean> = _isEqualizerSheetOpen.asStateFlow()

    private val _isStatsSheetOpen = MutableStateFlow(false)
    val isStatsSheetOpen: StateFlow<Boolean> = _isStatsSheetOpen.asStateFlow()

    private val _stats = MutableStateFlow(ListeningStatsSnapshot())
    val stats: StateFlow<ListeningStatsSnapshot> = _stats.asStateFlow()

    private val _coverPicker = MutableStateFlow(CoverPickerState())
    val coverPicker: StateFlow<CoverPickerState> = _coverPicker.asStateFlow()

    private val _batchCover = MutableStateFlow(BatchCoverState())
    val batchCover: StateFlow<BatchCoverState> = _batchCover.asStateFlow()

    private val _downloader = MutableStateFlow(DownloaderState())
    val downloader: StateFlow<DownloaderState> = _downloader.asStateFlow()

    private val _message = MutableStateFlow<UiMessage?>(null)
    val message: StateFlow<UiMessage?> = _message.asStateFlow()

    private var batchJob: Job? = null
    private var batchDecision: CompletableDeferred<Boolean>? = null

    init {
        container.onLibraryRefreshRequested = { refreshLibrary() }

        // Восстанавливаем сохраненные настройки эквалайзера и URL донора
        viewModelScope.launch {
            val savedEq = container.themePreferences.eqPreferencesFlow.first()
            AudioEffectsBus.restoreFromPreferences(
                enabled = savedEq.enabled,
                presetName = savedEq.presetName,
                bandsCsv = savedEq.bandsCsv,
                bass = savedEq.bassBoost
            )
        }
        viewModelScope.launch {
            container.themePreferences.donorSiteUrlFlow.collect { savedUrl ->
                _downloader.update { it.copy(donorBaseUrl = savedUrl) }
            }
        }
        viewModelScope.launch {
            container.playlistRepository.playlistsFlow.collect { list ->
                _playlists.value = list
            }
        }
        viewModelScope.launch {
            container.statsRepository.statsFlow.collect { snapshot ->
                _stats.value = snapshot
            }
        }
        viewModelScope.launch {
            container.themePreferences.trackSortModeFlow.collect { mode ->
                _sortMode.value = mode
            }
        }
        viewModelScope.launch {
            container.themePreferences.groupByLetterFlow.collect { enabled ->
                _groupByLetter.value = enabled
            }
        }
        // Синхронизируем время затухания (Fade) в контроллер ExoPlayer
        viewModelScope.launch {
            container.themeManager.settings.collect { s ->
                container.audioPlayerController.setFadeDurationSec(s.fadeDurationSec)
            }
        }
        // Автоматически извлекаем цвет фона/акцентов из обложки текущего играющего трека
        viewModelScope.launch {
            playback.collect { p ->
                container.themeManager.onCurrentTrackArtworkChanged(p.currentTrack?.artworkUri)
            }
        }
        refreshLibrary()
    }

    fun setSelectedTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun updateAudioPermission(granted: Boolean) {
        _hasAudioPermission.value = granted
        if (granted) refreshLibrary()
    }

    fun updateLibraryFilter(query: String) {
        _libraryFilter.value = query
    }

    fun setTrackSortMode(mode: TrackSortMode) {
        _sortMode.value = mode
        viewModelScope.launch { container.themePreferences.setTrackSortMode(mode) }
        showMessage("Сортировка: ${mode.label}")
    }

    fun setGroupByLetter(enabled: Boolean) {
        _groupByLetter.value = enabled
        viewModelScope.launch { container.themePreferences.setGroupByLetter(enabled) }
    }

    // ---- Плейлисты и Избранное ----

    fun selectPlaylistFilter(playlistId: String) {
        _selectedPlaylistId.value = playlistId
    }

    fun openCreatePlaylistDialog() { _isCreatePlaylistDialogOpen.value = true }
    fun closeCreatePlaylistDialog() { _isCreatePlaylistDialogOpen.value = false }

    fun openRenamePlaylistDialog(playlist: Playlist) { _renamePlaylistTarget.value = playlist }
    fun closeRenamePlaylistDialog() { _renamePlaylistTarget.value = null }

    fun openAddToPlaylistDialog(track: Track) { _playlistTrackDialogTarget.value = track }
    fun closeAddToPlaylistDialog() { _playlistTrackDialogTarget.value = null }

    fun createPlaylist(name: String, initialTrackId: Long? = null, autoSelect: Boolean = true) {
        viewModelScope.launch {
            val created = container.playlistRepository.createPlaylist(name, initialTrackId)
            _isCreatePlaylistDialogOpen.value = false
            if (created != null) {
                if (autoSelect && initialTrackId == null) {
                    _selectedPlaylistId.value = created.id
                }
                showMessage("Плейлист «${created.name}» создан")
            }
        }
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        viewModelScope.launch {
            container.playlistRepository.renamePlaylist(playlistId, newName)
            _renamePlaylistTarget.value = null
            showMessage("Плейлист переименован")
        }
    }

    fun deletePlaylist(playlist: Playlist) {
        viewModelScope.launch {
            container.playlistRepository.deletePlaylist(playlist.id)
            if (_selectedPlaylistId.value == playlist.id) {
                _selectedPlaylistId.value = Playlist.ALL_TRACKS_FILTER
            }
            showMessage("Плейлист «${playlist.name}» удалён")
        }
    }

    fun toggleTrackInPlaylist(playlistId: String, track: Track) {
        viewModelScope.launch {
            val added = container.playlistRepository.toggleTrackInPlaylist(playlistId, track.id)
            val playlistName = _playlists.value.find { it.id == playlistId }?.name ?: "плейлист"
            showMessage(if (added) "Добавлено в «$playlistName»" else "Убрано из «$playlistName»")
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            val added = container.playlistRepository.toggleFavorite(track.id)
            showMessage(if (added) "«${track.title}» в избранном" else "Убрано из избранного")
        }
    }

    fun removeTrackFromCurrentPlaylist(track: Track) {
        val currentId = _selectedPlaylistId.value
        if (currentId == Playlist.ALL_TRACKS_FILTER) return
        viewModelScope.launch {
            container.playlistRepository.removeTrackFromPlaylist(currentId, track.id)
            showMessage("Трек убран из плейлиста")
        }
    }

    fun playPlaylist(tracksInPlaylist: List<Track>, shuffle: Boolean = false) {
        if (tracksInPlaylist.isEmpty()) return
        val ordered = if (shuffle) tracksInPlaylist.shuffled() else tracksInPlaylist
        container.audioPlayerController.playTrack(ordered.first(), ordered)
        _selectedTab.value = AppTab.PLAYER
    }

    // ---- Удаление треков с устройства ----

    fun requestDeleteTrack(track: Track) {
        _deleteConfirmTrack.value = track
    }

    fun dismissDeleteTrackDialog() {
        _deleteConfirmTrack.value = null
    }

    fun confirmDeleteTrack() {
        val target = _deleteConfirmTrack.value ?: return
        _deleteConfirmTrack.value = null
        viewModelScope.launch {
            when (val res = container.localAudioRepository.deleteTrack(target)) {
                LocalAudioRepository.DeleteTrackResult.Deleted -> finalizeTrackDeleted(target)
                is LocalAudioRepository.DeleteTrackResult.NeedsConfirmation -> {
                    trackAwaitingSystemDelete = target
                    _pendingDeleteIntentSender.value = res.intentSender
                }
                is LocalAudioRepository.DeleteTrackResult.Failed -> {
                    showMessage(res.reason, isError = true)
                }
            }
        }
    }

    fun onSystemDeleteIntentLaunched() {
        _pendingDeleteIntentSender.value = null
    }

    fun onSystemDeleteResult(approved: Boolean) {
        val target = trackAwaitingSystemDelete
        trackAwaitingSystemDelete = null
        if (!approved) {
            if (target != null) showMessage("Удаление отменено")
            return
        }
        if (target != null) {
            viewModelScope.launch { finalizeTrackDeleted(target) }
        }
    }

    private suspend fun finalizeTrackDeleted(track: Track) {
        container.localAudioRepository.deleteCachedCover(track.id)
        container.playlistRepository.removeTrackFromAllPlaylists(track.id)
        container.audioPlayerController.removeTrackById(track.id)
        _tracks.update { list -> list.filterNot { it.id == track.id } }
        showMessage("Трек «${track.title}» удалён")
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            _isScanning.value = true
            val deviceTracks = container.localAudioRepository.loadDeviceTracks()
            val finalList = if (deviceTracks.isEmpty()) {
                container.localAudioRepository.ensureBuiltInSynthSamples()
            } else {
                deviceTracks
            }
            _tracks.value = finalList
            _isScanning.value = false
        }
    }

    // ---- Управление воспроизведением, затуханием и умной очередью ----

    fun playTrack(track: Track) {
        container.audioPlayerController.playTrack(track, filteredTracksSnapshot())
    }

    fun playTrackAndOpenPlayer(track: Track) {
        playTrack(track)
        _selectedTab.value = AppTab.PLAYER
    }

    fun playNext(track: Track) {
        container.audioPlayerController.playNext(track)
        showMessage("«${track.title}» сыграет следующим")
    }

    fun addToQueue(track: Track) {
        container.audioPlayerController.addToQueue(track)
        showMessage("«${track.title}» добавлен в конец очереди")
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) = container.audioPlayerController.moveQueueItem(fromIndex, toIndex)
    fun removeQueueItem(index: Int) = container.audioPlayerController.removeQueueItem(index)
    fun skipToQueueItem(index: Int) = container.audioPlayerController.skipToQueueItem(index)
    fun clearQueue() {
        container.audioPlayerController.clearQueue()
        showMessage("Очередь очищена")
    }

    fun toggleQueueSheet(open: Boolean) { _isQueueSheetOpen.value = open }
    fun toggleEqualizerSheet(open: Boolean) { _isEqualizerSheetOpen.value = open }
    fun toggleStatsSheet(open: Boolean) { _isStatsSheetOpen.value = open }

    fun clearStats() {
        viewModelScope.launch {
            container.statsRepository.clearStats()
            showMessage("Статистика прослушиваний сброшена")
        }
    }

    fun playTrackByIdFromStats(trackId: Long) {
        val found = _tracks.value.find { it.id == trackId }
        if (found != null) {
            _isStatsSheetOpen.value = false
            playTrackAndOpenPlayer(found)
        } else {
            showMessage("Этот трек уже удалён из медиатеки", isError = true)
        }
    }

    fun togglePlayPause() = container.audioPlayerController.togglePlayPause()
    fun seekTo(ms: Long) = container.audioPlayerController.seekTo(ms)
    fun skipNext() = container.audioPlayerController.skipNext()
    fun skipPrevious() = container.audioPlayerController.skipPrevious()
    fun toggleShuffle() = container.audioPlayerController.toggleShuffle()
    fun cycleRepeatMode() = container.audioPlayerController.cycleRepeatMode()

    fun setFadeDurationSec(seconds: Float) {
        container.themeManager.setFadeDurationSec(seconds)
        container.audioPlayerController.setFadeDurationSec(seconds)
    }

    fun setSleepTimerMinutes(minutes: Int) {
        container.audioPlayerController.setSleepTimerMinutes(minutes)
        if (minutes > 0) showMessage("Таймер сна: $minutes мин (с плавным затуханием)")
        else showMessage("Таймер сна выключен")
    }

    // ---- Эквалайзер и BassBoost ----

    fun setEqEnabled(enabled: Boolean) {
        AudioEffectsBus.setEnabled(enabled)
        persistEq()
    }

    fun selectEqPreset(preset: EqPreset) {
        AudioEffectsBus.applyPreset(preset)
        persistEq()
    }

    fun setEqBand(index: Int, normalized: Float) {
        AudioEffectsBus.setBandLevel(index, normalized)
        persistEq()
    }

    fun setBassBoost(strength: Float) {
        AudioEffectsBus.setBassBoost(strength)
        persistEq()
    }

    private fun persistEq() {
        val current = AudioEffectsBus.state.value
        val csv = AudioEffectsBus.exportBandsCsv()
        viewModelScope.launch {
            container.themePreferences.saveEqState(
                enabled = current.enabled,
                presetName = current.activePreset.name,
                bandsCsv = csv,
                bassBoost = current.bassBoost
            )
        }
    }

    // ---- Настройки внешнего вида (обои, динамический цвет от обложки, Dot Matrix) ----

    fun toggleCoverDynamicColor() {
        container.themeManager.toggleCoverDynamicColor()
        val enabled = container.themeManager.settings.value.colorMode == AccentColorMode.AUTO_COVER
        showMessage(
            if (enabled) "Цвет фона и акцентов подстраивается под обложку"
            else "Динамический цвет от обложки выключен"
        )
    }

    fun onWallpaperPicked(uri: Uri) {
        viewModelScope.launch {
            val ok = container.themeManager.saveCustomWallpaperFromPicker(uri)
            if (ok) showMessage("Обои установлены — цвета обновлены через Palette API")
            else showMessage("Не удалось загрузить выбранное изображение", isError = true)
        }
    }

    fun applySampleWallpaper() {
        container.themeManager.applySampleWallpaper()
        showMessage("Включены встроенные обои и авто-цвет Palette")
    }

    fun resetWallpaper() {
        container.themeManager.resetToPureBlack()
        showMessage("Возвращен глубокий черный фон #0A0A0A")
    }

    fun setWallpaperDim(dim: Float) = container.themeManager.updateDim(dim)
    fun setWallpaperBlur(blur: Float) = container.themeManager.updateBlur(blur)
    fun setColorMode(mode: AccentColorMode) = container.themeManager.setColorMode(mode)
    fun setManualAccent(color: Color) = container.themeManager.setManualAccent(color)
    fun setManualAccentHex(hex: String): Boolean {
        val ok = container.themeManager.setManualAccentHex(hex)
        if (!ok) showMessage("Некорректный HEX (пример: #FF3B30)", isError = true)
        return ok
    }
    fun setDotMatrixEnabled(enabled: Boolean) = container.themeManager.setDotMatrixEnabled(enabled)
    fun setDotMatrixDensity(density: Float) = container.themeManager.updateDotMatrixDensity(density)
    fun setDotMatrixIntensity(intensity: Float) = container.themeManager.updateDotMatrixIntensity(intensity)
    fun setDotMatrixReactToMusic(react: Boolean) = container.themeManager.setDotMatrixReactToMusic(react)
    fun setVisualizerPreset(preset: VisualizerPreset) = container.themeManager.setVisualizerPreset(preset)
    fun cycleVisualizerPreset() {
        container.themeManager.cycleVisualizerPreset()
        val label = container.themeManager.settings.value.visualizerPreset.label
        showMessage("Визуализация: $label")
    }

    // ---- Одиночный и пакетный поиск обложек (iTunes Search API + jaudiotagger) ----

    fun openCoverPicker(track: Track) {
        val defaultQuery = buildCoverQuery(track)
        _coverPicker.value = CoverPickerState(isOpen = true, targetTrack = track, query = defaultQuery)
        searchCovers(defaultQuery)
    }

    fun closeCoverPicker() { _coverPicker.value = CoverPickerState(isOpen = false) }
    fun updateCoverQuery(query: String) { _coverPicker.update { it.copy(query = query) } }

    fun searchCovers(explicitQuery: String? = null) {
        val q = (explicitQuery ?: _coverPicker.value.query).trim()
        if (q.isBlank()) return
        viewModelScope.launch {
            _coverPicker.update { it.copy(isLoading = true, error = null) }
            container.itunesCoverRepository.searchCovers(q).fold(
                onSuccess = { list -> _coverPicker.update { it.copy(isLoading = false, results = list, error = null) } },
                onFailure = { err -> _coverPicker.update { it.copy(isLoading = false, error = err.localizedMessage ?: "Ошибка сети") } }
            )
        }
    }

    fun applyCoverArt(cover: CoverArtResult) {
        val target = _coverPicker.value.targetTrack ?: return
        viewModelScope.launch {
            _coverPicker.update { it.copy(isApplying = true, error = null) }
            container.itunesCoverRepository.downloadCoverBytes(cover.highResUrl).fold(
                onSuccess = { bytes ->
                    container.id3ArtworkEmbedder.saveAndEmbedArtwork(target, bytes).fold(
                        onSuccess = { outcome ->
                            applyArtworkToTrackAndTheme(target.id, outcome.newArtworkUri)
                            _coverPicker.value = CoverPickerState(isOpen = false)
                            showMessage(outcome.statusMessage)
                        },
                        onFailure = { e -> _coverPicker.update { it.copy(isApplying = false, error = e.localizedMessage) } }
                    )
                },
                onFailure = { e -> _coverPicker.update { it.copy(isApplying = false, error = e.localizedMessage) } }
            )
        }
    }

    /**
     * Пакетный поиск обложек для всех треков, у которых действительно нет обложки.
     * Перед установкой каждой найденной обложки показывает её превью и спрашивает
     * пользователя: «Поставить» или «Пропустить».
     */
    fun startBatchCoverSearch() {
        if (_batchCover.value.isRunning) return

        batchJob = viewModelScope.launch {
            val allTracks = _tracks.value
            val missing = withContext(Dispatchers.IO) {
                allTracks.filter { track ->
                    !container.localAudioRepository.hasRealArtwork(track)
                }
            }
            if (missing.isEmpty()) {
                showMessage("У всех треков уже есть обложки")
                return@launch
            }

            _batchCover.value = BatchCoverState(isRunning = true, processed = 0, total = missing.size, updated = 0)
            var updatedCount = 0

            missing.forEachIndexed { idx, track ->
                _batchCover.update { it.copy(processed = idx, currentTitle = track.title, pendingProposal = null) }
                val query = buildCoverQuery(track)
                val cover = container.itunesCoverRepository.searchCovers(query).getOrNull()?.firstOrNull()
                if (cover != null) {
                    val bytes = container.itunesCoverRepository.downloadCoverBytes(cover.highResUrl).getOrNull()
                    if (bytes != null) {
                        val decisionDeferred = CompletableDeferred<Boolean>()
                        batchDecision = decisionDeferred
                        _batchCover.update {
                            it.copy(
                                pendingProposal = PendingCoverProposal(
                                    track = track,
                                    cover = cover,
                                    imageBytes = bytes
                                )
                            )
                        }
                        val accepted = decisionDeferred.await()
                        batchDecision = null
                        _batchCover.update { it.copy(pendingProposal = null) }

                        if (accepted) {
                            val embedded = container.id3ArtworkEmbedder.saveAndEmbedArtwork(track, bytes).getOrNull()
                            if (embedded != null) {
                                applyArtworkToTrackAndTheme(track.id, embedded.newArtworkUri)
                                updatedCount++
                            }
                        }
                    }
                }
                _batchCover.update { it.copy(processed = idx + 1, updated = updatedCount) }
                delay(200L)
            }

            _batchCover.value = BatchCoverState(isRunning = false)
            showMessage("Пакетный поиск завершён: обновлено $updatedCount из ${missing.size}")
        }
    }

    fun confirmBatchCoverProposal() {
        batchDecision?.complete(true)
    }

    fun skipBatchCoverProposal() {
        batchDecision?.complete(false)
    }

    fun cancelBatchCoverSearch() {
        batchDecision?.cancel()
        batchDecision = null
        batchJob?.cancel()
        val done = _batchCover.value.updated
        _batchCover.value = BatchCoverState(isRunning = false)
        showMessage("Поиск остановлен (установлено: $done)")
    }

    private fun applyArtworkToTrackAndTheme(trackId: Long, newUri: Uri) {
        _tracks.update { list ->
            list.map { t -> if (t.id == trackId) t.copy(artworkUri = newUri) else t }
        }
        container.audioPlayerController.updateTrackArtwork(trackId, newUri)
        if (playback.value.currentTrack?.id == trackId) {
            container.themeManager.onCurrentTrackArtworkChanged(newUri)
        }
    }

    private fun buildCoverQuery(track: Track): String {
        return buildString {
            if (!track.isBuiltInSample && track.artist.isNotBlank() && track.artist != "Неизвестный") {
                append(track.artist).append(' ')
            }
            append(if (track.isBuiltInSample) "electronic ambient minimal" else track.title)
        }.trim()
    }

    // ---- Поиск и скачивание музыки ----

    fun updateDownloaderQuery(query: String) { _downloader.update { it.copy(query = query) } }
    fun updateDownloaderSource(mode: SearchSourceMode) { _downloader.update { it.copy(sourceMode = mode, error = null) } }
    fun updateDonorBaseUrl(url: String) {
        _downloader.update { it.copy(donorBaseUrl = url) }
        viewModelScope.launch { container.themePreferences.setDonorSiteUrl(url) }
    }
    fun updateDirectUrl(url: String) { _downloader.update { it.copy(directUrl = url) } }

    fun searchRemoteTracks() {
        val current = _downloader.value
        val q = current.query.trim()
        if (q.isBlank()) {
            showMessage("Введите название трека для поиска", isError = true)
            return
        }
        viewModelScope.launch {
            _downloader.update { it.copy(isSearching = true, error = null) }
            val result = when (current.sourceMode) {
                SearchSourceMode.BUILTIN_PREVIEWS -> container.siteScraperRepository.searchBuiltInPreviews(q)
                SearchSourceMode.CUSTOM_DONOR_SITE -> container.siteScraperRepository.searchOnDonorSite(
                    query = q,
                    config = SiteScraperConfig(baseUrl = current.donorBaseUrl)
                )
            }
            result.fold(
                onSuccess = { list ->
                    _downloader.update {
                        it.copy(
                            isSearching = false,
                            results = list,
                            error = if (list.isEmpty()) "Ничего не найдено по запросу «$q»" else null
                        )
                    }
                },
                onFailure = { err ->
                    _downloader.update {
                        it.copy(isSearching = false, results = emptyList(), error = err.localizedMessage ?: "Ошибка")
                    }
                }
            )
        }
    }

    fun downloadRemoteTrack(item: RemoteTrackResult) {
        container.downloadManager.enqueueDownload(item.title, item.artist, item.downloadUrl)
        showMessage("Загрузка начата: ${item.title}")
    }

    fun downloadDirectUrl() {
        val url = _downloader.value.directUrl.trim()
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            showMessage("Введите корректный URL (https://...)", isError = true)
            return
        }
        val title = url.substringAfterLast('/').substringBefore('?').substringBeforeLast('.').ifBlank { "Track" }
        container.downloadManager.enqueueDownload(title, "Direct", url)
        _downloader.update { it.copy(directUrl = "") }
        showMessage("Скачивание по ссылке добавлено")
    }

    fun removeDownloadTask(id: String) = container.downloadManager.removeTask(id)
    fun showMessage(text: String, isError: Boolean = false) { _message.value = UiMessage(text, isError) }
    fun consumeMessage() { _message.value = null }

    private fun filteredTracksSnapshot(): List<Track> {
        val playlistId = _selectedPlaylistId.value
        val byPlaylist = if (playlistId == Playlist.ALL_TRACKS_FILTER) {
            _tracks.value
        } else {
            val targetIds = _playlists.value.find { it.id == playlistId }?.trackIds?.toSet().orEmpty()
            _tracks.value.filter { it.id in targetIds }
        }
        val filter = _libraryFilter.value.trim().lowercase()
        val matched = if (filter.isBlank()) {
            byPlaylist
        } else {
            byPlaylist.filter {
                it.title.lowercase().contains(filter) ||
                    it.artist.lowercase().contains(filter) ||
                    it.album.lowercase().contains(filter)
            }
        }
        return sortTracks(matched, _sortMode.value)
    }

    override fun onCleared() {
        batchJob?.cancel()
        container.onLibraryRefreshRequested = null
        super.onCleared()
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DotDeckViewModel(container) as T
        }
    }
}
