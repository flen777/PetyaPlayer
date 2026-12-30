package com.example.theme

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dotDeckDataStore: DataStore<Preferences> by preferencesDataStore(name = "dotdeck_settings")

data class EqSavedPreferences(
    val enabled: Boolean = false,
    val presetName: String = "FLAT",
    val bandsCsv: String = "0,0,0,0,0",
    val bassBoost: Float = 0f
)

class ThemePreferences(private val context: Context) {

    private object Keys {
        val WALLPAPER_URI = stringPreferencesKey("wallpaper_uri")
        val WALLPAPER_DIM = floatPreferencesKey("wallpaper_dim")
        val WALLPAPER_BLUR = floatPreferencesKey("wallpaper_blur_dp")
        val COLOR_MODE = stringPreferencesKey("color_mode")
        val MANUAL_ACCENT_ARGB = intPreferencesKey("manual_accent_argb")
        val DOT_ENABLED = booleanPreferencesKey("dot_matrix_enabled")
        val DOT_DENSITY = floatPreferencesKey("dot_matrix_density")
        val DOT_INTENSITY = floatPreferencesKey("dot_matrix_intensity")
        val DOT_REACT_TO_MUSIC = booleanPreferencesKey("dot_matrix_react_to_music")
        val VISUALIZER_PRESET = stringPreferencesKey("visualizer_preset")
        val FADE_DURATION_SEC = floatPreferencesKey("fade_duration_sec")
        val DONOR_SITE_URL = stringPreferencesKey("donor_site_url")

        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands_csv")
        val EQ_BASS = floatPreferencesKey("eq_bass_boost")

        val TRACK_SORT_MODE = stringPreferencesKey("track_sort_mode")
        val GROUP_BY_LETTER = booleanPreferencesKey("group_by_letter")
    }

    val settingsFlow: Flow<AppearanceSettings> = context.dotDeckDataStore.data
        .catch { e ->
            if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw e
        }
        .map { prefs ->
            val modeStr = prefs[Keys.COLOR_MODE] ?: AccentColorMode.AUTO_WALLPAPER.name
            val mode = runCatching { AccentColorMode.valueOf(modeStr) }
                .getOrDefault(AccentColorMode.AUTO_WALLPAPER)

            val presetStr = prefs[Keys.VISUALIZER_PRESET] ?: VisualizerPreset.CORNER_WAVE.name
            val preset = runCatching { VisualizerPreset.valueOf(presetStr) }
                .getOrDefault(VisualizerPreset.CORNER_WAVE)

            AppearanceSettings(
                wallpaperUri = prefs[Keys.WALLPAPER_URI]?.takeIf { it.isNotBlank() },
                wallpaperDim = (prefs[Keys.WALLPAPER_DIM] ?: 0.55f).coerceIn(0f, 0.95f),
                wallpaperBlurDp = (prefs[Keys.WALLPAPER_BLUR] ?: 12f).coerceIn(0f, 30f),
                colorMode = mode,
                manualAccentArgb = prefs[Keys.MANUAL_ACCENT_ARGB] ?: 0xFFFF3B30.toInt(),
                dotMatrixEnabled = prefs[Keys.DOT_ENABLED] ?: true,
                dotMatrixDensity = (prefs[Keys.DOT_DENSITY] ?: 0.75f).coerceIn(0.2f, 1f),
                dotMatrixIntensity = (prefs[Keys.DOT_INTENSITY] ?: 0.75f).coerceIn(0.1f, 1f),
                dotMatrixReactToMusic = prefs[Keys.DOT_REACT_TO_MUSIC] ?: true,
                visualizerPreset = preset,
                fadeDurationSec = (prefs[Keys.FADE_DURATION_SEC] ?: 1.5f).coerceIn(0f, 5f)
            )
        }

    val eqPreferencesFlow: Flow<EqSavedPreferences> = context.dotDeckDataStore.data
        .catch { e ->
            if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw e
        }
        .map { prefs ->
            EqSavedPreferences(
                enabled = prefs[Keys.EQ_ENABLED] ?: false,
                presetName = prefs[Keys.EQ_PRESET] ?: "FLAT",
                bandsCsv = prefs[Keys.EQ_BANDS] ?: "0,0,0,0,0",
                bassBoost = (prefs[Keys.EQ_BASS] ?: 0f).coerceIn(0f, 1f)
            )
        }

    val donorSiteUrlFlow: Flow<String> = context.dotDeckDataStore.data
        .map { it[Keys.DONOR_SITE_URL].orEmpty() }

    val trackSortModeFlow: Flow<com.example.model.TrackSortMode> = context.dotDeckDataStore.data
        .catch { e ->
            if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw e
        }
        .map { prefs ->
            val raw = prefs[Keys.TRACK_SORT_MODE] ?: com.example.model.TrackSortMode.DATE_ADDED.name
            runCatching { com.example.model.TrackSortMode.valueOf(raw) }
                .getOrDefault(com.example.model.TrackSortMode.DATE_ADDED)
        }

    val groupByLetterFlow: Flow<Boolean> = context.dotDeckDataStore.data
        .catch { e ->
            if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw e
        }
        .map { it[Keys.GROUP_BY_LETTER] ?: true }

    suspend fun setWallpaperUri(uri: String?) {
        context.dotDeckDataStore.edit { prefs ->
            if (uri.isNullOrBlank()) prefs.remove(Keys.WALLPAPER_URI)
            else prefs[Keys.WALLPAPER_URI] = uri
        }
    }

    suspend fun setWallpaperDim(dim: Float) {
        context.dotDeckDataStore.edit { it[Keys.WALLPAPER_DIM] = dim.coerceIn(0f, 0.95f) }
    }

    suspend fun setWallpaperBlur(blurDp: Float) {
        context.dotDeckDataStore.edit { it[Keys.WALLPAPER_BLUR] = blurDp.coerceIn(0f, 30f) }
    }

    suspend fun setColorMode(mode: AccentColorMode) {
        context.dotDeckDataStore.edit { it[Keys.COLOR_MODE] = mode.name }
    }

    suspend fun setManualAccentArgb(argb: Int) {
        context.dotDeckDataStore.edit {
            it[Keys.MANUAL_ACCENT_ARGB] = argb
            it[Keys.COLOR_MODE] = AccentColorMode.MANUAL.name
        }
    }

    suspend fun setDotMatrixEnabled(enabled: Boolean) {
        context.dotDeckDataStore.edit { it[Keys.DOT_ENABLED] = enabled }
    }

    suspend fun setDotMatrixDensity(density: Float) {
        context.dotDeckDataStore.edit { it[Keys.DOT_DENSITY] = density.coerceIn(0.2f, 1f) }
    }

    suspend fun setDotMatrixIntensity(intensity: Float) {
        context.dotDeckDataStore.edit { it[Keys.DOT_INTENSITY] = intensity.coerceIn(0.1f, 1f) }
    }

    suspend fun setDotMatrixReactToMusic(react: Boolean) {
        context.dotDeckDataStore.edit { it[Keys.DOT_REACT_TO_MUSIC] = react }
    }

    suspend fun setVisualizerPreset(preset: VisualizerPreset) {
        context.dotDeckDataStore.edit { it[Keys.VISUALIZER_PRESET] = preset.name }
    }

    suspend fun setFadeDurationSec(seconds: Float) {
        context.dotDeckDataStore.edit { it[Keys.FADE_DURATION_SEC] = seconds.coerceIn(0f, 5f) }
    }

    suspend fun saveEqState(enabled: Boolean, presetName: String, bandsCsv: String, bassBoost: Float) {
        context.dotDeckDataStore.edit {
            it[Keys.EQ_ENABLED] = enabled
            it[Keys.EQ_PRESET] = presetName
            it[Keys.EQ_BANDS] = bandsCsv
            it[Keys.EQ_BASS] = bassBoost.coerceIn(0f, 1f)
        }
    }

    suspend fun setDonorSiteUrl(url: String) {
        context.dotDeckDataStore.edit { it[Keys.DONOR_SITE_URL] = url.trim() }
    }

    suspend fun setTrackSortMode(mode: com.example.model.TrackSortMode) {
        context.dotDeckDataStore.edit { it[Keys.TRACK_SORT_MODE] = mode.name }
    }

    suspend fun setGroupByLetter(enabled: Boolean) {
        context.dotDeckDataStore.edit { it[Keys.GROUP_BY_LETTER] = enabled }
    }
}
