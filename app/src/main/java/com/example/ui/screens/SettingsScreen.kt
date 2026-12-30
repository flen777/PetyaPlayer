package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.theme.AccentColorMode
import com.example.theme.AppearanceSettings
import com.example.theme.LocalDotDeckColors
import com.example.theme.VisualizerPreset
import com.example.ui.components.ManualColorPickerSection

@Composable
fun SettingsScreen(
    settings: AppearanceSettings,
    isEqEnabled: Boolean,
    isBatchRunning: Boolean,
    onPickWallpaper: () -> Unit,
    onApplySampleWallpaper: () -> Unit,
    onResetWallpaper: () -> Unit,
    onDimChange: (Float) -> Unit,
    onBlurChange: (Float) -> Unit,
    onColorModeChange: (AccentColorMode) -> Unit,
    onPickManualColor: (Color) -> Unit,
    onApplyHex: (String) -> Boolean,
    onDotEnabledChange: (Boolean) -> Unit,
    onDotDensityChange: (Float) -> Unit,
    onDotIntensityChange: (Float) -> Unit,
    onDotReactChange: (Boolean) -> Unit,
    onVisualizerPresetChange: (VisualizerPreset) -> Unit,
    onFadeDurationChange: (Float) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenStats: () -> Unit,
    onStartBatchCovers: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDotDeckColors.current

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 110.dp)
    ) {
        item {
            Column {
                Text(
                    text = "СТИЛЬ & ТЕМА",
                    style = MaterialTheme.typography.displayMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = "ОБОИ // PALETTE API // HALFTONE MATRIX",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }

        // ---- Секция 1: Обои, затемнение и blur ----
        item {
            SectionCard(title = "ОБОИ И ФОН") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPickWallpaper,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_wallpaper_btn")
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Галерея", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = onApplySampleWallpaper,
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sample_wallpaper_btn")
                    ) {
                        Icon(Icons.Rounded.Wallpaper, contentDescription = null, tint = colors.iconPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Встроенные", color = colors.textPrimary, style = MaterialTheme.typography.labelLarge)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = onResetWallpaper,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_wallpaper_btn")
                ) {
                    Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = colors.iconInactive, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Чистый чёрный #0A0A0A", color = colors.textSecondary, style = MaterialTheme.typography.labelLarge)
                }

                Spacer(modifier = Modifier.height(14.dp))

                SliderRow(
                    label = "Затемнение (Scrim)",
                    valueText = "${(settings.wallpaperDim * 100).toInt()}%",
                    value = settings.wallpaperDim,
                    range = 0f..0.95f,
                    onChange = onDimChange
                )

                Spacer(modifier = Modifier.height(6.dp))

                SliderRow(
                    label = "Размытие (Blur)",
                    valueText = "${settings.wallpaperBlurDp.toInt()} dp",
                    value = settings.wallpaperBlurDp,
                    range = 0f..30f,
                    onChange = onBlurChange
                )
            }
        }

        // ---- Секция 2: Динамическая (Palette API) и ручная настройка цветов ----
        item {
            SectionCard(title = "ЦВЕТ ИКОНОК И ФОНА") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ModePill(
                        label = "Обои",
                        selected = settings.colorMode == AccentColorMode.AUTO_WALLPAPER,
                        onClick = { onColorModeChange(AccentColorMode.AUTO_WALLPAPER) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("color_mode_auto_btn")
                    )
                    ModePill(
                        label = "Обложка",
                        selected = settings.colorMode == AccentColorMode.AUTO_COVER,
                        onClick = { onColorModeChange(AccentColorMode.AUTO_COVER) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("color_mode_cover_btn")
                    )
                    ModePill(
                        label = "Ручной",
                        selected = settings.colorMode == AccentColorMode.MANUAL,
                        onClick = { onColorModeChange(AccentColorMode.MANUAL) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("color_mode_manual_btn")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Показываем извлечённые обоями цвета (AndroidX Palette API)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Палитра обоев:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    PaletteSwatch(colors.dominantExtracted, "Dom")
                    PaletteSwatch(colors.vibrantExtracted, "Vib")
                    PaletteSwatch(colors.mutedExtracted, "Mut")
                }

                if (settings.colorMode == AccentColorMode.MANUAL) {
                    Spacer(modifier = Modifier.height(14.dp))
                    ManualColorPickerSection(
                        currentColorArgb = settings.manualAccentArgb,
                        onPickColor = onPickManualColor,
                        onApplyHex = onApplyHex
                    )
                }
            }
        }

        // ---- Секция 3: Анимация Animated Halftone Dot Matrix ----
        item {
            SectionCard(title = "HALFTONE DOT MATRIX") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Сетка из точек поверх фона",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Автоматически берёт цвет активной темы",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                    Switch(
                        checked = settings.dotMatrixEnabled,
                        onCheckedChange = onDotEnabledChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onAccent,
                            checkedTrackColor = colors.accent
                        ),
                        modifier = Modifier.testTag("dot_matrix_toggle")
                    )
                }

                if (settings.dotMatrixEnabled) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Пресет визуализации",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val row1 = listOf(VisualizerPreset.CORNER_WAVE, VisualizerPreset.SPECTRUM_BARS)
                    val row2 = listOf(VisualizerPreset.MATRIX_RADAR, VisualizerPreset.HALFTONE_FIELD)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row1.forEach { preset ->
                            ModePill(
                                label = preset.label,
                                selected = settings.visualizerPreset == preset,
                                onClick = { onVisualizerPresetChange(preset) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("vis_preset_${preset.name.lowercase()}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row2.forEach { preset ->
                            ModePill(
                                label = preset.label,
                                selected = settings.visualizerPreset == preset,
                                onClick = { onVisualizerPresetChange(preset) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("vis_preset_${preset.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Реагировать на ритм музыки",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Анализирует сигнал ExoPlayer (без микрофона)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                        Switch(
                            checked = settings.dotMatrixReactToMusic,
                            onCheckedChange = onDotReactChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.onAccent,
                                checkedTrackColor = colors.accent
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    SliderRow(
                        label = "Плотность сетки",
                        valueText = "${(settings.dotMatrixDensity * 100).toInt()}%",
                        value = settings.dotMatrixDensity,
                        range = 0.2f..1f,
                        onChange = onDotDensityChange
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    SliderRow(
                        label = "Интенсивность волн",
                        valueText = "${(settings.dotMatrixIntensity * 100).toInt()}%",
                        value = settings.dotMatrixIntensity,
                        range = 0.1f..1f,
                        onChange = onDotIntensityChange
                    )
                }
            }
        }

        // ---- Секция 4: Звук, эквалайзер, затухание и пакетный поиск обложек ----
        item {
            SectionCard(title = "ЗВУК & ОБЛОЖКИ") {
                SliderRow(
                    label = "Плавное затухание (Fade In/Out)",
                    valueText = if (settings.fadeDurationSec <= 0.1f) "ВЫКЛ" else String.format("%.1f сек", settings.fadeDurationSec),
                    value = settings.fadeDurationSec,
                    range = 0f..5f,
                    onChange = onFadeDurationChange
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenEqualizer,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_open_eq_btn")
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isEqEnabled) "EQ: ВКЛ" else "Эквалайзер", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = onStartBatchCovers,
                        enabled = !isBatchRunning,
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_batch_covers_btn")
                    ) {
                        Icon(Icons.Rounded.ImageSearch, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (isBatchRunning) "Идёт..." else "Все обложки",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenStats,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_open_stats_btn")
                ) {
                    Icon(Icons.Rounded.BarChart, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Сводка и локальная статистика", color = colors.textPrimary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    val colors = LocalDotDeckColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.borderSubtle)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = colors.accent
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun ModePill(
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
        color = if (selected) colors.accentMuted else colors.surfaceElevated,
        border = BorderStroke(1.dp, if (selected) colors.accent else colors.borderSubtle)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) colors.accent else colors.textSecondary
            )
        }
    }
}

@Composable
private fun PaletteSwatch(color: Color, label: String) {
    val colors = LocalDotDeckColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, colors.borderSubtle, CircleShape)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    val colors = LocalDotDeckColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            Text(valueText, style = MaterialTheme.typography.labelSmall, color = colors.accent)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.borderSubtle
            )
        )
    }
}
