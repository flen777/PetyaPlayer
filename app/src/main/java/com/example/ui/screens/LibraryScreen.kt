package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Playlist
import com.example.model.Track
import com.example.model.TrackSortMode
import com.example.model.sortTracks
import com.example.model.trackGroupLetter
import com.example.theme.LocalDotDeckColors
import com.example.ui.BatchCoverState
import com.example.ui.components.TrackRow

@Composable
fun LibraryScreen(
    tracks: List<Track>,
    playlists: List<Playlist>,
    selectedPlaylistId: String,
    filterQuery: String,
    sortMode: TrackSortMode,
    groupByLetter: Boolean,
    isScanning: Boolean,
    hasAudioPermission: Boolean,
    currentTrackId: Long?,
    isPlaying: Boolean,
    queueCount: Int,
    batchCover: BatchCoverState,
    onSelectPlaylist: (String) -> Unit,
    onOpenCreatePlaylist: () -> Unit,
    onRenamePlaylist: (Playlist) -> Unit,
    onDeletePlaylist: (Playlist) -> Unit,
    onPlayPlaylist: (List<Track>, Boolean) -> Unit,
    onFilterChange: (String) -> Unit,
    onSortModeChange: (TrackSortMode) -> Unit,
    onGroupByLetterChange: (Boolean) -> Unit,
    onRequestAudioPermission: () -> Unit,
    onRefresh: () -> Unit,
    onStartBatchCovers: () -> Unit,
    onCancelBatchCovers: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenStats: () -> Unit,
    onTrackClick: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onFindCover: (Track) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onOpenAddToPlaylist: (Track) -> Unit,
    onRemoveFromPlaylist: (Track) -> Unit,
    onDeleteTrack: (Track) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val colors = LocalDotDeckColors.current
    var pendingDeletePlaylist by remember { mutableStateOf<Playlist?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val selectedPlaylist = playlists.find { it.id == selectedPlaylistId }
    val favoriteIds = remember(playlists) {
        playlists.find { it.isBuiltInFavorites }?.trackIds?.toSet().orEmpty()
    }
    val trackIdSet = remember(tracks) { tracks.map { it.id }.toSet() }
    val playlistTracks = remember(tracks, selectedPlaylistId, selectedPlaylist) {
        if (selectedPlaylistId == Playlist.ALL_TRACKS_FILTER || selectedPlaylist == null) {
            tracks
        } else {
            val targetIds = selectedPlaylist.trackIds.toSet()
            tracks.filter { it.id in targetIds }
        }
    }
    val filtered = remember(playlistTracks, filterQuery, sortMode) {
        val searched = if (filterQuery.isBlank()) {
            playlistTracks
        } else {
            val q = filterQuery.trim().lowercase()
            playlistTracks.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q)
            }
        }
        sortTracks(searched, sortMode)
    }
    val showLetterGroups = groupByLetter && sortMode != TrackSortMode.DATE_ADDED
    val groupedByLetter = remember(filtered, sortMode, showLetterGroups) {
        if (!showLetterGroups) emptyList()
        else {
            val out = mutableListOf<Pair<String, List<Pair<Int, Track>>>>()
            var globalIndex = 0
            val map = LinkedHashMap<String, MutableList<Pair<Int, Track>>>()
            filtered.forEach { t ->
                val key = trackGroupLetter(t, sortMode)
                map.getOrPut(key) { mutableListOf() }.add(globalIndex to t)
                globalIndex++
            }
            map.forEach { (letter, list) -> out.add(letter to list) }
            out
        }
    }
    val showingOnlyDemo = tracks.isNotEmpty() && tracks.all { it.isBuiltInSample }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        // Индустриальная шапка PetyaPlayer
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(colors.accent)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "PetyaPlayer",
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontSize = 20.sp,
                            letterSpacing = 0.2.sp
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = if (selectedPlaylist != null) {
                        "${String.format("%02d", filtered.size)} ТРЕКОВ // ${selectedPlaylist.name.uppercase()}"
                    } else {
                        "${String.format("%02d", filtered.size)} ТРЕКОВ // МЕДИАТЕКА"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenStats,
                    modifier = Modifier.testTag("library_open_stats_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BarChart,
                        contentDescription = "Статистика прослушиваний",
                        tint = colors.iconInactive
                    )
                }
                IconButton(
                    onClick = onStartBatchCovers,
                    enabled = !batchCover.isRunning,
                    modifier = Modifier.testTag("batch_covers_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ImageSearch,
                        contentDescription = "Найти обложки всем трекам без фото",
                        tint = if (batchCover.isRunning) colors.accent else colors.iconInactive
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_library_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Обновить медиатеку",
                        tint = colors.iconInactive
                    )
                }
                IconButton(
                    onClick = onOpenQueue,
                    modifier = Modifier.testTag("library_open_queue_btn")
                ) {
                    Box {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = "Очередь ($queueCount)",
                            tint = colors.iconPrimary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = filterQuery,
                onValueChange = onFilterChange,
                singleLine = true,
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.iconInactive
                    )
                },
                trailingIcon = {
                    if (filterQuery.isNotEmpty()) {
                        IconButton(onClick = { onFilterChange("") }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Очистить поиск",
                                tint = colors.iconInactive
                            )
                        }
                    }
                },
                placeholder = {
                    Text(
                        "Поиск по трекам...",
                        color = colors.textSecondary
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.borderSubtle,
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    cursorColor = colors.accent
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("library_search_input")
            )

            // Кнопка сортировки и распределения по буквам
            Box {
                val sortActive = sortMode != TrackSortMode.DATE_ADDED
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { sortMenuExpanded = true }
                        .testTag("library_sort_btn"),
                    shape = RoundedCornerShape(14.dp),
                    color = if (sortActive) colors.accentMuted else colors.surface,
                    border = BorderStroke(
                        1.dp,
                        if (sortActive) colors.accent else colors.borderSubtle
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SortByAlpha,
                            contentDescription = "Сортировка треков",
                            tint = if (sortActive) colors.accent else colors.iconInactive,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = sortMode.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (sortActive) colors.accent else colors.textSecondary
                        )
                    }
                }

                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                    containerColor = colors.surfaceElevated
                ) {
                    TrackSortMode.entries.forEach { mode ->
                        val selected = mode == sortMode
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = mode.label,
                                    color = if (selected) colors.accent else colors.textPrimary
                                )
                            },
                            trailingIcon = if (selected) {
                                {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else null,
                            onClick = {
                                sortMenuExpanded = false
                                onSortModeChange(mode)
                            }
                        )
                    }
                    HorizontalDivider(color = colors.borderSubtle)
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Разделять по буквам",
                                color = colors.textPrimary
                            )
                        },
                        trailingIcon = if (groupByLetter) {
                            {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else null,
                        onClick = {
                            sortMenuExpanded = false
                            onGroupByLetterChange(!groupByLetter)
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Горизонтальная полоса плейлистов: Все, Избранное, пользовательские + создание
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "playlist_all") {
                PlaylistChip(
                    label = "Все (${tracks.size})",
                    selected = selectedPlaylistId == Playlist.ALL_TRACKS_FILTER,
                    leadingIcon = null,
                    onClick = { onSelectPlaylist(Playlist.ALL_TRACKS_FILTER) },
                    modifier = Modifier.testTag("playlist_chip_all")
                )
            }

            items(playlists, key = { it.id }) { playlist ->
                val count = playlist.trackIds.count { it in trackIdSet }
                PlaylistChip(
                    label = "${playlist.name} ($count)",
                    selected = selectedPlaylistId == playlist.id,
                    leadingIcon = if (playlist.isBuiltInFavorites) Icons.Rounded.Favorite else null,
                    onClick = { onSelectPlaylist(playlist.id) },
                    modifier = Modifier.testTag("playlist_chip_${playlist.id}")
                )
            }

            item(key = "playlist_create") {
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenCreatePlaylist)
                        .testTag("create_playlist_chip"),
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Создать плейлист",
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Плейлист",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accent
                        )
                    }
                }
            }
        }

        // Панель управления выбранным плейлистом
        if (selectedPlaylist != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onPlayPlaylist(filtered, false) },
                    enabled = filtered.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("playlist_play_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Играть", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = { onPlayPlaylist(filtered, true) },
                    enabled = filtered.isNotEmpty(),
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("playlist_shuffle_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = null,
                        tint = colors.iconPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Микс", color = colors.textPrimary, style = MaterialTheme.typography.labelLarge)
                }

                Spacer(modifier = Modifier.weight(1f))

                if (!selectedPlaylist.isBuiltInFavorites) {
                    IconButton(
                        onClick = { onRenamePlaylist(selectedPlaylist) },
                        modifier = Modifier.testTag("playlist_rename_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Переименовать плейлист",
                            tint = colors.iconInactive
                        )
                    }
                    IconButton(
                        onClick = { pendingDeletePlaylist = selectedPlaylist },
                        modifier = Modifier.testTag("playlist_delete_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Удалить плейлист",
                            tint = colors.accent
                        )
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.height(6.dp))
        }

        // Карточка прогресса пакетного поиска обложек
        if (batchCover.isRunning) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .testTag("batch_covers_progress_card"),
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceElevated,
                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ПОИСК ОБЛОЖЕК // ${batchCover.processed}/${batchCover.total}",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.accent
                            )
                            Text(
                                text = "${batchCover.currentTitle} (найдено: ${batchCover.updated})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                maxLines = 1
                            )
                        }
                        TextButton(onClick = onCancelBatchCovers) {
                            Text("Стоп", color = colors.accent)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val progress = if (batchCover.total > 0) {
                        batchCover.processed.toFloat() / batchCover.total.toFloat()
                    } else 0f
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        color = colors.accent,
                        trackColor = colors.borderSubtle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }

        // Карточка запроса разрешения на чтение локальной музыки
        if (!hasAudioPermission && selectedPlaylist == null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceElevated,
                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Подключите музыку с телефона",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Разрешите чтение аудиофайлов, чтобы увидеть ваши MP3 и FLAC.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onRequestAudioPermission,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("grant_audio_permission_btn")
                        ) {
                            Text("Разрешить доступ", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        } else if (showingOnlyDemo && selectedPlaylist == null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                shape = RoundedCornerShape(14.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.borderSubtle)
            ) {
                Text(
                    text = "На устройстве пока нет MP3 — добавлены 3 встроенных синтез-семпла для проверки звука, очереди и Dot Matrix.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (isScanning && tracks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = colors.accent)
            }
        } else if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Icon(
                        imageVector = if (selectedPlaylist?.isBuiltInFavorites == true) {
                            Icons.Rounded.FavoriteBorder
                        } else {
                            Icons.AutoMirrored.Rounded.QueueMusic
                        },
                        contentDescription = null,
                        tint = colors.iconInactive,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (selectedPlaylist != null && playlistTracks.isEmpty()) {
                            "Плейлист «${selectedPlaylist.name}» пуст"
                        } else {
                            "Ничего не найдено"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (selectedPlaylist != null && playlistTracks.isEmpty()) {
                            "Нажмите ⋮ у любого трека или ♥ в плеере, чтобы добавить сюда музыку."
                        } else {
                            "Попробуйте изменить поисковый запрос."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    if (selectedPlaylist != null && playlistTracks.isEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(
                            onClick = { onSelectPlaylist(Playlist.ALL_TRACKS_FILTER) },
                            border = BorderStroke(1.dp, colors.accent),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Показать все треки", color = colors.accent)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 100.dp)
            ) {
                if (showLetterGroups) {
                    groupedByLetter.forEach { (letter, groupItems) ->
                        item(key = "header_$letter") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = colors.accentMuted,
                                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = letter,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.accent,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                                HorizontalDivider(
                                    modifier = Modifier.weight(1f),
                                    color = colors.borderSubtle
                                )
                                Text(
                                    text = String.format("%02d", groupItems.size),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }

                        itemsIndexed(groupItems, key = { _, pair -> pair.second.id }) { _, pair ->
                            val (idx, track) = pair
                            TrackRow(
                                index = idx,
                                track = track,
                                isCurrent = track.id == currentTrackId,
                                isPlaying = isPlaying && track.id == currentTrackId,
                                isFavorite = track.id in favoriteIds,
                                isInsidePlaylist = selectedPlaylist != null,
                                onClick = { onTrackClick(track) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onFindCover = { onFindCover(track) },
                                onToggleFavorite = { onToggleFavorite(track) },
                                onAddToPlaylist = { onOpenAddToPlaylist(track) },
                                onRemoveFromPlaylist = if (selectedPlaylist != null) {
                                    { onRemoveFromPlaylist(track) }
                                } else null,
                                onDeleteTrack = { onDeleteTrack(track) }
                            )
                        }
                    }
                } else {
                    itemsIndexed(filtered, key = { _, t -> t.id }) { idx, track ->
                        TrackRow(
                            index = idx,
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            isPlaying = isPlaying && track.id == currentTrackId,
                            isFavorite = track.id in favoriteIds,
                            isInsidePlaylist = selectedPlaylist != null,
                            onClick = { onTrackClick(track) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onFindCover = { onFindCover(track) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onAddToPlaylist = { onOpenAddToPlaylist(track) },
                            onRemoveFromPlaylist = if (selectedPlaylist != null) {
                                { onRemoveFromPlaylist(track) }
                            } else null,
                            onDeleteTrack = { onDeleteTrack(track) }
                        )
                    }
                }
            }
        }
    }

    pendingDeletePlaylist?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeletePlaylist = null },
            containerColor = colors.surfaceElevated,
            title = {
                Text(
                    text = "Удалить плейлист?",
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = "Плейлист «${target.name}» будет удалён. Сами аудиофайлы на устройстве останутся нетронутыми.",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePlaylist = null }) {
                    Text("Отмена", color = colors.textSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePlaylist(target)
                        pendingDeletePlaylist = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier.testTag("confirm_delete_playlist_btn")
                ) {
                    Text("Удалить")
                }
            }
        )
    }
}

@Composable
private fun PlaylistChip(
    label: String,
    selected: Boolean,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDotDeckColors.current
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.accentMuted else colors.surface,
        border = BorderStroke(
            1.dp,
            if (selected) colors.accent else colors.borderSubtle
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (selected) colors.accent else colors.iconInactive,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) colors.accent else colors.textPrimary,
                maxLines = 1
            )
        }
    }
}
