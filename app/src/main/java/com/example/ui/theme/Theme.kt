package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import com.example.theme.DotDeckColors
import com.example.theme.LocalDotDeckColors

private val DotDeckShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/**
 * Основная Compose-тема приложения DotDeck.
 * Оборачивает `MaterialTheme` и пробрасывает `LocalDotDeckColors` через `CompositionLocalProvider`,
 * благодаря чему переключение цвета иконок и матрицы происходит мгновенно во всем приложении.
 */
@Composable
fun MyApplicationTheme(
    dotDeckColors: DotDeckColors = DotDeckColors(),
    content: @Composable () -> Unit
) {
    val colorScheme = darkColorScheme(
        primary = dotDeckColors.accent,
        onPrimary = dotDeckColors.onAccent,
        primaryContainer = dotDeckColors.accentMuted,
        onPrimaryContainer = dotDeckColors.textPrimary,
        secondary = dotDeckColors.accent,
        onSecondary = dotDeckColors.onAccent,
        secondaryContainer = dotDeckColors.surfaceElevated,
        onSecondaryContainer = dotDeckColors.textPrimary,
        background = dotDeckColors.background,
        onBackground = dotDeckColors.textPrimary,
        surface = dotDeckColors.surface,
        onSurface = dotDeckColors.textPrimary,
        surfaceVariant = dotDeckColors.surfaceElevated,
        onSurfaceVariant = dotDeckColors.textSecondary,
        outline = dotDeckColors.borderSubtle,
        outlineVariant = dotDeckColors.borderSubtle
    )

    CompositionLocalProvider(LocalDotDeckColors provides dotDeckColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = DotDeckShapes,
            content = content
        )
    }
}
