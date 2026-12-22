package com.auramusic.player.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Smooth ReplayGain-style real-time loudness normalizer for PCM 16-bit audio.
 * Levels quiet and loud tracks toward a balanced target RMS without clipping.
 * Acts as a bit-perfect pass-through when [enabled] is false.
 */
@UnstableApi
class VolumeNormalizerAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var enabled: Boolean = false

    private var smoothedGain: Float = 1.0f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount < 1) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        smoothedGain = 1.0f
    }

    override fun onReset() {
        smoothedGain = 1.0f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)

        if (!enabled) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val startPos = inputBuffer.position()
        val sampleCount = remaining / 2
        if (sampleCount <= 0) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        // 1) Measure block RMS & peak
        var sumSquares = 0.0
        var blockPeak = 0f
        var idx = startPos
        val limit = inputBuffer.limit()
        while (idx + 1 < limit) {
            val sample = inputBuffer.getShort(idx) / 32768f
            val absVal = abs(sample)
            if (absVal > blockPeak) blockPeak = absVal
            sumSquares += (sample * sample).toDouble()
            idx += 2
        }

        val rms = sqrt(sumSquares / sampleCount.toDouble()).toFloat()

        // 2) Update smoothed gain only on audible content (avoid boosting silence/noise floor)
        val targetGain = if (rms > SILENCE_RMS_THRESHOLD) {
            val rawTarget = (TARGET_RMS / rms).coerceIn(MIN_GAIN, MAX_GAIN)
            if (blockPeak * rawTarget > PEAK_CEILING) {
                (PEAK_CEILING / blockPeak).coerceIn(MIN_GAIN, MAX_GAIN)
            } else {
                rawTarget
            }
        } else {
            smoothedGain
        }

        val coeff = if (targetGain < smoothedGain) ATTACK_COEFF else RELEASE_COEFF
        smoothedGain += (targetGain - smoothedGain) * coeff
        val gain = smoothedGain

        // 3) Apply gain with soft peak protection
        while (inputBuffer.remaining() >= 2) {
            val sample = inputBuffer.short / 32768f
            val scaled = softLimit(sample * gain)
            val pcm = (scaled * 32767f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            outputBuffer.putShort(pcm)
        }
        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }

        outputBuffer.flip()
    }

    private fun softLimit(x: Float): Float {
        val ax = abs(x)
        if (ax <= SOFT_KNEE) return x
        val excess = ax - SOFT_KNEE
        val compressed = SOFT_KNEE + excess / (1f + excess * 4f)
        val clamped = compressed.coerceAtMost(0.995f)
        return if (x < 0f) -clamped else clamped
    }

    companion object {
        private const val TARGET_RMS = 0.16f
        private const val SILENCE_RMS_THRESHOLD = 0.008f
        private const val MIN_GAIN = 0.35f
        private const val MAX_GAIN = 2.4f
        private const val PEAK_CEILING = 0.94f
        private const val SOFT_KNEE = 0.88f
        private const val ATTACK_COEFF = 0.18f
        private const val RELEASE_COEFF = 0.025f
    }
}
