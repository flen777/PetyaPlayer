package com.example.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Снимок энергии и ритма (бита) текущего аудиотрека.
 *
 * @property rms         Сглаженная общая громкость сигнала (0f..1f).
 * @property beatImpulse Резкий импульс на ударных/басе (0f..1f), спадает плавно
 *                       для запуска концентрических волн в AnimatedHalftoneDotMatrix.
 * @property beatCount   Счётчик обнаруженных битов (каждый рост запускает новую волну).
 */
data class AudioPulse(
    val rms: Float = 0f,
    val beatImpulse: Float = 0f,
    val beatCount: Int = 0
)

/**
 * Безразрешительный анализатор энергии и детектор бита прямо внутри конвейера ExoPlayer.
 * Не требует RECORD_AUDIO — анализирует PCM-сэмплы перед выводом на динамик.
 */
@OptIn(UnstableApi::class)
object AudioEnergyBus {
    private val _energy = MutableStateFlow(0f)
    val energy: StateFlow<Float> = _energy.asStateFlow()

    private val _pulse = MutableStateFlow(AudioPulse())
    val pulse: StateFlow<AudioPulse> = _pulse.asStateFlow()

    private var avgEnergy = 0.08f
    private var lastBeatTimeMs = 0L
    private var beatCounter = 0

    fun publish(rawRms: Float) {
        val current = _energy.value
        val smoothed = if (rawRms > current) {
            current * 0.28f + rawRms * 0.72f
        } else {
            current * 0.80f + rawRms * 0.20f
        }.coerceIn(0f, 1f)
        _energy.value = smoothed

        // Скользящее среднее для адаптивного порога бита (работает и для тихих, и для громких треков)
        avgEnergy = avgEnergy * 0.92f + smoothed * 0.08f
        val now = System.currentTimeMillis()
        val prevImpulse = _pulse.value.beatImpulse
        val isBeat = smoothed > (avgEnergy * 1.28f).coerceAtLeast(0.18f) &&
            (now - lastBeatTimeMs) > 210L

        val newImpulse = if (isBeat) {
            lastBeatTimeMs = now
            beatCounter++
            (smoothed * 1.25f).coerceIn(0.45f, 1f)
        } else {
            (prevImpulse * 0.86f).coerceIn(0f, 1f)
        }

        _pulse.value = AudioPulse(
            rms = smoothed,
            beatImpulse = newImpulse,
            beatCount = beatCounter
        )
    }

    fun reset() {
        _energy.value = 0f
        avgEnergy = 0.08f
        _pulse.value = AudioPulse(rms = 0f, beatImpulse = 0f, beatCount = beatCounter)
    }
}

@OptIn(UnstableApi::class)
class EnergyAudioProcessor : BaseAudioProcessor() {

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat
    ): AudioProcessor.AudioFormat {
        return if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        // Вычисляем RMS для текущего чанка без изменения звука
        val duplicate = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        var sumSq = 0.0
        var samples = 0
        val stepBytes = 12
        var pos = duplicate.position()
        val limit = duplicate.limit()
        while (pos + 1 < limit) {
            val sample = duplicate.getShort(pos).toDouble() / 32768.0
            sumSq += sample * sample
            samples++
            pos += stepBytes
        }
        if (samples > 0) {
            val rms = sqrt(sumSq / samples).toFloat()
            val boosted = (rms * 3.4f).coerceIn(0f, 1f)
            AudioEnergyBus.publish(boosted)
        }

        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
    }

    override fun onReset() {
        AudioEnergyBus.reset()
    }
}
