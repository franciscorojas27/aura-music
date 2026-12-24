package com.auramusic.player.playback

import android.media.audiofx.Visualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow

/**
 * Real-time logarithmic FFT spectrum analyzer (RTA) powered by Android Visualizer.
 * Runs ONLY while the user opens the Equalizer with RTA enabled (zero idle battery drain).
 */
class RealtimeSpectrumAnalyzer(private val bandCount: Int = 32) {

    private var visualizer: Visualizer? = null
    private var attachedSessionId: Int = 0
    private val smoothed = FloatArray(bandCount)

    private val _bars = MutableStateFlow(List(bandCount) { 0f })
    val bars: StateFlow<List<Float>> = _bars.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    @Synchronized
    fun start(audioSessionId: Int): Boolean {
        if (audioSessionId <= 0) return false
        if (_isRunning.value && attachedSessionId == audioSessionId) return true
        stop()

        val started = runCatching {
            val v = Visualizer(audioSessionId)
            val range = Visualizer.getCaptureSizeRange()
            v.captureSize = range[1].coerceAtMost(1024)
            // Cap FFT capture to ~16 Hz (16,000 mHz) for smooth visuals with <50% CPU overhead
            val rate = (Visualizer.getMaxCaptureRate() / 3).coerceIn(10_000, 16_000)

            v.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(
                        visualizer: Visualizer?,
                        waveform: ByteArray?,
                        samplingRate: Int
                    ) = Unit

                    override fun onFftDataCapture(
                        visualizer: Visualizer?,
                        fft: ByteArray?,
                        samplingRate: Int
                    ) {
                        if (fft == null || fft.size < 4) return
                        processFft(fft)
                    }
                },
                rate,
                false,
                true
            )
            v.enabled = true
            visualizer = v
            attachedSessionId = audioSessionId
            true
        }.getOrDefault(false)

        _isRunning.value = started
        if (!started) {
            stop()
        }
        return started
    }

    @Synchronized
    fun stop() {
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
        attachedSessionId = 0
        _isRunning.value = false
        smoothed.fill(0f)
        _bars.value = List(bandCount) { 0f }
    }

    private fun processFft(fft: ByteArray) {
        val bins = fft.size / 2
        if (bins <= 2) return

        val maxBin = (bins - 1).toDouble()
        val out = FloatArray(bandCount)

        for (i in 0 until bandCount) {
            // Logarithmic frequency bin mapping (20 Hz -> Nyquist)
            val f0 = i.toDouble() / bandCount
            val f1 = (i + 1).toDouble() / bandCount
            val startBin = (maxBin.pow(f0)).toInt().coerceIn(1, bins - 1)
            val endBin = (maxBin.pow(f1)).toInt().coerceIn(startBin, bins - 1)

            var peakMag = 0.0
            for (b in startBin..endBin) {
                val real = fft[b * 2].toDouble()
                val imag = fft[b * 2 + 1].toDouble()
                val mag = hypot(real, imag)
                if (mag > peakMag) peakMag = mag
            }

            // Convert magnitude to pleasing normalized dB height [0..1]
            val dbNorm = if (peakMag <= 0.5) 0f else (ln(1.0 + peakMag) / ln(1.0 + 128.0)).toFloat().coerceIn(0f, 1f)
            // Fast attack, smooth liquid release
            val prev = smoothed[i]
            val next = if (dbNorm > prev) {
                prev * 0.35f + dbNorm * 0.65f
            } else {
                prev * 0.78f + dbNorm * 0.22f
            }
            smoothed[i] = next
            out[i] = next
        }

        _bars.value = out.toList()
    }
}
