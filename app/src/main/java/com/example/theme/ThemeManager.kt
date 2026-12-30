package com.example.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Центральный менеджер темизации DotDeck.
 * Поддерживает 3 режима:
 * - `AUTO_WALLPAPER` — извлекает цвета из обоев через **AndroidX Palette API**
 * - `AUTO_COVER`     — извлекает цвета и мягкий фон прямо из **обложки играющего трека**
 * - `MANUAL`         — ручной выбор цвета (пресет, слайдер или HEX)
 */
class ThemeManager(
    private val context: Context,
    private val preferences: ThemePreferences
) {
    companion object {
        const val SAMPLE_WALLPAPER_URI = "sample://default"
        private const val WALLPAPER_FILENAME = "custom_wallpaper.jpg"
        private const val DEFAULT_ACCENT = 0xFFFF3B30.toInt()
        private const val DEFAULT_DOMINANT = 0xFF1A1A1A.toInt()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _settings = MutableStateFlow(AppearanceSettings())
    val settings: StateFlow<AppearanceSettings> = _settings.asStateFlow()

    private val _colors = MutableStateFlow(
        buildColors(
            settings = AppearanceSettings(),
            dominant = DEFAULT_DOMINANT,
            vibrant = DEFAULT_ACCENT,
            muted = 0xFF8C8C8C.toInt(),
            fromCover = false
        )
    )
    val colors: StateFlow<DotDeckColors> = _colors.asStateFlow()

    // Палитра от обоев
    private var wallpaperDominant: Int = DEFAULT_DOMINANT
    private var wallpaperVibrant: Int = DEFAULT_ACCENT
    private var wallpaperMuted: Int = 0xFF8C8C8C.toInt()
    private var lastAnalyzedWallpaper: String? = null

    // Палитра от обложки текущего трека
    private var coverDominant: Int = DEFAULT_DOMINANT
    private var coverVibrant: Int = DEFAULT_ACCENT
    private var coverMuted: Int = 0xFF8C8C8C.toInt()
    private var lastAnalyzedCover: String? = null

    init {
        scope.launch {
            preferences.settingsFlow.collectLatest { loaded ->
                _settings.value = loaded
                if (loaded.wallpaperUri != lastAnalyzedWallpaper) {
                    lastAnalyzedWallpaper = loaded.wallpaperUri
                    val extracted = extractPaletteFromSource(loaded.wallpaperUri, isCover = false)
                    wallpaperDominant = extracted.dominant
                    wallpaperVibrant = extracted.vibrant
                    wallpaperMuted = extracted.muted
                }
                rebuildColors()
            }
        }
    }

    /**
     * Обновляет палитру для обложки текущего играющего трека.
     * Вызывается автоматически при смене трека или установке новой обложки.
     */
    fun onCurrentTrackArtworkChanged(artworkUri: Uri?) {
        val raw = artworkUri?.toString()
        if (raw == lastAnalyzedCover) return
        lastAnalyzedCover = raw

        scope.launch {
            val extracted = extractPaletteFromSource(raw, isCover = true)
            coverDominant = extracted.dominant
            coverVibrant = extracted.vibrant
            coverMuted = extracted.muted
            rebuildColors()
        }
    }

    suspend fun saveCustomWallpaperFromPicker(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val destFile = File(context.filesDir, WALLPAPER_FILENAME)
            context.contentResolver.openInputStream(uri)?.use { input ->
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                val bytes = input.readBytes()
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
                val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, 1440, 2560)
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                    ?: error("Не удалось декодировать изображение")

                FileOutputStream(destFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                }
                bitmap.recycle()
            } ?: error("Не удалось открыть файл")

            val storedUri = Uri.fromFile(destFile).toString() + "?t=${System.currentTimeMillis()}"
            preferences.setWallpaperUri(storedUri)
            preferences.setColorMode(AccentColorMode.AUTO_WALLPAPER)
            true
        }.getOrDefault(false)
    }

    fun applySampleWallpaper() {
        scope.launch {
            preferences.setWallpaperUri(SAMPLE_WALLPAPER_URI)
            preferences.setColorMode(AccentColorMode.AUTO_WALLPAPER)
        }
    }

    fun resetToPureBlack() {
        scope.launch {
            preferences.setWallpaperUri(null)
            wallpaperDominant = DEFAULT_DOMINANT
            wallpaperVibrant = DEFAULT_ACCENT
            wallpaperMuted = 0xFF8C8C8C.toInt()
            rebuildColors()
        }
    }

    fun updateDim(value: Float) {
        _settings.update { it.copy(wallpaperDim = value.coerceIn(0f, 0.95f)) }
        scope.launch { preferences.setWallpaperDim(value) }
    }

    fun updateBlur(value: Float) {
        _settings.update { it.copy(wallpaperBlurDp = value.coerceIn(0f, 30f)) }
        scope.launch { preferences.setWallpaperBlur(value) }
    }

    fun setColorMode(mode: AccentColorMode) {
        _settings.update { it.copy(colorMode = mode) }
        rebuildColors()
        scope.launch { preferences.setColorMode(mode) }
    }

    fun toggleCoverDynamicColor() {
        val next = if (_settings.value.colorMode == AccentColorMode.AUTO_COVER) {
            AccentColorMode.AUTO_WALLPAPER
        } else {
            AccentColorMode.AUTO_COVER
        }
        setColorMode(next)
    }

    fun setManualAccent(color: Color) {
        val argb = colorToArgb(color)
        _settings.update {
            it.copy(manualAccentArgb = argb, colorMode = AccentColorMode.MANUAL)
        }
        rebuildColors()
        scope.launch { preferences.setManualAccentArgb(argb) }
    }

    fun setManualAccentHex(hexInput: String): Boolean {
        val cleaned = hexInput.trim().removePrefix("#").uppercase()
        if (cleaned.length != 6 && cleaned.length != 8) return false
        val argb = runCatching {
            val fullHex = if (cleaned.length == 6) "FF$cleaned" else cleaned
            fullHex.toLong(16).toInt()
        }.getOrNull() ?: return false
        setManualAccent(Color(argb))
        return true
    }

    fun setDotMatrixEnabled(enabled: Boolean) {
        _settings.update { it.copy(dotMatrixEnabled = enabled) }
        scope.launch { preferences.setDotMatrixEnabled(enabled) }
    }

    fun updateDotMatrixDensity(density: Float) {
        _settings.update { it.copy(dotMatrixDensity = density.coerceIn(0.2f, 1f)) }
        scope.launch { preferences.setDotMatrixDensity(density) }
    }

    fun updateDotMatrixIntensity(intensity: Float) {
        _settings.update { it.copy(dotMatrixIntensity = intensity.coerceIn(0.1f, 1f)) }
        scope.launch { preferences.setDotMatrixIntensity(intensity) }
    }

    fun setDotMatrixReactToMusic(react: Boolean) {
        _settings.update { it.copy(dotMatrixReactToMusic = react) }
        scope.launch { preferences.setDotMatrixReactToMusic(react) }
    }

    fun setVisualizerPreset(preset: VisualizerPreset) {
        _settings.update { it.copy(visualizerPreset = preset) }
        scope.launch { preferences.setVisualizerPreset(preset) }
        runCatching {
            com.example.widget.WidgetUpdater.saveAndRefresh(
                context = context,
                visualizerPreset = preset
            )
        }
    }

    fun cycleVisualizerPreset() {
        val values = VisualizerPreset.entries
        val currentIdx = values.indexOf(_settings.value.visualizerPreset).coerceAtLeast(0)
        val next = values[(currentIdx + 1) % values.size]
        setVisualizerPreset(next)
    }

    fun setFadeDurationSec(seconds: Float) {
        _settings.update { it.copy(fadeDurationSec = seconds.coerceIn(0f, 5f)) }
        scope.launch { preferences.setFadeDurationSec(seconds) }
    }

    private data class ExtractedPalette(val dominant: Int, val vibrant: Int, val muted: Int)

    private suspend fun extractPaletteFromSource(rawUri: String?, isCover: Boolean): ExtractedPalette =
        withContext(Dispatchers.Default) {
            if (rawUri.isNullOrBlank()) {
                return@withContext ExtractedPalette(DEFAULT_DOMINANT, DEFAULT_ACCENT, 0xFF8C8C8C.toInt())
            }

            val bitmap: Bitmap? = runCatching {
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = if (isCover) 2 else 4 }
                when {
                    rawUri == SAMPLE_WALLPAPER_URI ->
                        BitmapFactory.decodeResource(
                            context.resources,
                            R.drawable.img_default_wallpaper_1798552559228,
                            decodeOpts
                        )
                    rawUri.startsWith("file://") -> {
                        val cleanPath = Uri.parse(rawUri).path ?: return@runCatching null
                        BitmapFactory.decodeFile(cleanPath, decodeOpts)
                    }
                    rawUri.startsWith("content://") -> {
                        context.contentResolver.openInputStream(Uri.parse(rawUri))?.use { stream ->
                            BitmapFactory.decodeStream(stream, null, decodeOpts)
                        }
                    }
                    else -> null
                }
            }.getOrNull()

            if (bitmap == null) {
                return@withContext ExtractedPalette(DEFAULT_DOMINANT, DEFAULT_ACCENT, 0xFF8C8C8C.toInt())
            }

            val palette = Palette.from(bitmap)
                .maximumColorCount(16)
                .clearFilters()
                .generate()

            val rawDominant = palette.getDarkVibrantColor(
                palette.getDominantColor(DEFAULT_DOMINANT)
            )
            val rawVibrant = palette.getVibrantColor(
                palette.getLightVibrantColor(
                    palette.getLightMutedColor(
                        palette.getMutedColor(DEFAULT_ACCENT)
                    )
                )
            )
            val rawMuted = palette.getMutedColor(0xFF9C9CA3.toInt())
            bitmap.recycle()

            ExtractedPalette(
                dominant = rawDominant,
                vibrant = boostReadabilityOnDark(rawVibrant),
                muted = rawMuted
            )
        }

    private fun boostReadabilityOnDark(argb: Int): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(argb, hsl)
        if (hsl[2] < 0.56f) hsl[2] = 0.62f
        if (hsl[1] in 0.08f..0.45f) hsl[1] = 0.65f
        return ColorUtils.HSLToColor(hsl)
    }

    private fun rebuildColors() {
        val s = _settings.value
        val useCover = s.colorMode == AccentColorMode.AUTO_COVER
        _colors.value = buildColors(
            settings = s,
            dominant = if (useCover) coverDominant else wallpaperDominant,
            vibrant = if (useCover) coverVibrant else wallpaperVibrant,
            muted = if (useCover) coverMuted else wallpaperMuted,
            fromCover = useCover
        )
        runCatching {
            com.example.widget.WidgetUpdater.saveAndRefresh(
                context = context,
                accentArgb = colorToArgb(_colors.value.accent),
                visualizerPreset = s.visualizerPreset
            )
        }
    }

    private fun buildColors(
        settings: AppearanceSettings,
        dominant: Int,
        vibrant: Int,
        muted: Int,
        fromCover: Boolean
    ): DotDeckColors {
        val hasWallpaper = !settings.wallpaperUri.isNullOrBlank()
        val chosenAccentInt = when (settings.colorMode) {
            AccentColorMode.AUTO_COVER -> vibrant
            AccentColorMode.AUTO_WALLPAPER -> if (hasWallpaper) vibrant else DEFAULT_ACCENT
            AccentColorMode.MANUAL -> settings.manualAccentArgb
        }
        val accent = Color(chosenAccentInt)
        val onAccent = if (accent.luminance() > 0.52f) Color(0xFF0A0A0A) else Color(0xFFFFFFFF)

        // Глубокий оттенок фона, смешанный с цветом обложки или акцента
        val tintSource = if (fromCover) Color(dominant) else accent
        val ambientTint = Color(
            ColorUtils.blendARGB(
                0xFF0A0A0A.toInt(),
                colorToArgb(tintSource),
                if (fromCover) 0.42f else 0.14f
            )
        )

        val surface = if (hasWallpaper || fromCover) Color(0xB8111111) else Color(0xFF131313)
        val surfaceElevated = if (hasWallpaper || fromCover) Color(0xDC191919) else Color(0xFF1B1B1B)
        val surfaceGlass = if (hasWallpaper || fromCover) Color(0x9A101010) else Color(0xE8121212)

        return DotDeckColors(
            background = Color(0xFF0A0A0A),
            ambientBackdropTint = ambientTint,
            surface = surface,
            surfaceElevated = surfaceElevated,
            surfaceGlass = surfaceGlass,
            accent = accent,
            accentMuted = accent.copy(alpha = 0.22f),
            onAccent = onAccent,
            iconPrimary = accent,
            iconInactive = Color(0xB8E6E6E2),
            textPrimary = Color(0xFFF5F5F2),
            textSecondary = Color(0xFFA6A6A0),
            borderSubtle = if (fromCover || hasWallpaper) accent.copy(alpha = 0.20f) else Color(0x22FFFFFF),
            dotColor = accent,
            dominantExtracted = Color(dominant),
            vibrantExtracted = Color(vibrant),
            mutedExtracted = Color(muted)
        )
    }

    private fun colorToArgb(color: Color): Int {
        val a = (color.alpha * 255f).toInt().coerceIn(0, 255)
        val r = (color.red * 255f).toInt().coerceIn(0, 255)
        val g = (color.green * 255f).toInt().coerceIn(0, 255)
        val b = (color.blue * 255f).toInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (height > reqH || width > reqW) {
            val halfH = height / 2
            val halfW = width / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }
}

fun Int.toHexRgb(): String = String.format("#%06X", 0xFFFFFF and this)
