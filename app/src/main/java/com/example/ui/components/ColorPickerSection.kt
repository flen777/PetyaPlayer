package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.theme.LocalDotDeckColors
import com.example.theme.toHexRgb
import com.example.ui.theme.DotDeckPresets

/**
 * Секция ручного выбора цвета иконок, кнопок и Dot Matrix:
 * - 8 готовых индустриальных пресетов (Nothing OS / Teenage Engineering)
 * - Плавный Hue-слайдер спектра
 * - Прямой ввод HEX-кода (например, #00E5FF)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualColorPickerSection(
    currentColorArgb: Int,
    onPickColor: (Color) -> Unit,
    onApplyHex: (String) -> Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalDotDeckColors.current
    var hexInput by remember(currentColorArgb) { mutableStateOf(currentColorArgb.toHexRgb()) }
    var hue by remember {
        mutableFloatStateOf(
            FloatArray(3).also { android.graphics.Color.colorToHSV(currentColorArgb, it) }[0]
        )
    }

    LaunchedEffect(currentColorArgb) {
        hexInput = currentColorArgb.toHexRgb()
    }

    val spectrumBrush = remember {
        Brush.horizontalGradient(
            listOf(
                Color.hsv(0f, 0.9f, 1f),
                Color.hsv(60f, 0.9f, 1f),
                Color.hsv(120f, 0.9f, 1f),
                Color.hsv(180f, 0.9f, 1f),
                Color.hsv(240f, 0.9f, 1f),
                Color.hsv(300f, 0.9f, 1f),
                Color.hsv(360f, 0.9f, 1f)
            )
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "ГОТОВЫЕ ПРЕСЕТЫ",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(8.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DotDeckPresets.forEach { preset ->
                val isSelected = (currentColorArgb and 0xFFFFFF) == (android.graphics.Color.parseColor(preset.hex) and 0xFFFFFF)
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onPickColor(preset.color) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) preset.color.copy(alpha = 0.2f) else colors.surfaceElevated,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) preset.color else colors.borderSubtle
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(preset.color)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = preset.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "СПЕКТР ОТТЕНКА",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(spectrumBrush)
        )
        Slider(
            value = hue,
            onValueChange = {
                hue = it
                onPickColor(Color.hsv(it, 0.88f, 1f))
            },
            valueRange = 0f..360f,
            colors = SliderDefaults.colors(
                thumbColor = Color.hsv(hue, 0.88f, 1f),
                activeTrackColor = Color.Transparent,
                inactiveTrackColor = Color.Transparent
            ),
            modifier = Modifier.testTag("hue_slider")
        )

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(currentColorArgb))
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(10.dp))
            )
            Spacer(modifier = Modifier.width(10.dp))
            OutlinedTextField(
                value = hexInput,
                onValueChange = { hexInput = it.take(9) },
                singleLine = true,
                label = { Text("HEX", style = MaterialTheme.typography.labelSmall) },
                placeholder = { Text("#FF3B30") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.borderSubtle,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    cursorColor = colors.accent,
                    focusedLabelColor = colors.accent
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("hex_color_input")
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = { onApplyHex(hexInput) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .height(52.dp)
                    .testTag("apply_hex_button")
            ) {
                Text("OK", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
