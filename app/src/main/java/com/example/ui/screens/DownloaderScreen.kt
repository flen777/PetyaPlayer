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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.DownloadStatus
import com.example.model.DownloadTask
import com.example.model.RemoteTrackResult
import com.example.theme.LocalDotDeckColors
import com.example.ui.DownloaderState
import com.example.ui.SearchSourceMode

@Composable
fun DownloaderScreen(
    state: DownloaderState,
    downloadTasks: List<DownloadTask>,
    onQueryChange: (String) -> Unit,
    onSourceChange: (SearchSourceMode) -> Unit,
    onDonorUrlChange: (String) -> Unit,
    onDirectUrlChange: (String) -> Unit,
    onSearch: () -> Unit,
    onDownloadTrack: (RemoteTrackResult) -> Unit,
    onDownloadDirectUrl: () -> Unit,
    onRemoveTask: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDotDeckColors.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 110.dp)
    ) {
        item {
            Column {
                Text(
                    text = "ПОИСК & ЗАГРУЗКА",
                    style = MaterialTheme.typography.displayMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = "OKHTTP + JSOUP // СОХРАНЕНИЕ В MUSIC/DOTDECK",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }

        // Переключатель источника: встроенные превью или свой сайт Jsoup
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SourceChip(
                    label = "iTunes превью",
                    selected = state.sourceMode == SearchSourceMode.BUILTIN_PREVIEWS,
                    onClick = { onSourceChange(SearchSourceMode.BUILTIN_PREVIEWS) },
                    modifier = Modifier.weight(1f).testTag("source_builtin_chip")
                )
                SourceChip(
                    label = "Свой сайт (Jsoup)",
                    selected = state.sourceMode == SearchSourceMode.CUSTOM_DONOR_SITE,
                    onClick = { onSourceChange(SearchSourceMode.CUSTOM_DONOR_SITE) },
                    modifier = Modifier.weight(1f).testTag("source_jsoup_chip")
                )
            }
        }

        // Настройка URL сайта-донора (для Jsoup парсера)
        if (state.sourceMode == SearchSourceMode.CUSTOM_DONOR_SITE) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.borderSubtle)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "URL САЙТА-ДОНОРА",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = state.donorBaseUrl,
                            onValueChange = onDonorUrlChange,
                            singleLine = true,
                            placeholder = { Text("https://example-music.site", color = colors.textSecondary) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.borderSubtle,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                cursorColor = colors.accent
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("donor_site_url_input")
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "CSS-селекторы настраиваются в файле SiteScraperRepository.kt (подробные комментарии внутри).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        // Строка поиска
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    placeholder = { Text("Исполнитель или трек...", color = colors.textSecondary) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.borderSubtle,
                        focusedContainerColor = colors.surface,
                        unfocusedContainerColor = colors.surface,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = colors.accent
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("downloader_search_input")
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onSearch,
                    enabled = !state.isSearching,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("downloader_search_button")
                ) {
                    if (state.isSearching) {
                        CircularProgressIndicator(
                            color = colors.onAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(Icons.Rounded.Search, contentDescription = "Найти треки")
                    }
                }
            }
        }

        // Прямая загрузка по ссылке на MP3
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.borderSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = state.directUrl,
                        onValueChange = onDirectUrlChange,
                        singleLine = true,
                        leadingIcon = {
                            Icon(Icons.Rounded.Link, contentDescription = null, tint = colors.iconInactive)
                        },
                        placeholder = { Text("Прямая ссылка на .mp3", color = colors.textSecondary) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.borderSubtle,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            cursorColor = colors.accent
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("direct_url_input")
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = onDownloadDirectUrl,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.accentMuted)
                            .testTag("direct_url_download_btn")
                    ) {
                        Icon(
                            Icons.Rounded.Download,
                            contentDescription = "Скачать по прямой ссылке",
                            tint = colors.accent
                        )
                    }
                }
            }
        }

        // Активные и завершенные загрузки
        if (downloadTasks.isNotEmpty()) {
            item {
                Text(
                    text = "ЗАГРУЗКИ // ${String.format("%02d", downloadTasks.size)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.accent
                )
            }
            items(downloadTasks, key = { it.id }) { task ->
                DownloadTaskCard(
                    task = task,
                    onRemove = { onRemoveTask(task.id) }
                )
            }
        }

        if (state.error != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = state.error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        // Результаты поиска
        if (state.results.isNotEmpty()) {
            item {
                Text(
                    text = "РЕЗУЛЬТАТЫ // ${String.format("%02d", state.results.size)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
            }
            items(state.results, key = { it.id }) { item ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.borderSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceElevated)
                        ) {
                            if (item.coverUrl != null) {
                                AsyncImage(
                                    model = item.coverUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${item.artist} · ${item.durationText}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onDownloadTrack(item) },
                            modifier = Modifier.testTag("download_result_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Скачать ${item.title}",
                                tint = colors.accent
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceChip(
    label: String,
    selected: Boolean,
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
        border = BorderStroke(1.dp, if (selected) colors.accent else colors.borderSubtle)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) colors.accent else colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    onRemove: () -> Unit
) {
    val colors = LocalDotDeckColors.current
    val pct = (task.progress * 100).toInt()

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = when (task.status) {
                        DownloadStatus.COMPLETED -> Icons.Rounded.CheckCircle
                        DownloadStatus.FAILED -> Icons.Rounded.ErrorOutline
                        else -> Icons.Rounded.Download
                    },
                    contentDescription = null,
                    tint = if (task.status == DownloadStatus.FAILED) colors.textSecondary else colors.accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when (task.status) {
                            DownloadStatus.QUEUED -> "В очереди..."
                            DownloadStatus.DOWNLOADING -> "Загрузка $pct%"
                            DownloadStatus.COMPLETED -> "Сохранено в медиатеку"
                            DownloadStatus.FAILED -> task.errorMessage ?: "Ошибка загрузки"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (task.status == DownloadStatus.COMPLETED) colors.accent else colors.textSecondary
                    )
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Удалить запись",
                        tint = colors.iconInactive,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.QUEUED) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { task.progress.coerceIn(0f, 1f) },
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
}
