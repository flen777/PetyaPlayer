package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.theme.AccentPreset

val ObsidianBlack = Color(0xFF0A0A0A)
val GraphiteSurface = Color(0xFF141414)
val CarbonElevated = Color(0xFF1E1E1E)
val SignalRed = Color(0xFFFF3B30)
val OffWhite = Color(0xFFF5F5F2)
val AshGray = Color(0xFFA6A6A0)

/**
 * Готовые индустриальные пресеты цветов для ручного режима (Nothing OS / Teenage Engineering).
 */
val DotDeckPresets = listOf(
    AccentPreset("SIGNAL RED", "#FF3B30", Color(0xFFFF3B30)),
    AccentPreset("TE ORANGE", "#FF6B00", Color(0xFFFF6B00)),
    AccentPreset("ACID LIME", "#C8FF00", Color(0xFFC8FF00)),
    AccentPreset("PHOSPHOR", "#00E676", Color(0xFF00E676)),
    AccentPreset("ICE CYAN", "#00E5FF", Color(0xFF00E5FF)),
    AccentPreset("AMBER CRT", "#FFB300", Color(0xFFFFB300)),
    AccentPreset("ULTRA WHITE", "#F5F5F2", Color(0xFFF5F5F2)),
    AccentPreset("COBALT", "#4F7CFF", Color(0xFF4F7CFF))
)
