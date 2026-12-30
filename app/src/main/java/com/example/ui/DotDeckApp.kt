package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AppTab
import com.example.theme.AccentColorMode
import com.example.theme.LocalDotDeckColors
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.BatchCoverConfirmDialog
import com.example.ui.components.CoverArtPickerDialog
import com.example.ui.components.CreatePlaylistDialog
import com.example.ui.components.EqualizerBottomSheet
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.QueueBottomSheet
import com.example.ui.components.StatsBottomSheet
import com.example.ui.components.WallpaperBackdrop
import com.example.ui.screens.DownloaderScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MyApplicationTheme

private data class NavEntry(
    val tab: AppTab,
    val label: String,
    val iconSelected: ImageVector,
    val iconUnselected: ImageVector
)

private val navEntries = listOf(
    NavEntry(AppTab.LIBRARY, "Треки", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    NavEntry(AppTab.PLAYER, "Плеер", Icons.Rounded.PlayCircle, Icons.Outlined.PlayCircle),
    NavEntry(AppTab.DOWNLOAD, "Поиск", Icons.Rounded.Download, Icons.Outlined.Download),
    NavEntry(AppTab.SETTINGS, "Стиль", Icons.Rounded.Palette, Icons.Outlined.Palette)
)

@Composable
fun DotDeckApp(viewModel: DotDeckViewModel) {
    val context = LocalContext.current
    val appearance by viewModel.appearance.collectAsStateWithLifecycle()
    val themeColors by viewModel.colors.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val eqState by viewModel.eqState.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val selectedPlaylistId by viewModel.selectedPlaylistId.collectAsStateWithLifecycle()
    val isCreatePlaylistDialogOpen by viewModel.isCreatePlaylistDialogOpen.collectAsStateWithLifecycle()
    val renamePlaylistTarget by viewModel.renamePlaylistTarget.collectAsStateWithLifecycle()
    val playlistTrackDialogTarget by viewModel.playlistTrackDialogTarget.collectAsStateWithLifecycle()
    val deleteConfirmTrack by viewModel.deleteConfirmTrack.collectAsStateWithLifecycle()
    val pendingDeleteIntentSender by viewModel.pendingDeleteIntentSender.collectAsStateWithLifecycle()
    val libraryFilter by viewModel.libraryFilter.collectAsStateWithLifecycle()
    val sortMode by viewModel.sortMode.collectAsStateWithLifecycle()
    val groupByLetter by viewModel.groupByLetter.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val hasAudioPermission by viewModel.hasAudioPermission.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val isQueueOpen by viewModel.isQueueSheetOpen.collectAsStateWithLifecycle()
    val isEqualizerOpen by viewModel.isEqualizerSheetOpen.collectAsStateWithLifecycle()
    val isStatsOpen by viewModel.isStatsSheetOpen.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val coverPicker by viewModel.coverPicker.collectAsStateWithLifecycle()
    val batchCover by viewModel.batchCover.collectAsStateWithLifecycle()
    val downloader by viewModel.downloader.collectAsStateWithLifecycle()
    val downloadTasks by viewModel.downloadTasks.collectAsStateWithLifecycle()
    val uiMessage by viewModel.message.collectAsStateWithLifecycle()

    val currentTrackId = playback.currentTrack?.id
    val isCurrentFavorite = currentTrackId != null &&
        playlists.find { it.isBuiltInFavorites }?.trackIds?.contains(currentTrackId) == true

    val snackbarHostState = remember { SnackbarHostState() }
    val libraryListState = rememberLazyListState()

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    // Проверяем права при старте
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, audioPermission) ==
            PackageManager.PERMISSION_GRANTED
        viewModel.updateAudioPermission(granted)
    }

    // Запрос разрешения на аудио + уведомления (Android 13+)
    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val audioGranted = grants[audioPermission] == true ||
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        viewModel.updateAudioPermission(audioGranted)
    }

    // Нулевое по разрешениям окно выбора обоев (Android Photo Picker!)
    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onWallpaperPicked(uri)
        }
    }

    // Системное подтверждение удаления чужих аудиофайлов (Android 10 / 11+)
    val deleteTrackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onSystemDeleteResult(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(pendingDeleteIntentSender) {
        pendingDeleteIntentSender?.let { sender ->
            viewModel.onSystemDeleteIntentLaunched()
            deleteTrackLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }
    }

    LaunchedEffect(uiMessage) {
        uiMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg.text)
            viewModel.consumeMessage()
        }
    }

    // Кнопка «Назад» со вторичных вкладок возвращает в Медиатеку
    if (selectedTab != AppTab.LIBRARY) {
        BackHandler { viewModel.setSelectedTab(AppTab.LIBRARY) }
    }

    MyApplicationTheme(dotDeckColors = themeColors) {
        val colors = LocalDotDeckColors.current

        WallpaperBackdrop(
            settings = appearance,
            isPlaying = playback.isPlaying,
            audioEnergy = playback.audioEnergy,
            beatImpulse = playback.beatImpulse,
            beatCount = playback.beatCount
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.navigationBars,
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = colors.surfaceElevated,
                                contentColor = colors.textPrimary,
                                actionColor = colors.accent
                            )
                        }
                    },
                    bottomBar = {
                        if (!useRail) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                AnimatedVisibility(
                                    visible = selectedTab != AppTab.PLAYER && playback.currentTrack != null,
                                    enter = fadeIn(),
                                    exit = fadeOut()
                                ) {
                                    playback.currentTrack?.let { current ->
                                        MiniPlayerBar(
                                            track = current,
                                            isPlaying = playback.isPlaying,
                                            positionMs = playback.positionMs,
                                            durationMs = playback.durationMs,
                                            onOpenPlayer = { viewModel.setSelectedTab(AppTab.PLAYER) },
                                            onTogglePlayPause = viewModel::togglePlayPause,
                                            onNext = viewModel::skipNext,
                                            onOpenQueue = { viewModel.toggleQueueSheet(true) }
                                        )
                                    }
                                }

                                NavigationBar(
                                    containerColor = colors.surfaceGlass,
                                    contentColor = colors.textPrimary,
                                    windowInsets = WindowInsets.navigationBars
                                ) {
                                    navEntries.forEach { entry ->
                                        val selected = selectedTab == entry.tab
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { viewModel.setSelectedTab(entry.tab) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) entry.iconSelected else entry.iconUnselected,
                                                    contentDescription = entry.label
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = entry.label,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = colors.accent,
                                                selectedTextColor = colors.accent,
                                                indicatorColor = colors.accentMuted,
                                                unselectedIconColor = colors.iconInactive,
                                                unselectedTextColor = colors.textSecondary
                                            ),
                                            modifier = Modifier.testTag("nav_${entry.tab.route}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .statusBarsPadding()
                    ) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = colors.surfaceGlass,
                                contentColor = colors.textPrimary,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                navEntries.forEach { entry ->
                                    val selected = selectedTab == entry.tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { viewModel.setSelectedTab(entry.tab) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) entry.iconSelected else entry.iconUnselected,
                                                contentDescription = entry.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = entry.label,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = colors.accent,
                                            selectedTextColor = colors.accent,
                                            indicatorColor = colors.accentMuted,
                                            unselectedIconColor = colors.iconInactive,
                                            unselectedTextColor = colors.textSecondary
                                        )
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            val contentModifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 640.dp)

                            when (selectedTab) {
                                AppTab.LIBRARY -> LibraryScreen(
                                    tracks = tracks,
                                    playlists = playlists,
                                    selectedPlaylistId = selectedPlaylistId,
                                    filterQuery = libraryFilter,
                                    sortMode = sortMode,
                                    groupByLetter = groupByLetter,
                                    isScanning = isScanning,
                                    hasAudioPermission = hasAudioPermission,
                                    currentTrackId = playback.currentTrack?.id,
                                    isPlaying = playback.isPlaying,
                                    queueCount = playback.queue.size,
                                    batchCover = batchCover,
                                    onSelectPlaylist = viewModel::selectPlaylistFilter,
                                    onOpenCreatePlaylist = viewModel::openCreatePlaylistDialog,
                                    onRenamePlaylist = viewModel::openRenamePlaylistDialog,
                                    onDeletePlaylist = viewModel::deletePlaylist,
                                    onPlayPlaylist = viewModel::playPlaylist,
                                    onFilterChange = viewModel::updateLibraryFilter,
                                    onSortModeChange = viewModel::setTrackSortMode,
                                    onGroupByLetterChange = viewModel::setGroupByLetter,
                                    onRequestAudioPermission = {
                                        val toRequest = buildList {
                                            add(audioPermission)
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                add(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                        }.toTypedArray()
                                        permissionsLauncher.launch(toRequest)
                                    },
                                    onRefresh = viewModel::refreshLibrary,
                                    onStartBatchCovers = viewModel::startBatchCoverSearch,
                                    onCancelBatchCovers = viewModel::cancelBatchCoverSearch,
                                    onOpenQueue = { viewModel.toggleQueueSheet(true) },
                                    onOpenStats = { viewModel.toggleStatsSheet(true) },
                                    onTrackClick = viewModel::playTrackAndOpenPlayer,
                                    onPlayNext = viewModel::playNext,
                                    onAddToQueue = viewModel::addToQueue,
                                    onFindCover = viewModel::openCoverPicker,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onOpenAddToPlaylist = viewModel::openAddToPlaylistDialog,
                                    onRemoveFromPlaylist = viewModel::removeTrackFromCurrentPlaylist,
                                    onDeleteTrack = viewModel::requestDeleteTrack,
                                    modifier = contentModifier,
                                    listState = libraryListState
                                )

                                AppTab.PLAYER -> PlayerScreen(
                                    playback = playback,
                                    isCoverColorEnabled = appearance.colorMode == AccentColorMode.AUTO_COVER,
                                    isEqEnabled = eqState.enabled,
                                    isCurrentFavorite = isCurrentFavorite,
                                    visualizerPreset = appearance.visualizerPreset,
                                    onToggleCoverColor = viewModel::toggleCoverDynamicColor,
                                    onCycleVisualizerPreset = viewModel::cycleVisualizerPreset,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onAddToPlaylist = viewModel::openAddToPlaylistDialog,
                                    onOpenEqualizer = { viewModel.toggleEqualizerSheet(true) },
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onSeek = viewModel::seekTo,
                                    onSkipNext = viewModel::skipNext,
                                    onSkipPrevious = viewModel::skipPrevious,
                                    onToggleShuffle = viewModel::toggleShuffle,
                                    onCycleRepeat = viewModel::cycleRepeatMode,
                                    onOpenQueue = { viewModel.toggleQueueSheet(true) },
                                    onFindCover = viewModel::openCoverPicker,
                                    onOpenLibrary = { viewModel.setSelectedTab(AppTab.LIBRARY) },
                                    modifier = contentModifier
                                )

                                AppTab.DOWNLOAD -> DownloaderScreen(
                                    state = downloader,
                                    downloadTasks = downloadTasks,
                                    onQueryChange = viewModel::updateDownloaderQuery,
                                    onSourceChange = viewModel::updateDownloaderSource,
                                    onDonorUrlChange = viewModel::updateDonorBaseUrl,
                                    onDirectUrlChange = viewModel::updateDirectUrl,
                                    onSearch = viewModel::searchRemoteTracks,
                                    onDownloadTrack = viewModel::downloadRemoteTrack,
                                    onDownloadDirectUrl = viewModel::downloadDirectUrl,
                                    onRemoveTask = viewModel::removeDownloadTask,
                                    modifier = contentModifier
                                )

                                AppTab.SETTINGS -> SettingsScreen(
                                    settings = appearance,
                                    isEqEnabled = eqState.enabled,
                                    isBatchRunning = batchCover.isRunning,
                                    onPickWallpaper = {
                                        wallpaperPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onApplySampleWallpaper = viewModel::applySampleWallpaper,
                                    onResetWallpaper = viewModel::resetWallpaper,
                                    onDimChange = viewModel::setWallpaperDim,
                                    onBlurChange = viewModel::setWallpaperBlur,
                                    onColorModeChange = viewModel::setColorMode,
                                    onPickManualColor = viewModel::setManualAccent,
                                    onApplyHex = viewModel::setManualAccentHex,
                                    onDotEnabledChange = viewModel::setDotMatrixEnabled,
                                    onDotDensityChange = viewModel::setDotMatrixDensity,
                                    onDotIntensityChange = viewModel::setDotMatrixIntensity,
                                    onDotReactChange = viewModel::setDotMatrixReactToMusic,
                                    onVisualizerPresetChange = viewModel::setVisualizerPreset,
                                    onFadeDurationChange = viewModel::setFadeDurationSec,
                                    onOpenEqualizer = { viewModel.toggleEqualizerSheet(true) },
                                    onOpenStats = { viewModel.toggleStatsSheet(true) },
                                    onStartBatchCovers = viewModel::startBatchCoverSearch,
                                    modifier = contentModifier
                                )
                            }
                        }
                    }
                }
            }

            if (isQueueOpen) {
                QueueBottomSheet(
                    queue = playback.queue,
                    currentIndex = playback.currentIndex,
                    onDismiss = { viewModel.toggleQueueSheet(false) },
                    onMoveItem = viewModel::moveQueueItem,
                    onRemoveItem = viewModel::removeQueueItem,
                    onSkipTo = viewModel::skipToQueueItem,
                    onClearQueue = viewModel::clearQueue
                )
            }

            if (isEqualizerOpen) {
                EqualizerBottomSheet(
                    eqState = eqState,
                    fadeDurationSec = appearance.fadeDurationSec,
                    sleepTimerRemainingSec = playback.sleepTimerRemainingSec,
                    onDismiss = { viewModel.toggleEqualizerSheet(false) },
                    onToggleEnabled = viewModel::setEqEnabled,
                    onSelectPreset = viewModel::selectEqPreset,
                    onBandChange = viewModel::setEqBand,
                    onBassBoostChange = viewModel::setBassBoost,
                    onFadeDurationChange = viewModel::setFadeDurationSec,
                    onSetSleepTimerMinutes = viewModel::setSleepTimerMinutes
                )
            }

            if (isStatsOpen) {
                StatsBottomSheet(
                    stats = stats,
                    onPlayTrackById = viewModel::playTrackByIdFromStats,
                    onClearStats = viewModel::clearStats,
                    onDismiss = { viewModel.toggleStatsSheet(false) }
                )
            }

            CoverArtPickerDialog(
                state = coverPicker,
                onQueryChange = viewModel::updateCoverQuery,
                onSearch = { viewModel.searchCovers() },
                onSelectCover = viewModel::applyCoverArt,
                onDismiss = viewModel::closeCoverPicker
            )

            batchCover.pendingProposal?.let { proposal ->
                BatchCoverConfirmDialog(
                    proposal = proposal,
                    processed = batchCover.processed,
                    total = batchCover.total,
                    onConfirmApply = viewModel::confirmBatchCoverProposal,
                    onSkip = viewModel::skipBatchCoverProposal,
                    onStopAll = viewModel::cancelBatchCoverSearch
                )
            }

            if (isCreatePlaylistDialogOpen) {
                CreatePlaylistDialog(
                    onConfirm = { name -> viewModel.createPlaylist(name) },
                    onDismiss = viewModel::closeCreatePlaylistDialog
                )
            }

            renamePlaylistTarget?.let { playlist ->
                CreatePlaylistDialog(
                    titleText = "ПЕРЕИМЕНОВАТЬ",
                    initialName = playlist.name,
                    confirmLabel = "Сохранить",
                    onConfirm = { newName -> viewModel.renamePlaylist(playlist.id, newName) },
                    onDismiss = viewModel::closeRenamePlaylistDialog
                )
            }

            playlistTrackDialogTarget?.let { track ->
                AddToPlaylistDialog(
                    track = track,
                    playlists = playlists,
                    onTogglePlaylist = { playlistId -> viewModel.toggleTrackInPlaylist(playlistId, track) },
                    onCreateAndAdd = { name ->
                        viewModel.createPlaylist(
                            name = name,
                            initialTrackId = track.id,
                            autoSelect = false
                        )
                    },
                    onDismiss = viewModel::closeAddToPlaylistDialog
                )
            }

            deleteConfirmTrack?.let { track ->
                AlertDialog(
                    onDismissRequest = viewModel::dismissDeleteTrackDialog,
                    containerColor = colors.surfaceElevated,
                    title = {
                        Text(
                            text = "Удалить трек?",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    text = {
                        Text(
                            text = if (track.isBuiltInSample) {
                                "Демо-трек «${track.title}» будет удалён из списка и плейлистов."
                            } else {
                                "Файл «${track.title}» (${track.artist}) будет навсегда удалён с устройства, а также убран из очереди и плейлистов."
                            },
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    dismissButton = {
                        TextButton(onClick = viewModel::dismissDeleteTrackDialog) {
                            Text("Отмена", color = colors.textSecondary)
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = viewModel::confirmDeleteTrack,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            ),
                            modifier = Modifier.testTag("confirm_delete_track_btn")
                        ) {
                            Text("Удалить")
                        }
                    }
                )
            }
        }
    }
}
