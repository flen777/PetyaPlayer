package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurCircular
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.RepeatMode
import com.example.model.Track
import com.example.player.PlaybackUiState
import com.example.theme.LocalDotDeckColors
import com.example.theme.VisualizerPreset
import com.example.ui.components.formatDurationMs
import kotlin.math.sin

@Composable
fun PlayerScreen(
    playback: PlaybackUiState,
    isCoverColorEnabled: Boolean,
    isEqEnabled: Boolean,
    isCurrentFavorite: Boolean,
    visualizerPreset: VisualizerPreset,
    onToggleCoverColor: () -> Unit,
    onCycleVisualizerPreset: () -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenEqualizer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenQueue: () -> Unit,
    onFindCover: (Track) -> Unit,
    onOpenLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDotDeckColors.current
    val track = playback.currentTrack

    var isSeeking by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }

    val duration = playback.durationMs.coerceAtLeast(1L)
    val displayedFraction = if (isSeeking) {
        seekFraction
    } else {
        (playback.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    }
    val displayedMs = if (isSeeking) (seekFraction * duration).toLong() else playback.positionMs

    val coverScale by animateFloatAsState(
        targetValue = if (playback.isPlaying) 1.0f + playback.audioEnergy * 0.03f else 0.96f,
        label = "cover_pulse"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Верхняя строка статуса + мгновенный переключатель «Цвет от обложки»
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (playback.isPlaying) colors.accent else colors.textSecondary)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (playback.isPlaying) "PLAYING" else "STANDBY",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (playback.isPlaying) colors.accent else colors.textSecondary
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onCycleVisualizerPreset)
                        .testTag("player_cycle_visualizer_btn"),
                    shape = RoundedCornerShape(10.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.borderSubtle)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BlurCircular,
                            contentDescription = "Сменить пресет визуализации",
                            tint = colors.accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = visualizerPreset.shortLabel.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textPrimary
                        )
                    }
                }

                // Переключатель динамического цвета фона и акцентов от обложки трека
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onToggleCoverColor)
                        .testTag("player_toggle_cover_color_btn"),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isCoverColorEnabled) colors.accentMuted else colors.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isCoverColorEnabled) colors.accent else colors.borderSubtle
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Динамический цвет от обложки",
                            tint = if (isCoverColorEnabled) colors.accent else colors.iconInactive,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isCoverColorEnabled) "ОБЛОЖКА" else "ФОН",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isCoverColorEnabled) colors.accent else colors.textSecondary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Квадратная виниловая дека с обложкой
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .aspectRatio(1f)
                .graphicsLayer {
                    scaleX = coverScale
                    scaleY = coverScale
                },
            shape = RoundedCornerShape(22.dp),
            color = colors.surfaceElevated,
            border = BorderStroke(1.5.dp, colors.accent.copy(alpha = if (playback.isPlaying) 0.58f else 0.22f))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = track?.artworkUri ?: R.drawable.img_default_cover_1798552559377,
                    contentDescription = track?.title ?: "Обложка по умолчанию",
                    error = painterResource(R.drawable.img_default_cover_1798552559377),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                // Индустриальный бейдж формата в углу
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = colors.background.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, colors.borderSubtle)
                ) {
                    val formatLabel = when {
                        track == null -> "IDLE"
                        track.isBuiltInSample -> "WAV // DEMO"
                        track.mimeType.contains("flac", true) -> "FLAC"
                        track.mimeType.contains("mp4", true) -> "M4A"
                        else -> "MP3 // ID3"
                    }
                    Text(
                        text = formatLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Мини-индикатор ритма (dot-matrix meter)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val barCount = 19
            for (i in 0 until barCount) {
                val centerWeight = 1f - kotlin.math.abs(i - barCount / 2f) / (barCount / 2f)
                val wave = if (playback.isPlaying) {
                    val s = sin(i * 0.9f + playback.positionMs * 0.015f) * 0.5f + 0.5f
                    (0.25f + playback.audioEnergy * centerWeight * s).coerceIn(0.2f, 1f)
                } else 0.16f
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .width(4.dp)
                        .height((4 + 12 * wave).dp)
                        .clip(CircleShape)
                        .background(
                            if (playback.isPlaying) colors.accent.copy(alpha = 0.35f + 0.65f * wave)
                            else colors.borderSubtle
                        )
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Название и исполнитель
        if (track == null) {
            Text(
                text = "Трек не выбран",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Выберите композицию в медиатеке, чтобы запустить воспроизведение",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedButton(
                onClick = onOpenLibrary,
                border = BorderStroke(1.dp, colors.accent),
                modifier = Modifier.testTag("empty_player_open_library_btn")
            ) {
                Text("Открыть медиатеку", color = colors.accent)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onAddToPlaylist(track) },
                    modifier = Modifier.testTag("player_add_playlist_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "Добавить в плейлист",
                        tint = colors.iconInactive
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${track.artist} · ${track.album}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = { onToggleFavorite(track) },
                    modifier = Modifier.testTag("player_favorite_btn")
                ) {
                    Icon(
                        imageVector = if (isCurrentFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isCurrentFavorite) "Убрать из избранного" else "В избранное",
                        tint = if (isCurrentFavorite) colors.accent else colors.iconInactive
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Кнопки быстрого действия: Обложка, EQ/Затухание, Очередь
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onFindCover(track) },
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("player_find_cover_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ImageSearch,
                        contentDescription = "Найти обложку",
                        tint = colors.accent,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Обложка", color = colors.textPrimary, style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = onOpenEqualizer,
                    border = BorderStroke(
                        1.dp,
                        if (isEqEnabled || playback.sleepTimerRemainingSec > 0) colors.accent else colors.borderSubtle
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("player_open_eq_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Эквалайзер и затухание",
                        tint = if (isEqEnabled || playback.sleepTimerRemainingSec > 0) colors.accent else colors.iconPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (playback.sleepTimerRemainingSec > 0) "EQ·СОН" else "EQ",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                OutlinedButton(
                    onClick = onOpenQueue,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("player_open_queue_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = "Очередь",
                        tint = colors.iconPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("${playback.queue.size}", color = colors.textPrimary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Прогресс-бар + DotGothic16 таймеры
        Slider(
            value = displayedFraction,
            onValueChange = { frac ->
                isSeeking = true
                seekFraction = frac
            },
            onValueChangeFinished = {
                isSeeking = false
                if (track != null) onSeek((seekFraction * duration).toLong())
            },
            enabled = track != null,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.borderSubtle
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("player_seek_slider")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDurationMs(displayedMs),
                style = MaterialTheme.typography.labelSmall,
                color = colors.accent
            )
            Text(
                text = if (track != null) formatDurationMs(playback.durationMs) else "00:00",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Транспортная панель
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            IconButton(
                onClick = onToggleShuffle,
                modifier = Modifier.testTag("player_shuffle_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Перемешать",
                    tint = if (playback.shuffleEnabled) colors.accent else colors.iconInactive,
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = onSkipPrevious,
                modifier = Modifier
                    .size(56.dp)
                    .border(1.dp, colors.borderSubtle, CircleShape)
                    .testTag("player_prev_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Предыдущий трек",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(30.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(colors.accent)
                    .clickable(enabled = track != null || playback.queue.isNotEmpty()) { onTogglePlayPause() }
                    .testTag("player_play_pause_btn"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playback.isPlaying) "Пауза" else "Воспроизвести",
                    tint = colors.onAccent,
                    modifier = Modifier.size(40.dp)
                )
            }

            IconButton(
                onClick = onSkipNext,
                modifier = Modifier
                    .size(56.dp)
                    .border(1.dp, colors.borderSubtle, CircleShape)
                    .testTag("player_next_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Следующий трек",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(30.dp)
                )
            }

            IconButton(
                onClick = onCycleRepeat,
                modifier = Modifier.testTag("player_repeat_btn")
            ) {
                Icon(
                    imageVector = if (playback.repeatMode == RepeatMode.ONE) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    },
                    contentDescription = "Режим повтора",
                    tint = if (playback.repeatMode != RepeatMode.OFF) colors.accent else colors.iconInactive,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}
