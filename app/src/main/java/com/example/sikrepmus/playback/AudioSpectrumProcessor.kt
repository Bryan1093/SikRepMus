package com.example.sikrepmus.playback

import android.os.SystemClock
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class VisualizerData(
    val bands: List<Float> = List(32) { 0f },
    val bass: Float = 0f,
    val mid: Float = 0f,
    val treble: Float = 0f
)

object AudioVisualizerBus {
    private val _data = MutableStateFlow(VisualizerData())
    val data: StateFlow<VisualizerData> = _data.asStateFlow()

    fun update(newData: VisualizerData) {
        _data.value = newData
    }

    fun reset() {
        _data.value = VisualizerData()
    }
}

@OptIn(UnstableApi::class)
class AudioSpectrumProcessor : BaseAudioProcessor() {

    companion object {
        private const val FFT_SIZE = 1024
        private const val BAND_COUNT = 32
        private const val MIN_EMIT_INTERVAL_MS = 28L
    }

    private var channelCount = 2
    private var sampleRate = 44100
    private var lastEmitMs = 0L

    private val ringBuffer = FloatArray(FFT_SIZE)
    private var ringIndex = 0

    private val hannWindow = FloatArray(FFT_SIZE) { i ->
        (0.5f * (1f - cos(2.0 * PI * i / (FFT_SIZE - 1)))).toFloat()
    }
    private val real = FloatArray(FFT_SIZE)
    private val imag = FloatArray(FFT_SIZE)
    private val bandValues = FloatArray(BAND_COUNT)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return

        // Capture PCM 16-bit mono samples from a duplicate buffer without altering inputBuffer position
        val copy = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val frameBytes = channelCount * 2
        while (copy.remaining() >= frameBytes) {
            var sum = 0f
            for (ch in 0 until channelCount) {
                sum += copy.short / 32768f
            }
            ringBuffer[ringIndex] = sum / channelCount
            ringIndex = (ringIndex + 1) % FFT_SIZE
        }

        // Pass audio through untouched
        val remaining = inputBuffer.remaining()
        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()

        val now = SystemClock.elapsedRealtime()
        if (now - lastEmitMs >= MIN_EMIT_INTERVAL_MS) {
            lastEmitMs = now
            computeSpectrum()
        }
    }

    override fun onFlush() {
        ringBuffer.fill(0f)
        ringIndex = 0
        AudioVisualizerBus.reset()
    }

    override fun onReset() {
        ringBuffer.fill(0f)
        ringIndex = 0
        AudioVisualizerBus.reset()
    }

    private fun computeSpectrum() {
        for (i in 0 until FFT_SIZE) {
            val sample = ringBuffer[(ringIndex + i) % FFT_SIZE]
            real[i] = sample * hannWindow[i]
            imag[i] = 0f
        }

        fftInPlace(real, imag)

        // Bin magnitudes into 32 logarithmic bands from ~40 Hz to ~16 kHz
        val halfFft = FFT_SIZE / 2
        val minFreq = 40.0
        val maxFreq = (sampleRate / 2.0).coerceAtMost(16000.0)
        val logRatio = ln(maxFreq / minFreq)

        for (b in 0 until BAND_COUNT) {
            val fLow = minFreq * kotlin.math.exp(logRatio * b / BAND_COUNT)
            val fHigh = minFreq * kotlin.math.exp(logRatio * (b + 1) / BAND_COUNT)
            val binLow = ((fLow * FFT_SIZE) / sampleRate).toInt().coerceIn(1, halfFft - 1)
            val binHigh = ((fHigh * FFT_SIZE) / sampleRate).toInt().coerceIn(binLow, halfFft - 1)

            var maxMag = 0f
            for (bin in binLow..binHigh) {
                val re = real[bin]
                val im = imag[bin]
                val mag = sqrt(re * re + im * im) / (FFT_SIZE / 2f)
                if (mag > maxMag) maxMag = mag
            }

            // Convert magnitude to normalized dB scale (-60 dB .. 0 dB -> 0f .. 1f)
            val db = if (maxMag > 1e-6f) 20f * log10(maxMag) else -60f
            val normalized = ((db + 55f) / 50f).coerceIn(0f, 1f)
            // Slight perceptual boost for higher frequencies
            val tilt = 1f + (b.toFloat() / BAND_COUNT) * 0.25f
            bandValues[b] = (normalized * tilt).coerceIn(0f, 1f)
        }

        val bass = averageRange(0, 5)
        val mid = averageRange(6, 17)
        val treble = averageRange(18, 31)

        AudioVisualizerBus.update(
            VisualizerData(
                bands = bandValues.toList(),
                bass = bass,
                mid = mid,
                treble = treble
            )
        )
    }

    private fun averageRange(start: Int, end: Int): Float {
        var sum = 0f
        val count = end - start + 1
        for (i in start..end) sum += bandValues[i]
        return (sum / count).coerceIn(0f, 1f)
    }

    private fun fftInPlace(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tmpR = re[i]; re[i] = re[j]; re[j] = tmpR
                val tmpI = im[i]; im[i] = im[j]; im[j] = tmpI
            }
        }

        var len = 2
        while (len <= n) {
            val angle = -2.0 * PI / len
            val wLenR = cos(angle).toFloat()
            val wLenI = sin(angle).toFloat()
            var i = 0
            while (i < n) {
                var wR = 1f
                var wI = 0f
                val half = len / 2
                for (k in 0 until half) {
                    val uR = re[i + k]
                    val uI = im[i + k]
                    val idx = i + k + half
                    val vR = re[idx] * wR - im[idx] * wI
                    val vI = re[idx] * wI + im[idx] * wR
                    re[i + k] = uR + vR
                    im[i + k] = uI + vI
                    re[idx] = uR - vR
                    im[idx] = uI - vI
                    val nextWR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextWR
                }
                i += len
            }
            len = len shl 1
        }
    }
}
