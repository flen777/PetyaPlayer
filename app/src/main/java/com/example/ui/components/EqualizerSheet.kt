package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.player.EqBandInfo
import com.example.player.EqPreset
import com.example.player.EqualizerState
import com.example.theme.LocalDotDeckColors

/**
 * Шторка «Звук и Эквалайзер» в стиле Teenage Engineering / Nothing OS:
 * - Включение/выключение аппаратного **Equalizer** + **BassBoost**
 * - Готовые пресеты (`FLAT`, `BASS+`, `VOCAL`, `ELECTRO`, `NIGHT`)
 * - Вертикальные точечные ползунки частот (можно тапать и тянуть пальцем!)
 * - Настройка **плавного затухания (Fade In/Out)** при Play/Pause и переключении
 * - **Таймер сна** с мягким затуханием громкости в последние 10 секунд
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EqualizerBottomSheet(
    eqState: EqualizerState,
    fadeDurationSec: Float,
    sleepTimerRemainingSec: Int,
    onDismiss: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onBandChange: (index: Int, value: Float) -> Unit,
    onBassBoostChange: (Float) -> Unit,
    onFadeDurationChange: (Float) -> Unit,
    onSetSleepTimerMinutes: (Int) -> Unit
) {
    val colors = LocalDotDeckColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceElevated,
        scrimColor = colors.background.copy(alpha = 0.72f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 4.dp)
                .testTag("equalizer_bottom_sheet")
        ) {
            // Заголовок и тумблер включения EQ
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = if (eqState.enabled) colors.accent else colors.iconInactive,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "ЭКВАЛАЙЗЕР // DSP",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (eqState.isHardwareAttached) {
                                "Активен · ${eqState.bands.size} полос"
                            } else {
                                "Будет применён при старте трека"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                }
                Switch(
                    checked = eqState.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onAccent,
                        checkedTrackColor = colors.accent
                    ),
                    modifier = Modifier.testTag("eq_enable_switch")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Пресеты
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EqPreset.entries.filter { it != EqPreset.CUSTOM }.forEach { preset ->
                    val selected = eqState.activePreset == preset && eqState.enabled
                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectPreset(preset) }
                            .testTag("eq_preset_${preset.name.lowercase()}"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) colors.accentMuted else colors.surface,
                        border = BorderStroke(1.dp, if (selected) colors.accent else colors.borderSubtle)
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) colors.accent else colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Матричные вертикальные столбики эквалайзера
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.borderSubtle)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(eqState.maxDbLabel, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                        Text("0 dB", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                        Text(eqState.minDbLabel, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        eqState.bands.forEach { band ->
                            DotMatrixEqBand(
                                band = band,
                                enabled = eqState.enabled,
                                onValueChange = { onBandChange(band.index, it) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Усиление басов (BassBoost)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Усиление баса (Bass Boost)", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                Text("${(eqState.bassBoost * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = colors.accent)
            }
            Slider(
                value = eqState.bassBoost,
                onValueChange = onBassBoostChange,
                enabled = eqState.enabled,
                colors = SliderDefaults.colors(
                    thumbColor = colors.accent,
                    activeTrackColor = colors.accent,
                    inactiveTrackColor = colors.borderSubtle
                ),
                modifier = Modifier.testTag("eq_bass_slider")
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Плавное затухание (Fade In / Out)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.borderSubtle)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "ПЛАВНОЕ ЗАТУХАНИЕ (FADE)",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent
                        )
                        Text(
                            text = if (fadeDurationSec <= 0.1f) "ВЫКЛ" else String.format("%.1f сек", fadeDurationSec),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Мягкий вход/затухание при паузе, запуске и в конце каждого трека.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Slider(
                        value = fadeDurationSec,
                        onValueChange = onFadeDurationChange,
                        valueRange = 0f..5f,
                        colors = SliderDefaults.colors(
                            thumbColor = colors.accent,
                            activeTrackColor = colors.accent,
                            inactiveTrackColor = colors.borderSubtle
                        ),
                        modifier = Modifier.testTag("fade_duration_slider")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Таймер сна с плавным затуханием
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = null,
                                tint = if (sleepTimerRemainingSec > 0) colors.accent else colors.iconInactive,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ТАЙМЕР СНА",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textPrimary
                            )
                        }
                        if (sleepTimerRemainingSec > 0) {
                            Text(
                                text = formatTimer(sleepTimerRemainingSec),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.accent
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0 to "ВЫКЛ", 5 to "5м", 15 to "15м", 30 to "30м", 60 to "60м").forEach { (mins, label) ->
                            val isActive = if (mins == 0) sleepTimerRemainingSec == 0
                            else sleepTimerRemainingSec > 0 && kotlin.math.abs(sleepTimerRemainingSec - mins * 60) < 60
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSetSleepTimerMinutes(mins) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isActive) colors.accentMuted else colors.surfaceElevated,
                                border = BorderStroke(1.dp, if (isActive) colors.accent else colors.borderSubtle)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isActive) colors.accent else colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))
        }
    }
}

@Composable
private fun DotMatrixEqBand(
    band: EqBandInfo,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDotDeckColors.current
    val dotsCount = 11
    val fraction = ((band.levelNormalized + 1f) / 2f).coerceIn(0f, 1f)
    val activeDots = (fraction * dotsCount).toInt().coerceIn(0, dotsCount)

    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .width(48.dp)
                .height(148.dp)
                .pointerInput(band.index, enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { offset ->
                        val norm = 1f - (offset.y / size.height).coerceIn(0f, 1f)
                        onValueChange(norm * 2f - 1f)
                    }
                }
                .pointerInput(band.index, enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures { change, _ ->
                        change.consume()
                        val norm = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                        onValueChange(norm * 2f - 1f)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                for (row in (dotsCount - 1) downTo 0) {
                    val isLit = row < activeDots
                    val isCenterLine = row == dotsCount / 2
                    Box(
                        modifier = Modifier
                            .size(width = if (isCenterLine) 18.dp else 12.dp, height = 8.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isLit && enabled -> colors.accent.copy(alpha = 0.55f + (row.toFloat() / dotsCount) * 0.45f)
                                    isLit && !enabled -> colors.textSecondary.copy(alpha = 0.35f)
                                    else -> colors.borderSubtle
                                }
                            )
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = band.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) colors.textPrimary else colors.textSecondary
        )
    }
}

private fun formatTimer(totalSec: Int): String {
    val m = totalSec / 60
    val s = totalSec % 60
    return String.format("%02d:%02d", m, s)
}
