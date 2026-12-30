package com.example.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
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
 * Рендерит для виджетов:
 * 1) Полутоновую матрицу точек слева (повторяет стиль и выбранный пресет фона приложения)
 * 2) Сегментную полоску эквалайзера/бита, которая плавно реагирует на RMS и ударные импульсы
 *
 * Потокобезопасен (создаёт локальные Paint/Path/RectF или вызывается с фонового потока рендера).
 */
object WidgetVisualRenderer {

    fun renderLeftDotMatrix(
        width: Int,
        height: Int,
        cornerRadiusPx: Float,
        accentArgb: Int,
        isPlaying: Boolean,
        energy: Float,
        beatImpulse: Float,
        phase: Float,
        preset: VisualizerPreset
    ): Bitmap {
        val safeW = width.coerceAtLeast(16)
        val safeH = height.coerceAtLeast(16)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val rgb = accentArgb and 0x00FFFFFF

        val clipPath = Path().apply {
            addRoundRect(
                RectF(0f, 0f, safeW.toFloat(), safeH.toFloat()),
                cornerRadiusPx,
                cornerRadiusPx,
                Path.Direction.CW
            )
        }
        canvas.save()
        canvas.clipPath(clipPath)

        val safeEnergy = if (isPlaying) energy.coerceIn(0f, 1f) else 0f
        val safeBeat = if (isPlaying) beatImpulse.coerceIn(0f, 1f) else 0f

        when (preset) {
            VisualizerPreset.CORNER_WAVE -> drawLeftCornerWave(
                canvas, dotPaint, safeW.toFloat(), safeH.toFloat(), rgb, isPlaying, safeEnergy, safeBeat, phase
            )
            VisualizerPreset.SPECTRUM_BARS -> drawLeftSpectrumBars(
                canvas, dotPaint, safeW.toFloat(), safeH.toFloat(), rgb, isPlaying, safeEnergy, safeBeat, phase
            )
            VisualizerPreset.MATRIX_RADAR -> drawLeftMatrixRadar(
                canvas, dotPaint, safeW.toFloat(), safeH.toFloat(), rgb, isPlaying, safeEnergy, safeBeat, phase
            )
            VisualizerPreset.HALFTONE_FIELD -> drawLeftHalftoneField(
                canvas, dotPaint, safeW.toFloat(), safeH.toFloat(), rgb, isPlaying, safeEnergy, safeBeat, phase
            )
        }

        canvas.restore()
        return bitmap
    }

    private fun withAlpha(rgb: Int, alphaFraction: Float): Int {
        val a = (alphaFraction * 255f).toInt().coerceIn(0, 255)
        return (a shl 24) or rgb
    }

    private fun drawLeftCornerWave(
        canvas: Canvas,
        paint: Paint,
        w: Float,
        h: Float,
        rgb: Int,
        isPlaying: Boolean,
        energy: Float,
        beat: Float,
        phase: Float
    ) {
        val maxDist = hypot(w, h).coerceAtLeast(1f)
        val spacing = (min(w, h) / 6.8f).coerceIn(6.5f, 12f)
        val maxRadius = spacing * 0.34f
        val minRadius = spacing * 0.05f

        val maxX = w * 0.80f
        val cols = (maxX / spacing).toInt() + 2
        val rows = (h / spacing).toInt() + 2
        val reachBase = 0.43f + (if (isPlaying) 0.14f + energy * 0.14f + beat * 0.12f else 0.03f)
        val waveReach = (reachBase + sin(phase) * 0.025f).coerceIn(0.36f, 0.78f)
        val invMaskW = 1f / (w * 0.76f).coerceAtLeast(1f)
        val invReach = 1f / waveReach.coerceAtLeast(0.1f)

        for (r in 0 until rows) {
            val y = h - r * spacing
            if (y < -spacing) continue
            val dy = y - h

            for (c in 0 until cols) {
                val x = c * spacing
                if (x > maxX) break

                val distNorm = hypot(x, dy) / maxDist
                if (distNorm > waveReach + 0.15f) continue

                val angle = atan2(-dy, if (x > 0.001f) x else 0.001f)
                val edgeRipple = if (isPlaying) {
                    (sin(angle * 7f + phase * 1.4f) * 0.020f +
                        cos(angle * 11f - phase * 1.9f) * 0.012f) *
                        (0.45f + energy * 0.9f + beat * 0.8f)
                } else {
                    sin(angle * 3f + phase) * 0.012f
                }

                val distToCrest = distNorm - (waveReach + edgeRipple)

                val insideBody = if (distToCrest <= 0f) {
                    val depth = (-distToCrest * invReach).coerceIn(0f, 1f)
                    val baseFill = (0.30f + 0.50f * (1f - depth * 0.65f)).coerceIn(0f, 1f)
                    val ripple = if (isPlaying) {
                        (sin(distNorm * 22f - phase * 2.4f) * 0.5f + 0.5f) * (energy * 0.24f + beat * 0.28f)
                    } else 0f
                    (baseFill + ripple).coerceIn(0f, 1f)
                } else 0f

                val crestWidth = if (isPlaying) 0.0055f + beat * 0.004f else 0.008f
                val crest = exp(-(distToCrest * distToCrest) / crestWidth) *
                    (if (isPlaying) 0.85f + beat * 0.55f else 0.48f)

                val outsideFade = if (distToCrest > 0f) {
                    (0.18f * exp(-distToCrest * 16f)).coerceIn(0f, 0.18f)
                } else 0f

                val leftMask = (1f - x * invMaskW).coerceIn(0f, 1f)
                val dotEnergy = ((insideBody + crest + outsideFade) * (0.28f + 0.72f * leftMask)).coerceIn(0f, 1f)
                val radius = minRadius + (maxRadius - minRadius) * dotEnergy
                val alpha = (if (isPlaying) {
                    (0.08f + 0.68f * dotEnergy).coerceIn(0f, 0.78f)
                } else {
                    (0.06f + 0.36f * dotEnergy).coerceIn(0f, 0.44f)
                }) * leftMask

                if (radius > 0.55f && alpha > 0.03f) {
                    paint.color = withAlpha(rgb, alpha)
                    canvas.drawCircle(x, y, radius, paint)
                }
            }
        }
    }

    private fun drawLeftSpectrumBars(
        canvas: Canvas,
        paint: Paint,
        w: Float,
        h: Float,
        rgb: Int,
        isPlaying: Boolean,
        energy: Float,
        beat: Float,
        phase: Float
    ) {
        val spacing = (min(w, h) / 6.8f).coerceIn(6.5f, 12f)
        val dotMaxRadius = spacing * 0.34f
        val cols = ((w * 0.62f) / spacing).toInt().coerceAtLeast(6)
        val maxRows = ((h * 0.92f) / spacing).toInt().coerceAtLeast(4)

        for (c in 0 until cols) {
            val normX = c.toFloat() / (cols - 1).coerceAtLeast(1)
            val leftFade = (1f - normX * 0.85f).coerceIn(0.15f, 1f)
            val wave = if (isPlaying) {
                val w1 = sin(normX * 9f + phase * 2.1f) * 0.5f + 0.5f
                val w2 = cos(normX * 15f - phase * 2.8f) * 0.5f + 0.5f
                val peak = (w1 * 0.6f + w2 * 0.4f) * (0.42f + energy * 0.75f + beat * 0.65f)
                (0.18f + peak * 0.78f) * leftFade
            } else {
                val idle = sin(normX * 4.5f + phase) * 0.5f + 0.5f
                (0.14f + idle * 0.28f) * leftFade
            }
            val activeRows = (wave.coerceIn(0f, 1f) * maxRows).toInt().coerceAtLeast(1)
            val x = spacing * 0.6f + c * spacing

            for (r in 0 until activeRows) {
                val y = h - spacing * 0.6f - r * spacing
                if (y < 0f) break
                val frac = r.toFloat() / activeRows.coerceAtLeast(1)
                val isCap = r == activeRows - 1
                val dotEnergy = if (isCap && isPlaying) 1f else (0.35f + 0.55f * (1f - frac * 0.5f))
                val radius = dotMaxRadius * dotEnergy
                val alpha = (if (isPlaying) {
                    if (isCap) 0.80f else 0.20f + 0.42f * frac
                } else {
                    0.14f + 0.20f * frac
                }) * leftFade

                paint.color = withAlpha(rgb, alpha)
                canvas.drawCircle(x, y, radius, paint)
            }
        }
    }

    private fun drawLeftMatrixRadar(
        canvas: Canvas,
        paint: Paint,
        w: Float,
        h: Float,
        rgb: Int,
        isPlaying: Boolean,
        energy: Float,
        beat: Float,
        phase: Float
    ) {
        val cx = w * 0.14f
        val cy = h * 0.5f
        val maxR = hypot(w * 0.56f, h * 0.65f).coerceAtLeast(1f)
        val spacing = (min(w, h) / 6.8f).coerceIn(6.5f, 12f)
        val maxRadius = spacing * 0.35f
        val cols = ((w * 0.76f) / spacing).toInt() + 1
        val rows = (h / spacing).toInt() + 1
        val waveSpeed = if (isPlaying) phase * 2.2f else phase

        for (r in 0 until rows) {
            val y = spacing * 0.5f + r * spacing
            val dy = y - cy
            for (c in 0 until cols) {
                val x = spacing * 0.5f + c * spacing
                val dx = x - cx
                val distNorm = hypot(dx, dy) / maxR
                if (distNorm > 1.0f) continue

                val rings = sin(distNorm * 18f - waveSpeed) * 0.5f + 0.5f
                val ringEnergy = if (isPlaying) {
                    rings * (0.48f + energy * 0.55f + beat * 0.65f)
                } else {
                    rings * 0.45f
                }
                val fadeOut = (1f - distNorm).coerceIn(0f, 1f)
                val dotEnergy = (ringEnergy * (0.28f + 0.72f * fadeOut)).coerceIn(0f, 1f)
                val radius = maxRadius * (0.18f + 0.82f * dotEnergy)
                val alpha = dotEnergy * (if (isPlaying) 0.72f else 0.38f)

                if (radius > 0.55f && alpha > 0.03f) {
                    paint.color = withAlpha(rgb, alpha)
                    canvas.drawCircle(x, y, radius, paint)
                }
            }
        }
    }

    private fun drawLeftHalftoneField(
        canvas: Canvas,
        paint: Paint,
        w: Float,
        h: Float,
        rgb: Int,
        isPlaying: Boolean,
        energy: Float,
        beat: Float,
        phase: Float
    ) {
        val spacing = (min(w, h) / 6.8f).coerceIn(6.5f, 12f)
        val maxRadius = spacing * 0.33f
        val cols = ((w * 0.76f) / spacing).toInt() + 1
        val rows = (h / spacing).toInt() + 1

        for (r in 0 until rows) {
            val y = spacing * 0.5f + r * spacing
            val ny = y / h
            for (c in 0 until cols) {
                val x = spacing * 0.5f + c * spacing
                val nx = x / w
                val leftMask = (1f - (nx / 0.75f)).coerceIn(0f, 1f)
                if (leftMask <= 0.02f) continue

                val wave = (sin((nx * 6f + ny * 4f) * PI.toFloat() * 0.5f + phase) * 0.5f + 0.5f) *
                    (cos((nx * 3f - ny * 6f) * 1.1f - phase * 0.8f) * 0.5f + 0.5f)
                val dotEnergy = if (isPlaying) {
                    (wave * (0.55f + energy * 0.6f + beat * 0.55f)).coerceIn(0f, 1f)
                } else {
                    (wave * 0.52f).coerceIn(0f, 1f)
                }
                val radius = maxRadius * (0.15f + 0.85f * dotEnergy)
                val alpha = (0.06f + 0.64f * dotEnergy) * leftMask

                if (radius > 0.55f && alpha > 0.03f) {
                    paint.color = withAlpha(rgb, alpha)
                    canvas.drawCircle(x, y, radius, paint)
                }
            }
        }
    }

    /**
     * Рисует горизонтальную полоску вертикальных LED-сегментов, плавно двигающихся под бит.
     */
    fun renderBeatBar(
        width: Int,
        height: Int,
        accentArgb: Int,
        isPlaying: Boolean,
        energy: Float,
        beatImpulse: Float,
        phase: Float,
        barCount: Int
    ): Bitmap {
        val safeW = width.coerceAtLeast(32)
        val safeH = height.coerceAtLeast(8)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val barRect = RectF()
        val rgb = accentArgb and 0x00FFFFFF

        val count = barCount.coerceAtLeast(10)
        val gap = (safeW / (count * 3.1f)).coerceIn(2f, 4.5f)
        val barW = ((safeW - gap * (count - 1)) / count).coerceAtLeast(2f)
        val corner = barW * 0.5f
        val safeEnergy = if (isPlaying) energy.coerceIn(0f, 1f) else 0f
        val safeBeat = if (isPlaying) beatImpulse.coerceIn(0f, 1f) else 0f
        val centerY = safeH * 0.5f

        for (i in 0 until count) {
            val norm = i.toFloat() / (count - 1).coerceAtLeast(1)
            val level = if (isPlaying) {
                val w1 = sin(norm * 10f - phase * 2.5f) * 0.5f + 0.5f
                val w2 = cos(norm * 17f + phase * 3.2f) * 0.5f + 0.5f
                val envelope = 0.62f + 0.38f * (1f - abs(norm - 0.35f) * 1.15f).coerceIn(0f, 1f)
                val pulse = (w1 * 0.58f + w2 * 0.42f) * (0.34f + safeEnergy * 0.72f + safeBeat * 0.60f)
                (0.18f + pulse * envelope).coerceIn(0.18f, 1f)
            } else {
                val rest = sin(norm * 6f) * 0.5f + 0.5f
                0.18f + rest * 0.14f
            }

            val barH = (safeH * level).coerceAtLeast(barW.coerceAtMost(safeH * 0.28f))
            val left = i * (barW + gap)
            val top = (centerY - barH * 0.5f).coerceAtLeast(0f)
            val bottom = (centerY + barH * 0.5f).coerceAtMost(safeH.toFloat())
            barRect.set(left, top, left + barW, bottom)

            val isHot = isPlaying && (level > 0.46f || (safeBeat > 0.34f && norm < 0.75f))
            barPaint.color = if (isHot) {
                withAlpha(rgb, (0.74f + level * 0.26f).coerceIn(0.74f, 1f))
            } else if (isPlaying) {
                withAlpha(rgb, (0.38f + level * 0.28f).coerceIn(0.38f, 0.66f))
            } else {
                withAlpha(0xFFFFFF, (0.18f + level * 0.16f).coerceIn(0.18f, 0.36f))
            }
            canvas.drawRoundRect(barRect, corner, corner, barPaint)
        }

        return bitmap
    }
}
