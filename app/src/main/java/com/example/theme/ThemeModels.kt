package com.example.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Режим выбора акцентного цвета и атмосферы фона.
 */
enum class AccentColorMode {
    AUTO_WALLPAPER, // Извлекается из выбранных обоев (AndroidX Palette API)
    AUTO_COVER,     // Динамический цвет фона и акцентов от обложки играющего трека
    MANUAL          // Задается пользователем вручную (пресет, слайдер или HEX)
}

/**
 * Пресеты фоновой анимации Animated Halftone Dot Matrix.
 */
enum class VisualizerPreset(val label: String, val shortLabel: String) {
    CORNER_WAVE("Волна из угла", "Волна"),
    SPECTRUM_BARS("Спектр-эквалайзер", "Спектр"),
    MATRIX_RADAR("Радар / Кольцо", "Кольцо"),
    HALFTONE_FIELD("Поле точек", "Поле")
}

@Immutable
data class AccentPreset(
    val name: String,
    val hex: String,
    val color: Color
)

@Immutable
data class AppearanceSettings(
    val wallpaperUri: String? = null,
    val wallpaperDim: Float = 0.55f,
    val wallpaperBlurDp: Float = 12f,
    val colorMode: AccentColorMode = AccentColorMode.AUTO_WALLPAPER,
    val manualAccentArgb: Int = 0xFFFF3B30.toInt(),
    val dotMatrixEnabled: Boolean = true,
    val dotMatrixDensity: Float = 0.75f,
    val dotMatrixIntensity: Float = 0.75f,
    val dotMatrixReactToMusic: Boolean = true,
    val visualizerPreset: VisualizerPreset = VisualizerPreset.CORNER_WAVE,
    val fadeDurationSec: Float = 1.5f
)

@Immutable
data class DotDeckColors(
    val background: Color = Color(0xFF0A0A0A),
    val ambientBackdropTint: Color = Color(0xFF1A0A0A), // Мягкий фон от обоев или обложки трека
    val surface: Color = Color(0xCC141414),
    val surfaceElevated: Color = Color(0xE61D1D1D),
    val surfaceGlass: Color = Color(0x99121212),
    val accent: Color = Color(0xFFFF3B30),
    val accentMuted: Color = Color(0x33FF3B30),
    val onAccent: Color = Color(0xFFFFFFFF),
    val iconPrimary: Color = Color(0xFFFF3B30),
    val iconInactive: Color = Color(0xB3EAEAEA),
    val textPrimary: Color = Color(0xFFF4F4F2),
    val textSecondary: Color = Color(0xFFA0A09C),
    val borderSubtle: Color = Color(0x28FFFFFF),
    val dotColor: Color = Color(0xFFFF3B30),
    val dominantExtracted: Color = Color(0xFF1A1A1A),
    val vibrantExtracted: Color = Color(0xFFFF3B30),
    val mutedExtracted: Color = Color(0xFF8C8C8C)
)

val LocalDotDeckColors = staticCompositionLocalOf { DotDeckColors() }
