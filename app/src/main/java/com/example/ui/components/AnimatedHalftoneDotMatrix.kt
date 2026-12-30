package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.example.theme.LocalDotDeckColors
import com.example.theme.VisualizerPreset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Кастомный Canvas-компонент **Animated Halftone Dot Matrix** с 4 пресетами:
 * - [VisualizerPreset.CORNER_WAVE]   — плотная волна из правого нижнего угла (размер от громкости 25%–90%)
 * - [VisualizerPreset.SPECTRUM_BARS] — матричные вертикальные столбики эквалайзера снизу экрана
 * - [VisualizerPreset.MATRIX_RADAR]  — концентрические кольца / радар по центру с ударным импульсом бита
 * - [VisualizerPreset.HALFTONE_FIELD]— равномерное диагональное поле полутоновых волн в стиле Nothing OS
 */
@Composable
fun AnimatedHalftoneDotMatrix(
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    audioEnergy: Float = 0f,
    beatImpulse: Float = 0f,
    beatCount: Int = 0,
    volumeFraction: Float = 0.5f,
    density: Float = 0.75f,
    intensity: Float = 0.75f,
    preset: VisualizerPreset = VisualizerPreset.CORNER_WAVE,
    dotColor: Color = LocalDotDeckColors.current.dotColor
) {
    // Базовый размер волны от 25% до 90% в зависимости от громкости телефона
    val targetReach = (0.25f + volumeFraction.coerceIn(0f, 1f) * 0.65f).coerceIn(0.25f, 0.90f)
    val smoothReach by animateFloatAsState(
        targetValue = targetReach,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "volume_wave_reach"
    )

    val beatShock = remember { mutableFloatStateOf(0f) }
    val musicPhase = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(beatCount, isPlaying) {
        if (isPlaying && beatCount > 0) {
            beatShock.floatValue = (0.65f + beatImpulse * 0.55f).coerceIn(0.65f, 1.15f)
        }
    }

    LaunchedEffect(isPlaying) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nowNanos ->
                if (lastNanos == 0L) {
                    lastNanos = nowNanos
                    return@withFrameNanos
                }
                val dt = ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = nowNanos

                beatShock.floatValue = (beatShock.floatValue * exp(-dt * 7.8f)).coerceIn(0f, 1.15f)
                if (isPlaying) {
                    musicPhase.floatValue = (musicPhase.floatValue + dt * (2.6f + audioEnergy * 4.5f)) % (2.0 * PI).toFloat()
                }
            }
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "dot_matrix_idle")
    val idlePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "idle_wave_phase"
    )

    val safeDensity = density.coerceIn(0.2f, 1f)
    val safeIntensity = intensity.coerceIn(0.1f, 1f)
    val activeEnergy = if (isPlaying) audioEnergy.coerceIn(0f, 1f) else 0f
    val activeShock = if (isPlaying) beatShock.floatValue else 0f
    val activeBeat = if (isPlaying) beatImpulse.coerceIn(0f, 1f) else 0f
    val currentMusicPhase = musicPhase.floatValue

    Canvas(modifier = modifier.fillMaxSize()) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        when (preset) {
            VisualizerPreset.CORNER_WAVE -> drawCornerWave(
                dotColor = dotColor,
                isPlaying = isPlaying,
                smoothReach = smoothReach,
                idlePhase = idlePhase,
                musicPhase = currentMusicPhase,
                activeEnergy = activeEnergy,
                activeShock = activeShock,
                activeBeat = activeBeat,
                safeDensity = safeDensity,
                safeIntensity = safeIntensity
            )
            VisualizerPreset.SPECTRUM_BARS -> drawSpectrumBars(
                dotColor = dotColor,
                isPlaying = isPlaying,
                smoothReach = smoothReach,
                idlePhase = idlePhase,
                musicPhase = currentMusicPhase,
                activeEnergy = activeEnergy,
                activeShock = activeShock,
                safeDensity = safeDensity,
                safeIntensity = safeIntensity
            )
            VisualizerPreset.MATRIX_RADAR -> drawMatrixRadar(
                dotColor = dotColor,
                isPlaying = isPlaying,
                smoothReach = smoothReach,
                idlePhase = idlePhase,
                musicPhase = currentMusicPhase,
                activeEnergy = activeEnergy,
                activeShock = activeShock,
                safeDensity = safeDensity,
                safeIntensity = safeIntensity
            )
            VisualizerPreset.HALFTONE_FIELD -> drawHalftoneField(
                dotColor = dotColor,
                isPlaying = isPlaying,
                idlePhase = idlePhase,
                musicPhase = currentMusicPhase,
                activeEnergy = activeEnergy,
                activeShock = activeShock,
                safeDensity = safeDensity,
                safeIntensity = safeIntensity
            )
        }
    }
}

private fun DrawScope.drawCornerWave(
    dotColor: Color,
    isPlaying: Boolean,
    smoothReach: Float,
    idlePhase: Float,
    musicPhase: Float,
    activeEnergy: Float,
    activeShock: Float,
    activeBeat: Float,
    safeDensity: Float,
    safeIntensity: Float
) {
    val w = size.width
    val h = size.height
    val originX = w
    val originY = h
    val maxDiag = hypot(w, h).coerceAtLeast(1f)

    val pxPerDp = this.density.coerceIn(1f, 4f)
    val spacing = (16.5f - safeDensity * 6.5f) * pxPerDp
    val maxRadius = spacing * 0.30f
    val minRadius = spacing * 0.035f

    val cols = (w / spacing).toInt() + 2
    val rows = (h / spacing).toInt() + 2
    val offsetX = w - (cols - 1) * spacing
    val offsetY = h - (rows - 1) * spacing

    val breathe = sin(idlePhase) * (if (isPlaying) 0.012f else 0.020f)
    val beatExpansion = activeShock * 0.085f + activeEnergy * 0.045f
    val waveReach = (smoothReach + breathe + beatExpansion).coerceIn(0.23f, 0.96f)

    for (row in 0 until rows) {
        val y = offsetY + row * spacing
        if (y < -spacing || y > h + spacing) continue
        val dy = y - originY

        for (col in 0 until cols) {
            val x = offsetX + col * spacing
            if (x < -spacing || x > w + spacing) continue
            val dx = x - originX

            val distNorm = hypot(dx, dy) / maxDiag
            if (distNorm > waveReach + 0.16f) continue

            val angle = atan2(-dy, -dx)
            val edgeRipple = if (isPlaying) {
                (sin(angle * 7f + musicPhase) * 0.014f +
                    cos(angle * 11f - musicPhase * 1.4f) * 0.008f) *
                    (0.4f + activeEnergy * 0.9f + activeShock * 0.8f)
            } else {
                sin(angle * 3f + idlePhase) * 0.010f
            }

            val localReach = waveReach + edgeRipple
            val distToCrest = distNorm - localReach

            val insideBody = if (distToCrest <= 0f) {
                val depth = (-distToCrest / localReach.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
                val baseFill = (0.24f + 0.50f * (1f - depth * 0.72f)).coerceIn(0f, 1f)
                val innerBeatWave = if (isPlaying) {
                    val ripple = sin(distNorm * 22f - musicPhase * 2.2f) * 0.5f + 0.5f
                    ripple * (activeEnergy * 0.22f + activeShock * 0.28f)
                } else 0f
                (baseFill + innerBeatWave).coerceIn(0f, 1f)
            } else 0f

            val crestWidth = if (isPlaying) 0.0045f + activeShock * 0.003f else 0.007f
            val crest = exp(-((abs(distToCrest)) * (abs(distToCrest))) / crestWidth) *
                (if (isPlaying) 0.80f + activeShock * 0.55f + activeBeat * 0.25f else 0.50f)

            val outsideFade = if (distToCrest > 0f) {
                (0.16f * exp(-distToCrest * 18f)).coerceIn(0f, 0.16f)
            } else 0f

            val energy = (insideBody + crest + outsideFade).coerceIn(0f, 1f)
            val radius = minRadius + (maxRadius - minRadius) * energy * safeIntensity
            val alpha = if (isPlaying) {
                (0.06f + 0.62f * energy * safeIntensity).coerceIn(0.03f, 0.76f)
            } else {
                (0.045f + 0.34f * energy * safeIntensity).coerceIn(0.03f, 0.44f)
            }

            if (radius > 0.45f) {
                drawCircle(dotColor.copy(alpha = alpha), radius, Offset(x, y))
            }
        }
    }
}

private fun DrawScope.drawSpectrumBars(
    dotColor: Color,
    isPlaying: Boolean,
    smoothReach: Float,
    idlePhase: Float,
    musicPhase: Float,
    activeEnergy: Float,
    activeShock: Float,
    safeDensity: Float,
    safeIntensity: Float
) {
    val w = size.width
    val h = size.height
    val pxPerDp = this.density.coerceIn(1f, 4f)
    val colSpacing = (20f - safeDensity * 8f) * pxPerDp
    val rowSpacing = (16f - safeDensity * 5f) * pxPerDp
    val cols = (w / colSpacing).toInt().coerceAtLeast(8)
    val maxRows = ((h * 0.62f) / rowSpacing).toInt().coerceAtLeast(6)
    val startX = (w - (cols - 1) * colSpacing) * 0.5f
    val dotMaxRadius = min(colSpacing, rowSpacing) * 0.30f

    val reachBoost = 0.45f + smoothReach * 0.55f

    for (c in 0 until cols) {
        val normX = c.toFloat() / (cols - 1).coerceAtLeast(1)
        val centerArch = 1f - abs(normX - 0.5f) * 1.45f
        val baseWave = if (isPlaying) {
            val w1 = sin(normX * 14f + musicPhase * 1.8f) * 0.5f + 0.5f
            val w2 = cos(normX * 23f - musicPhase * 2.5f) * 0.5f + 0.5f
            val peak = (w1 * 0.6f + w2 * 0.4f) * (0.35f + activeEnergy * 0.85f + activeShock * 0.70f)
            (0.14f + peak * (0.45f + centerArch.coerceAtLeast(0f) * 0.55f)) * reachBoost
        } else {
            val idle = sin(normX * 6f + idlePhase) * 0.5f + 0.5f
            (0.08f + idle * 0.16f) * reachBoost
        }

        val activeHeightRows = (baseWave.coerceIn(0f, 1f) * maxRows).toInt().coerceAtLeast(1)
        val x = startX + c * colSpacing

        for (r in 0 until activeHeightRows) {
            val y = h - rowSpacing * 0.7f - r * rowSpacing
            if (y < 0f) break
            val frac = r.toFloat() / activeHeightRows.coerceAtLeast(1)
            val isCap = r == activeHeightRows - 1
            val energy = if (isCap && isPlaying) 1f else (0.35f + 0.55f * (1f - frac * 0.6f))
            val radius = dotMaxRadius * energy * (0.6f + 0.4f * safeIntensity)
            val alpha = if (isPlaying) {
                ((if (isCap) 0.78f else 0.20f + 0.44f * frac) * safeIntensity).coerceIn(0.06f, 0.82f)
            } else {
                ((0.12f + 0.22f * frac) * safeIntensity).coerceIn(0.05f, 0.36f)
            }
            if (radius > 0.5f) {
                drawCircle(dotColor.copy(alpha = alpha), radius, Offset(x, y))
            }
        }
    }
}

private fun DrawScope.drawMatrixRadar(
    dotColor: Color,
    isPlaying: Boolean,
    smoothReach: Float,
    idlePhase: Float,
    musicPhase: Float,
    activeEnergy: Float,
    activeShock: Float,
    safeDensity: Float,
    safeIntensity: Float
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.45f
    val maxR = hypot(w * 0.55f, h * 0.55f).coerceAtLeast(1f)
    val pxPerDp = this.density.coerceIn(1f, 4f)
    val spacing = (18f - safeDensity * 6.5f) * pxPerDp
    val maxRadius = spacing * 0.31f

    val cols = (w / spacing).toInt() + 1
    val rows = (h / spacing).toInt() + 1
    val startX = (w - (cols - 1) * spacing) * 0.5f
    val startY = (h - (rows - 1) * spacing) * 0.5f

    val waveSpeed = if (isPlaying) musicPhase * 1.9f else idlePhase
    val outerLimit = (0.38f + smoothReach * 0.58f + activeShock * 0.08f).coerceIn(0.35f, 1.0f)

    for (row in 0 until rows) {
        val y = startY + row * spacing
        val dy = y - cy
        for (col in 0 until cols) {
            val x = startX + col * spacing
            val dx = x - cx
            val distNorm = hypot(dx, dy) / maxR
            if (distNorm > outerLimit + 0.08f) continue

            val angle = atan2(dy, dx)
            val rings = sin(distNorm * 24f - waveSpeed) * 0.5f + 0.5f
            val sweep = sin(angle * 2f - waveSpeed * 0.7f) * 0.5f + 0.5f
            val ringEnergy = if (isPlaying) {
                (rings * 0.72f + sweep * 0.28f) * (0.45f + activeEnergy * 0.55f + activeShock * 0.65f)
            } else {
                rings * 0.42f + sweep * 0.12f
            }

            val fadeOut = (1f - (distNorm / outerLimit)).coerceIn(0f, 1f)
            val energy = (ringEnergy * (0.35f + 0.65f * fadeOut)).coerceIn(0f, 1f)
            val radius = maxRadius * (0.14f + 0.86f * energy) * safeIntensity
            val alpha = (energy * (if (isPlaying) 0.74f else 0.40f) * safeIntensity).coerceIn(0f, 0.78f)
            if (radius > 0.55f && alpha > 0.04f) {
                drawCircle(dotColor.copy(alpha = alpha), radius, Offset(x, y))
            }
        }
    }
}

private fun DrawScope.drawHalftoneField(
    dotColor: Color,
    isPlaying: Boolean,
    idlePhase: Float,
    musicPhase: Float,
    activeEnergy: Float,
    activeShock: Float,
    safeDensity: Float,
    safeIntensity: Float
) {
    val w = size.width
    val h = size.height
    val pxPerDp = this.density.coerceIn(1f, 4f)
    val spacing = (20f - safeDensity * 7.5f) * pxPerDp
    val maxRadius = spacing * 0.28f

    val cols = (w / spacing).toInt() + 1
    val rows = (h / spacing).toInt() + 1
    val startX = (w - (cols - 1) * spacing) * 0.5f
    val startY = (h - (rows - 1) * spacing) * 0.5f
    val phase = if (isPlaying) musicPhase else idlePhase

    for (row in 0 until rows) {
        val y = startY + row * spacing
        val ny = y / h
        for (col in 0 until cols) {
            val x = startX + col * spacing
            val nx = x / w

            val wave = (sin((nx * 5f + ny * 4f) * PI.toFloat() * 0.5f + phase) * 0.5f + 0.5f) *
                (cos((nx * 3f - ny * 6f) * 1.1f - phase * 0.8f) * 0.5f + 0.5f)
            val energy = if (isPlaying) {
                (wave * (0.50f + activeEnergy * 0.60f + activeShock * 0.55f)).coerceIn(0f, 1f)
            } else {
                (wave * 0.48f).coerceIn(0f, 1f)
            }

            val radius = maxRadius * (0.12f + 0.88f * energy) * safeIntensity
            val alpha = ((0.03f + 0.56f * energy) * safeIntensity).coerceIn(0.02f, 0.62f)
            if (radius > 0.5f) {
                drawCircle(dotColor.copy(alpha = alpha), radius, Offset(x, y))
            }
        }
    }
}
