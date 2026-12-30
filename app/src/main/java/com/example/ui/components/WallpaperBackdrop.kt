package com.example.ui.components

import android.database.ContentObserver
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.theme.AccentColorMode
import com.example.theme.AppearanceSettings
import com.example.theme.LocalDotDeckColors
import com.example.theme.ThemeManager

/**
 * Наблюдает за системной громкостью мультимедиа (`STREAM_MUSIC`) без дополнительных разрешений.
 * Возвращает нормализованное значение от `0f` (без звука) до `1f` (максимальная громкость).
 */
@Composable
private fun rememberMediaVolumeFraction(): Float {
    val context = LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(AudioManager::class.java)
    }

    fun readFraction(): Float {
        if (audioManager == null) return 0.5f
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, max)
        return current.toFloat() / max.toFloat()
    }

    var fraction by remember { mutableFloatStateOf(readFraction()) }

    DisposableEffect(context, audioManager) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                fraction = readFraction()
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI,
            true,
            observer
        )
        onDispose {
            context.contentResolver.unregisterContentObserver(observer)
        }
    }

    return fraction
}

/**
 * Фоновый слой всего приложения:
 * - Плавно меняет оттенок фона от **обложки играющего трека** (`AUTO_COVER`)
 * - Или показывает выбранные пользователем обои с размытием и затемнением
 * - Поверх рисует **одну волну Halftone Dot Matrix справа снизу**, зависящую от громкости телефона
 */
@Composable
fun WallpaperBackdrop(
    settings: AppearanceSettings,
    isPlaying: Boolean,
    audioEnergy: Float,
    beatImpulse: Float,
    beatCount: Int,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LocalDotDeckColors.current
    val volumeFraction = rememberMediaVolumeFraction()
    val hasWallpaper = !settings.wallpaperUri.isNullOrBlank()
    val useCoverTint = settings.colorMode == AccentColorMode.AUTO_COVER

    val animatedBackdropTint by animateColorAsState(
        targetValue = colors.ambientBackdropTint,
        animationSpec = tween(durationMillis = 700),
        label = "ambient_backdrop_tint"
    )
    val animatedDotColor by animateColorAsState(
        targetValue = colors.dotColor,
        animationSpec = tween(durationMillis = 550),
        label = "ambient_dot_color"
    )

    val blurModifier = if (hasWallpaper && settings.wallpaperBlurDp > 0.5f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(settings.wallpaperBlurDp.dp)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        if (hasWallpaper && !useCoverTint) {
            val model: Any = if (settings.wallpaperUri == ThemeManager.SAMPLE_WALLPAPER_URI) {
                R.drawable.img_default_wallpaper_1798552559228
            } else {
                settings.wallpaperUri!!
            }
            val previewPainter = if (LocalInspectionMode.current) {
                painterResource(R.drawable.img_default_wallpaper_1798552559228)
            } else null

            AsyncImage(
                model = model,
                contentDescription = "Фоновые обои приложения",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(blurModifier)
            )

            val extraDim = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                (settings.wallpaperBlurDp / 30f) * 0.22f
            } else 0f

            val totalDim = (settings.wallpaperDim + extraDim).coerceIn(0f, 0.96f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF0A0A0A).copy(alpha = (totalDim * 0.85f).coerceIn(0f, 0.96f)),
                                Color(0xFF0A0A0A).copy(alpha = totalDim),
                                Color(0xFF0A0A0A).copy(alpha = (totalDim + 0.14f).coerceIn(0f, 0.98f))
                            )
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                animatedBackdropTint,
                                Color(0xFF0A0A0A).copy(alpha = if (useCoverTint) 0.92f else 1f),
                                Color(0xFF0A0A0A)
                            )
                        )
                    )
            )
            if (useCoverTint) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    animatedDotColor.copy(alpha = 0.20f),
                                    Color.Transparent
                                ),
                                radius = 950f
                            )
                        )
                )
            }
        }

        if (settings.dotMatrixEnabled) {
            AnimatedHalftoneDotMatrix(
                isPlaying = isPlaying,
                audioEnergy = if (settings.dotMatrixReactToMusic) audioEnergy else 0f,
                beatImpulse = if (settings.dotMatrixReactToMusic) beatImpulse else 0f,
                beatCount = if (settings.dotMatrixReactToMusic) beatCount else 0,
                volumeFraction = volumeFraction,
                density = settings.dotMatrixDensity,
                intensity = settings.dotMatrixIntensity,
                preset = settings.visualizerPreset,
                dotColor = animatedDotColor
            )
        }

        content()
    }
}
