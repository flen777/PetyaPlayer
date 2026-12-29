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
import com.example.theme.LocalDotDeckColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Кастомный Canvas-компонент: **Animated Halftone Dot Matrix (плотная волна справа снизу)**.
 *
 * - Точки **мелкие и плотные** — создают гладкую полутоновую сетку в духе Nothing OS.
 * - Единственная волна закреплена в **правом нижнем углу экрана** (`x = width, y = height`).
 * - Базовый размер волны зависит от **громкости телефона (`volumeFraction`)**: от **25% до 90%**
 *   диагонали экрана.
 * - На паузе волна спокойно и плавно «дышит».
 * - Во время игры **каждый удар бита (`beatCount` + `beatImpulse`)** запускает чёткий
 *   упругий толчок радиуса, вспышку яркого гребня и живую рябь вдоль дуги в такт песне.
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
    dotColor: Color = LocalDotDeckColors.current.dotColor
) {
    // Базовый размер строго от 25% до 90% диагонали экрана в зависимости от громкости телефона
    val targetReach = (0.25f + volumeFraction.coerceIn(0f, 1f) * 0.65f).coerceIn(0.25f, 0.90f)
    val smoothReach by animateFloatAsState(
        targetValue = targetReach,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "volume_wave_reach"
    )

    // Упругий ударный импульс, взлетающий до 1.0 на каждом бите и быстро гаснущий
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

                // Плавный естественный спад ударного импульса (~320 мс)
                beatShock.floatValue = (beatShock.floatValue * exp(-dt * 7.8f)).coerceIn(0f, 1.15f)

                if (isPlaying) {
                    musicPhase.floatValue = (musicPhase.floatValue + dt * (2.6f + audioEnergy * 4.5f)) % (2.0 * PI).toFloat()
                }
            }
        }
    }

    // Спокойный цикл дыхания для паузы и мягкой подложки
    val infiniteTransition = rememberInfiniteTransition(label = "single_wave_idle")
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

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Центр единственной волны — правый нижний угол
        val originX = w
        val originY = h
        val maxDiag = hypot(w, h).coerceAtLeast(1f)

        // Плотная мелкая сетка (примерно в 2.5 раза плотнее прежней)
        val pxPerDp = this.density.coerceIn(1f, 4f)
        val spacing = (16.5f - safeDensity * 6.5f) * pxPerDp
        val maxRadius = spacing * 0.30f
        val minRadius = spacing * 0.035f

        val cols = (w / spacing).toInt() + 2
        val rows = (h / spacing).toInt() + 2
        val offsetX = w - (cols - 1) * spacing
        val offsetY = h - (rows - 1) * spacing

        // Спокойное дыхание на паузе; заметный живой толчок в такт биту при воспроизведении
        val breathe = sin(idlePhase) * (if (isPlaying) 0.012f else 0.020f)
        val beatExpansion = activeShock * 0.085f + activeEnergy * 0.045f
        val waveReach = (smoothReach + breathe + beatExpansion).coerceIn(0.23f, 0.96f)
        val currentMusicPhase = musicPhase.floatValue

        for (row in 0 until rows) {
            val y = offsetY + row * spacing
            if (y < -spacing || y > h + spacing) continue
            val dy = y - originY

            for (col in 0 until cols) {
                val x = offsetX + col * spacing
                if (x < -spacing || x > w + spacing) continue
                val dx = x - originX

                val dist = hypot(dx, dy)
                val distNorm = dist / maxDiag

                // Быстрое отсечение точек далеко за пределами волны ради идеальных 60 fps
                if (distNorm > waveReach + 0.16f) continue

                val angle = atan2(-dy, -dx)

                // Живая ритмичная рябь вдоль дуги, реагирующая на такт песни
                val edgeRipple = if (isPlaying) {
                    (sin(angle * 7f + currentMusicPhase) * 0.014f +
                        cos(angle * 11f - currentMusicPhase * 1.4f) * 0.008f) *
                        (0.4f + activeEnergy * 0.9f + activeShock * 0.8f)
                } else {
                    sin(angle * 3f + idlePhase) * 0.010f
                }

                val localReach = waveReach + edgeRipple
                val distToCrest = distNorm - localReach

                // 1) Полутоновое тело волны (мягкая плотная заливка от угла до гребня)
                val insideBody = if (distToCrest <= 0f) {
                    val depth = (-distToCrest / localReach.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
                    // Чёткое плавное уплотнение ближе к краю волны
                    val baseFill = (0.24f + 0.50f * (1f - depth * 0.72f)).coerceIn(0f, 1f)
                    // Лёгкий бегущий отзвук бита внутри тела волны
                    val innerBeatWave = if (isPlaying) {
                        val ripple = sin(distNorm * 22f - currentMusicPhase * 2.2f) * 0.5f + 0.5f
                        ripple * (activeEnergy * 0.22f + activeShock * 0.28f)
                    } else 0f
                    (baseFill + innerBeatWave).coerceIn(0f, 1f)
                } else {
                    0f
                }

                // 2) Единственный выразительный гребень волны, вспыхивающий в такт бита
                val crestWidth = if (isPlaying) 0.0045f + activeShock * 0.003f else 0.007f
                val crest = exp(-((abs(distToCrest)) * (abs(distToCrest))) / crestWidth) *
                    (if (isPlaying) 0.80f + activeShock * 0.55f + activeBeat * 0.25f else 0.50f)

                // 3) Деликатный след за пределами гребня
                val outsideFade = if (distToCrest > 0f) {
                    (0.16f * exp(-distToCrest * 18f)).coerceIn(0f, 0.16f)
                } else {
                    0f
                }

                val energy = (insideBody + crest + outsideFade).coerceIn(0f, 1f)
                val radius = minRadius + (maxRadius - minRadius) * energy * safeIntensity
                val alpha = if (isPlaying) {
                    (0.06f + 0.62f * energy * safeIntensity).coerceIn(0.03f, 0.76f)
                } else {
                    (0.045f + 0.34f * energy * safeIntensity).coerceIn(0.03f, 0.44f)
                }

                if (radius > 0.45f) {
                    drawCircle(
                        color = dotColor.copy(alpha = alpha),
                        radius = radius,
                        center = Offset(x, y)
                    )
                }
            }
        }
    }
}
