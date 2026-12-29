package com.example.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Пресеты эквалайзера в стиле Nothing OS / Teenage Engineering.
 * Значения полос нормализованы в диапазоне -1f..1f (где 0f = 0 dB).
 */
enum class EqPreset(val label: String, val normalizedBands: List<Float>, val bassStrength: Float) {
    FLAT("FLAT", listOf(0f, 0f, 0f, 0f, 0f), 0f),
    BASS("BASS+", listOf(0.72f, 0.45f, 0.05f, 0.12f, 0.25f), 0.72f),
    VOCAL("VOCAL", listOf(-0.20f, 0.15f, 0.65f, 0.45f, 0.05f), 0.10f),
    ELECTRO("ELECTRO", listOf(0.60f, 0.25f, -0.15f, 0.35f, 0.62f), 0.52f),
    NIGHT("NIGHT", listOf(0.32f, 0.12f, -0.25f, 0.05f, -0.18f), 0.38f),
    CUSTOM("CUSTOM", listOf(0f, 0f, 0f, 0f, 0f), 0f)
}

data class EqBandInfo(
    val index: Int,
    val label: String,       // Например: "60", "230", "910", "3.6k", "14k"
    val levelNormalized: Float // -1f..1f
)

data class EqualizerState(
    val enabled: Boolean = false,
    val activePreset: EqPreset = EqPreset.FLAT,
    val bands: List<EqBandInfo> = defaultBands(),
    val bassBoost: Float = 0f,    // 0f..1f
    val minDbLabel: String = "-15 dB",
    val maxDbLabel: String = "+15 dB",
    val isHardwareAttached: Boolean = false
)

private fun defaultBands(): List<EqBandInfo> = listOf(
    EqBandInfo(0, "60", 0f),
    EqBandInfo(1, "230", 0f),
    EqBandInfo(2, "910", 0f),
    EqBandInfo(3, "3.6k", 0f),
    EqBandInfo(4, "14k", 0f)
)

/**
 * Общая шина управления встроенным в Android **Equalizer** и **BassBoost**.
 * Подключается напрямую к `audioSessionId` плеера ExoPlayer (внутри `PlaybackService`),
 * поэтому НЕ требует разрешения RECORD_AUDIO или MODIFY_AUDIO_SETTINGS.
 */
object AudioEffectsBus {
    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var minLevelMb: Short = -1500
    private var maxLevelMb: Short = 1500

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        release()

        runCatching {
            val eq = Equalizer(0, audioSessionId)
            val range = eq.bandLevelRange
            minLevelMb = range[0]
            maxLevelMb = range[1]
            val bandCount = eq.numberOfBands.toInt().coerceIn(1, 10)
            val currentState = _state.value

            val bandInfos = (0 until bandCount).map { idx ->
                val hz = eq.getCenterFreq(idx.toShort()) / 1000
                val label = if (hz >= 1000) {
                    String.format("%.1fk", hz / 1000f).replace(".0k", "k")
                } else {
                    hz.toString()
                }
                val savedLevel = currentState.bands.getOrNull(idx)?.levelNormalized ?: 0f
                EqBandInfo(index = idx, label = label, levelNormalized = savedLevel.coerceIn(-1f, 1f))
            }

            eq.enabled = currentState.enabled
            bandInfos.forEach { b ->
                eq.setBandLevel(b.index.toShort(), normalizedToMillibels(b.levelNormalized))
            }
            equalizer = eq

            val boost = runCatching {
                BassBoost(0, audioSessionId).also { bb ->
                    bb.enabled = currentState.enabled && currentState.bassBoost > 0.01f
                    bb.setStrength((currentState.bassBoost * 1000f).toInt().coerceIn(0, 1000).toShort())
                }
            }.getOrNull()
            bassBoost = boost

            _state.update {
                it.copy(
                    bands = bandInfos,
                    minDbLabel = "${minLevelMb / 100} dB",
                    maxDbLabel = "+${maxLevelMb / 100} dB",
                    isHardwareAttached = true
                )
            }
        }.onFailure {
            _state.update { it.copy(isHardwareAttached = false) }
        }
    }

    fun setEnabled(enabled: Boolean) {
        _state.update { it.copy(enabled = enabled) }
        runCatching {
            equalizer?.enabled = enabled
            bassBoost?.enabled = enabled && _state.value.bassBoost > 0.01f
        }
    }

    fun setBandLevel(index: Int, normalized: Float) {
        val clamped = normalized.coerceIn(-1f, 1f)
        _state.update { current ->
            val updated = current.bands.map { b ->
                if (b.index == index) b.copy(levelNormalized = clamped) else b
            }
            current.copy(bands = updated, activePreset = EqPreset.CUSTOM)
        }
        runCatching {
            equalizer?.setBandLevel(index.toShort(), normalizedToMillibels(clamped))
        }
    }

    fun applyPreset(preset: EqPreset) {
        _state.update { current ->
            val updatedBands = current.bands.mapIndexed { idx, band ->
                val target = resamplePresetValue(preset.normalizedBands, idx, current.bands.size)
                band.copy(levelNormalized = target)
            }
            current.copy(
                activePreset = preset,
                bands = updatedBands,
                bassBoost = preset.bassStrength,
                enabled = true
            )
        }
        val state = _state.value
        runCatching {
            equalizer?.let { eq ->
                eq.enabled = true
                state.bands.forEach { b ->
                    eq.setBandLevel(b.index.toShort(), normalizedToMillibels(b.levelNormalized))
                }
            }
            bassBoost?.let { bb ->
                bb.enabled = state.bassBoost > 0.01f
                bb.setStrength((state.bassBoost * 1000f).toInt().coerceIn(0, 1000).toShort())
            }
        }
    }

    fun setBassBoost(strength: Float) {
        val clamped = strength.coerceIn(0f, 1f)
        _state.update { it.copy(bassBoost = clamped, activePreset = EqPreset.CUSTOM) }
        runCatching {
            bassBoost?.let { bb ->
                bb.enabled = _state.value.enabled && clamped > 0.01f
                bb.setStrength((clamped * 1000f).toInt().coerceIn(0, 1000).toShort())
            }
        }
    }

    fun restoreFromPreferences(enabled: Boolean, presetName: String, bandsCsv: String, bass: Float) {
        val preset = runCatching { EqPreset.valueOf(presetName) }.getOrDefault(EqPreset.FLAT)
        val parsedBands = bandsCsv.split(",").mapNotNull { it.trim().toFloatOrNull() }
        _state.update { current ->
            val updated = current.bands.mapIndexed { idx, band ->
                val value = parsedBands.getOrNull(idx) ?: band.levelNormalized
                band.copy(levelNormalized = value.coerceIn(-1f, 1f))
            }
            current.copy(
                enabled = enabled,
                activePreset = preset,
                bands = updated,
                bassBoost = bass.coerceIn(0f, 1f)
            )
        }
        runCatching {
            equalizer?.let { eq ->
                eq.enabled = enabled
                _state.value.bands.forEach { b ->
                    eq.setBandLevel(b.index.toShort(), normalizedToMillibels(b.levelNormalized))
                }
            }
            bassBoost?.let { bb ->
                bb.enabled = enabled && bass > 0.01f
                bb.setStrength((bass * 1000f).toInt().coerceIn(0, 1000).toShort())
            }
        }
    }

    fun exportBandsCsv(): String = _state.value.bands.joinToString(",") {
        String.format(java.util.Locale.US, "%.2f", it.levelNormalized)
    }

    private fun normalizedToMillibels(normalized: Float): Short {
        val range = (maxLevelMb - minLevelMb) / 2f
        val center = (maxLevelMb + minLevelMb) / 2f
        return (center + normalized.coerceIn(-1f, 1f) * range).toInt()
            .coerceIn(minLevelMb.toInt(), maxLevelMb.toInt())
            .toShort()
    }

    private fun resamplePresetValue(source: List<Float>, index: Int, total: Int): Float {
        if (source.isEmpty()) return 0f
        if (total <= 1) return source.first()
        val mapped = (index.toFloat() / (total - 1).toFloat()) * (source.lastIndex.toFloat())
        return source[mapped.toInt().coerceIn(0, source.lastIndex)]
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        _state.update { it.copy(isHardwareAttached = false) }
    }
}
