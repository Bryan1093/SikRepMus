package com.example.sikrepmus.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

@OptIn(UnstableApi::class)
class DspAudioProcessor : BaseAudioProcessor() {

    companion object {
        private const val MAX_STAGES = 16

        data class BiquadCoeffs(
            val b0: Double,
            val b1: Double,
            val b2: Double,
            val a1: Double,
            val a2: Double
        )

        fun computeBiquad(
            type: BiquadFilterType,
            freqHz: Double,
            gainDb: Double,
            q: Double,
            sampleRate: Double
        ): BiquadCoeffs {
            val safeFreq = freqHz.coerceIn(15.0, sampleRate * 0.45)
            val safeQ = q.coerceIn(0.2, 12.0)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * safeFreq / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)

            var b0 = 1.0
            var b1 = 0.0
            var b2 = 0.0
            var a0 = 1.0
            var a1 = 0.0
            var a2 = 0.0

            when (type) {
                BiquadFilterType.PEAKING -> {
                    val alpha = sinW0 / (2.0 * safeQ)
                    b0 = 1.0 + alpha * a
                    b1 = -2.0 * cosW0
                    b2 = 1.0 - alpha * a
                    a0 = 1.0 + alpha / a
                    a1 = -2.0 * cosW0
                    a2 = 1.0 - alpha / a
                }
                BiquadFilterType.LOW_SHELF -> {
                    val alpha = sinW0 / 2.0 * sqrt((a + 1.0 / a) * (1.0 / safeQ - 1.0) + 2.0).coerceAtLeast(0.01)
                    val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                    b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
                    b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
                    b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
                    a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
                    a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
                    a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
                }
                BiquadFilterType.HIGH_SHELF -> {
                    val alpha = sinW0 / 2.0 * sqrt((a + 1.0 / a) * (1.0 / safeQ - 1.0) + 2.0).coerceAtLeast(0.01)
                    val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                    b0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
                    b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
                    b2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
                    a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
                    a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
                    a2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha
                }
            }

            return BiquadCoeffs(
                b0 = b0 / a0,
                b1 = b1 / a0,
                b2 = b2 / a0,
                a1 = a1 / a0,
                a2 = a2 / a0
            )
        }

        fun computeFrequencyResponseDb(
            state: EqualizerState,
            freqHz: Float,
            sampleRate: Int = 44100
        ): Float {
            if (!state.enabled) return 0f
            val w = 2.0 * PI * freqHz / sampleRate
            val cosW = cos(w)
            val cos2W = cos(2.0 * w)
            val sinW = sin(w)
            val sin2W = sin(2.0 * w)

            var totalMag = 10.0.pow(state.preampDb / 20.0)
            val activeStages = when (state.mode) {
                EqMode.GRAPHIC -> {
                    val bassOffsets = floatArrayOf(6f, 5f, 3.5f, 2f)
                    AudioEffectsHolder.bandFrequenciesHz.mapIndexed { idx, f ->
                        val extra = if (idx < bassOffsets.size) bassOffsets[idx] * state.bassBoostPercent else 0f
                        val gain = (state.bandsDb.getOrElse(idx) { 0f } + extra).coerceIn(-12f, 12f)
                        computeBiquad(BiquadFilterType.PEAKING, f.toDouble(), gain.toDouble(), 1.4, sampleRate.toDouble())
                    }
                }
                EqMode.PARAMETRIC -> {
                    state.parametricBands.filter { it.enabled && abs(it.gainDb) > 0.05f }.map {
                        computeBiquad(it.type, it.freqHz.toDouble(), it.gainDb.toDouble(), it.q.toDouble(), sampleRate.toDouble())
                    }
                }
                EqMode.TONE_HIFI -> {
                    listOf(
                        computeBiquad(BiquadFilterType.LOW_SHELF, 110.0, state.toneBassDb.toDouble(), 0.7, sampleRate.toDouble()),
                        computeBiquad(BiquadFilterType.HIGH_SHELF, 7500.0, state.toneTrebleDb.toDouble(), 0.7, sampleRate.toDouble())
                    )
                }
            }

            for (c in activeStages) {
                val numR = c.b0 + c.b1 * cosW + c.b2 * cos2W
                val numI = -c.b1 * sinW - c.b2 * sin2W
                val denR = 1.0 + c.a1 * cosW + c.a2 * cos2W
                val denI = -c.a1 * sinW - c.a2 * sin2W
                val numMag = sqrt(numR * numR + numI * numI)
                val denMag = sqrt(denR * denR + denI * denI).coerceAtLeast(1e-9)
                totalMag *= (numMag / denMag)
            }

            return (20.0 * log10(totalMag.coerceAtLeast(1e-6))).toFloat().coerceIn(-18f, 18f)
        }
    }

    private var channelCount = 2
    private var sampleRate = 44100
    private var lastState: EqualizerState? = null
    private var activeStageCount = 0
    private var preampGain = 1.0
    private var autoHeadroom = 1.0
    private var limiterGain = 1.0

    private val b0 = DoubleArray(MAX_STAGES)
    private val b1 = DoubleArray(MAX_STAGES)
    private val b2 = DoubleArray(MAX_STAGES)
    private val a1 = DoubleArray(MAX_STAGES)
    private val a2 = DoubleArray(MAX_STAGES)

    private val z1L = DoubleArray(MAX_STAGES)
    private val z2L = DoubleArray(MAX_STAGES)
    private val z1R = DoubleArray(MAX_STAGES)
    private val z2R = DoubleArray(MAX_STAGES)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        channelCount = inputAudioFormat.channelCount.coerceIn(1, 2)
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        lastState = null
        resetDelayLines()
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val state = AudioEffectsHolder.state.value
        val needsProcessing = state.enabled || abs(state.balance) > 0.01f || state.monoEnabled

        val out = replaceOutputBuffer(remaining)
        if (!needsProcessing) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        if (state !== lastState) {
            rebuildCoeffs(state)
            lastState = state
        }

        val src = inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        out.order(ByteOrder.LITTLE_ENDIAN)

        val gainL = if (state.balance > 0f) (1f - state.balance).toDouble() else 1.0
        val gainR = if (state.balance < 0f) (1f + state.balance).toDouble() else 1.0
        val stages = if (state.enabled) activeStageCount else 0
        val pre = if (state.enabled) preampGain * autoHeadroom else 1.0

        val frameBytes = channelCount * 2
        while (src.remaining() >= frameBytes) {
            if (channelCount == 1) {
                var s = (src.short / 32768.0) * pre
                for (i in 0 until stages) {
                    val y = b0[i] * s + z1L[i]
                    z1L[i] = b1[i] * s - a1[i] * y + z2L[i]
                    z2L[i] = b2[i] * s - a2[i] * y
                    s = y
                }
                val limited = applyPeakLimiter(abs(s))
                val clipped = softClip(s * limited)
                out.putShort((clipped * 32767.0).toInt().coerceIn(-32768, 32767).toShort())
            } else {
                var l = (src.short / 32768.0) * pre
                var r = (src.short / 32768.0) * pre

                for (i in 0 until stages) {
                    val yL = b0[i] * l + z1L[i]
                    z1L[i] = b1[i] * l - a1[i] * yL + z2L[i]
                    z2L[i] = b2[i] * l - a2[i] * yL
                    l = yL

                    val yR = b0[i] * r + z1R[i]
                    z1R[i] = b1[i] * r - a1[i] * yR + z2R[i]
                    z2R[i] = b2[i] * r - a2[i] * yR
                    r = yR
                }

                if (state.monoEnabled) {
                    val m = (l + r) * 0.5
                    l = m
                    r = m
                }

                val lBal = l * gainL
                val rBal = r * gainR
                val peak = maxOf(abs(lBal), abs(rBal))
                val lim = applyPeakLimiter(peak)
                l = softClip(lBal * lim)
                r = softClip(rBal * lim)

                out.putShort((l * 32767.0).toInt().coerceIn(-32768, 32767).toShort())
                out.putShort((r * 32767.0).toInt().coerceIn(-32768, 32767).toShort())
            }
        }
        out.flip()
    }

    override fun onFlush() {
        resetDelayLines()
    }

    override fun onReset() {
        resetDelayLines()
        lastState = null
    }

    private fun applyPeakLimiter(peak: Double): Double {
        val threshold = 0.88
        val targetGain = if (peak > threshold) (threshold / peak) else 1.0
        val coeff = if (targetGain < limiterGain) 0.025 else 0.00045
        limiterGain += (targetGain - limiterGain) * coeff
        return limiterGain.coerceIn(0.15, 1.0)
    }

    private fun softClip(x: Double): Double {
        if (abs(x) <= 0.90) return x
        val sign = if (x >= 0.0) 1.0 else -1.0
        return sign * (0.90 + 0.09 * tanh((abs(x) - 0.90) / 0.09))
    }

    private fun resetDelayLines() {
        limiterGain = 1.0
        z1L.fill(0.0)
        z2L.fill(0.0)
        z1R.fill(0.0)
        z2R.fill(0.0)
    }

    private fun rebuildCoeffs(state: EqualizerState) {
        preampGain = 10.0.pow(state.preampDb / 20.0)
        var maxPositiveBoost = 0.0
        var count = 0
        val sr = sampleRate.toDouble()

        when (state.mode) {
            EqMode.GRAPHIC -> {
                val bassOffsets = floatArrayOf(6f, 5f, 3.5f, 2f)
                for (idx in AudioEffectsHolder.bandFrequenciesHz.indices) {
                    val extra = if (idx < bassOffsets.size) bassOffsets[idx] * state.bassBoostPercent else 0f
                    val gain = (state.bandsDb.getOrElse(idx) { 0f } + extra).coerceIn(-12f, 12f)
                    if (gain > maxPositiveBoost) maxPositiveBoost = gain.toDouble()
                    if (abs(gain) > 0.05f && count < MAX_STAGES) {
                        val c = computeBiquad(
                            BiquadFilterType.PEAKING,
                            AudioEffectsHolder.bandFrequenciesHz[idx].toDouble(),
                            gain.toDouble(),
                            1.4,
                            sr
                        )
                        setStage(count++, c)
                    }
                }
            }
            EqMode.PARAMETRIC -> {
                for (band in state.parametricBands) {
                    if (band.enabled && band.gainDb > maxPositiveBoost) {
                        maxPositiveBoost = band.gainDb.toDouble()
                    }
                    if (band.enabled && abs(band.gainDb) > 0.05f && count < MAX_STAGES) {
                        val c = computeBiquad(
                            band.type,
                            band.freqHz.toDouble(),
                            band.gainDb.toDouble(),
                            band.q.toDouble(),
                            sr
                        )
                        setStage(count++, c)
                    }
                }
            }
            EqMode.TONE_HIFI -> {
                maxPositiveBoost = maxOf(state.toneBassDb.toDouble(), state.toneTrebleDb.toDouble(), 0.0)
                if (abs(state.toneBassDb) > 0.05f) {
                    setStage(
                        count++,
                        computeBiquad(BiquadFilterType.LOW_SHELF, 110.0, state.toneBassDb.toDouble(), 0.7, sr)
                    )
                }
                if (abs(state.toneTrebleDb) > 0.05f) {
                    setStage(
                        count++,
                        computeBiquad(BiquadFilterType.HIGH_SHELF, 7500.0, state.toneTrebleDb.toDouble(), 0.7, sr)
                    )
                }
            }
        }
        autoHeadroom = 10.0.pow(-(maxPositiveBoost * 0.40) / 20.0)
        activeStageCount = count
    }

    private fun setStage(idx: Int, c: BiquadCoeffs) {
        b0[idx] = c.b0
        b1[idx] = c.b1
        b2[idx] = c.b2
        a1[idx] = c.a1
        a2[idx] = c.a2
    }
}
