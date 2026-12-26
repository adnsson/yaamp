package adnsson.musicplayer.player.audio

import adnsson.musicplayer.ui.components.player.AudioFrequencyState
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * 10-Band RBJ Biquad Equalizer untuk Media3 AudioSink:
 * - Band 0: Low-Shelf (sub-bass padat & merata)
 * - Band 1..8: Peaking EQ (Q = 1.41)
 * - Band 9: High-Shelf (treble jernih & airy)
 * - Dilengkapi Preamp, Soft-Clip Limiter anti-pecah, Stereo Widener (Mid/Side),
 *   dan analisis 5 pita frekuensi PCM untuk visualizer tanpa izin mikrofon.
 */
@OptIn(UnstableApi::class)
class BiquadEqualizerProcessor(
    val frequenciesHz: FloatArray = DEFAULT_10_BAND_FREQUENCIES
) : BaseAudioProcessor() {

    companion object {
        val DEFAULT_10_BAND_FREQUENCIES = floatArrayOf(
            31.25f, 62.5f, 125f, 250f, 500f,
            1000f, 2000f, 4000f, 8000f, 16000f
        )

        private const val PEAKING_Q = 1.4142135623730951
        private const val SHELF_SLOPE = 1.0
        private const val LIMITER_THRESHOLD = 0.92 // ~ -0.72 dBFS
        private const val LIMITER_HEADROOM = 1.0 - LIMITER_THRESHOLD
    }

    private val bandCount = frequenciesHz.size
    private val bandGainsDb = FloatArray(bandCount)

    @Volatile
    private var isEqEnabled: Boolean = false

    @Volatile
    private var preampDb: Float = 0f

    @Volatile
    private var stereoWidth: Float = 1.0f

    @Volatile
    private var coefficientsDirty: Boolean = true

    private val b0 = DoubleArray(bandCount) { 1.0 }
    private val b1 = DoubleArray(bandCount)
    private val b2 = DoubleArray(bandCount)
    private val a1 = DoubleArray(bandCount)
    private val a2 = DoubleArray(bandCount)
    private val bandActive = BooleanArray(bandCount)

    // State delay Transposed Direct Form II: [channel][band]
    private var z1 = Array(2) { DoubleArray(bandCount) }
    private var z2 = Array(2) { DoubleArray(bandCount) }

    private var cachedPreampLinear: Double = 1.0

    fun setEnabled(enabled: Boolean) {
        if (isEqEnabled != enabled) {
            isEqEnabled = enabled
            if (enabled) {
                resetFilterStates()
                coefficientsDirty = true
            }
        }
    }

    fun isEnabled(): Boolean = isEqEnabled

    fun setPreampDb(db: Float) {
        val clamped = db.coerceIn(-15f, 15f)
        if (preampDb != clamped) {
            preampDb = clamped
            coefficientsDirty = true
        }
    }

    fun setBandLevel(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0 until bandCount) return
        val clamped = gainDb.coerceIn(-15f, 15f)
        if (bandGainsDb[bandIndex] != clamped) {
            bandGainsDb[bandIndex] = clamped
            coefficientsDirty = true
        }
    }

    fun setAllBands(gainsDb: FloatArray) {
        val count = minOf(bandCount, gainsDb.size)
        for (i in 0 until count) {
            bandGainsDb[i] = gainsDb[i].coerceIn(-15f, 15f)
        }
        for (i in count until bandCount) {
            bandGainsDb[i] = 0f
        }
        coefficientsDirty = true
    }

    fun setStereoWidth(width: Float) {
        stereoWidth = width.coerceIn(0.5f, 1.5f)
    }

    fun resetToFlat() {
        preampDb = 0f
        for (i in 0 until bandCount) {
            bandGainsDb[i] = 0f
        }
        coefficientsDirty = true
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val supportedEncoding = when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT,
            C.ENCODING_PCM_24BIT,
            C.ENCODING_PCM_32BIT,
            C.ENCODING_PCM_FLOAT -> true
            else -> false
        }
        if (!supportedEncoding || inputAudioFormat.channelCount !in 1..2) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }

        if (z1.size != inputAudioFormat.channelCount) {
            z1 = Array(inputAudioFormat.channelCount) { DoubleArray(bandCount) }
            z2 = Array(inputAudioFormat.channelCount) { DoubleArray(bandCount) }
        } else {
            resetFilterStates()
        }
        coefficientsDirty = true
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        AudioFrequencyState.analyzePcm(
            buffer = inputBuffer,
            sampleRateHz = inputAudioFormat.sampleRate,
            channelCount = inputAudioFormat.channelCount,
            encoding = inputAudioFormat.encoding
        )

        // Fast pass-through saat EQ nonaktif (live toggle tanpa jeda/glitch)
        if (!isEqEnabled) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        if (coefficientsDirty) {
            recalculateCoefficients(inputAudioFormat.sampleRate.toDouble())
        }

        val channels = inputAudioFormat.channelCount
        val encoding = inputAudioFormat.encoding
        val bytesPerSample = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> return
        }

        val frameSize = bytesPerSample * channels
        val frameCount = remaining / frameSize
        if (frameCount == 0) return

        val out = replaceOutputBuffer(frameCount * frameSize)
        val width = stereoWidth.toDouble()
        val applyWidth = channels == 2 && abs(width - 1.0) > 0.001
        val preamp = cachedPreampLinear

        for (frame in 0 until frameCount) {
            if (channels == 1) {
                val raw = readSample(inputBuffer, encoding) * preamp
                val eqOut = processChannelSample(0, raw)
                writeSample(out, softLimit(eqOut), encoding)
            } else {
                val rawL = readSample(inputBuffer, encoding) * preamp
                val rawR = readSample(inputBuffer, encoding) * preamp

                var outL = processChannelSample(0, rawL)
                var outR = processChannelSample(1, rawR)

                if (applyWidth) {
                    val mid = (outL + outR) * 0.5
                    val side = (outL - outR) * 0.5 * width
                    outL = mid + side
                    outR = mid - side
                }

                writeSample(out, softLimit(outL), encoding)
                writeSample(out, softLimit(outR), encoding)
            }
        }

        out.flip()
    }

    override fun onFlush() {
        resetFilterStates()
    }

    override fun onReset() {
        resetFilterStates()
        coefficientsDirty = true
    }

    private fun resetFilterStates() {
        for (ch in z1.indices) {
            z1[ch].fill(0.0)
            z2[ch].fill(0.0)
        }
    }

    private fun processChannelSample(channel: Int, input: Double): Double {
        var x = input
        val chZ1 = z1[channel]
        val chZ2 = z2[channel]

        for (band in 0 until bandCount) {
            if (!bandActive[band]) continue
            val y = b0[band] * x + chZ1[band]
            chZ1[band] = b1[band] * x - a1[band] * y + chZ2[band]
            chZ2[band] = b2[band] * x - a2[band] * y
            x = y
        }
        return x
    }

    private fun recalculateCoefficients(sampleRate: Double) {
        if (sampleRate <= 0.0) return
        cachedPreampLinear = 10.0.pow(preampDb.toDouble() / 20.0)

        for (i in 0 until bandCount) {
            val gain = bandGainsDb[i].toDouble()
            val freq = frequenciesHz[i].toDouble()

            if (abs(gain) < 0.05 || freq <= 0.0 || freq >= sampleRate * 0.48) {
                bandActive[i] = false
                b0[i] = 1.0
                b1[i] = 0.0
                b2[i] = 0.0
                a1[i] = 0.0
                a2[i] = 0.0
                continue
            }

            bandActive[i] = true
            val w0 = 2.0 * PI * freq / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val a = 10.0.pow(gain / 40.0)

            val rawB0: Double
            val rawB1: Double
            val rawB2: Double
            val rawA0: Double
            val rawA1: Double
            val rawA2: Double

            when (i) {
                0 -> {
                    val alpha = sinW0 / 2.0 * sqrt((a + 1.0 / a) * (1.0 / SHELF_SLOPE - 1.0) + 2.0)
                    val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                    rawB0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
                    rawB1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
                    rawB2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
                    rawA0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
                    rawA1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
                    rawA2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
                }
                bandCount - 1 -> {
                    val alpha = sinW0 / 2.0 * sqrt((a + 1.0 / a) * (1.0 / SHELF_SLOPE - 1.0) + 2.0)
                    val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                    rawB0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
                    rawB1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
                    rawB2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
                    rawA0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
                    rawA1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
                    rawA2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha
                }
                else -> {
                    val alpha = sinW0 / (2.0 * PEAKING_Q)
                    rawB0 = 1.0 + alpha * a
                    rawB1 = -2.0 * cosW0
                    rawB2 = 1.0 - alpha * a
                    rawA0 = 1.0 + alpha / a
                    rawA1 = -2.0 * cosW0
                    rawA2 = 1.0 - alpha / a
                }
            }

            b0[i] = rawB0 / rawA0
            b1[i] = rawB1 / rawA0
            b2[i] = rawB2 / rawA0
            a1[i] = rawA1 / rawA0
            a2[i] = rawA2 / rawA0
        }

        coefficientsDirty = false
    }

    private fun softLimit(x: Double): Double = when {
        x > LIMITER_THRESHOLD -> LIMITER_THRESHOLD + LIMITER_HEADROOM * tanh((x - LIMITER_THRESHOLD) / LIMITER_HEADROOM)
        x < -LIMITER_THRESHOLD -> -LIMITER_THRESHOLD - LIMITER_HEADROOM * tanh((-x - LIMITER_THRESHOLD) / LIMITER_HEADROOM)
        else -> x
    }

    private fun readSample(buf: ByteBuffer, encoding: Int): Double = when (encoding) {
        C.ENCODING_PCM_16BIT -> buf.short.toDouble() / 32768.0
        C.ENCODING_PCM_24BIT -> {
            val b0 = buf.get().toInt() and 0xFF
            val b1 = buf.get().toInt() and 0xFF
            val b2 = buf.get().toInt()
            ((b0 or (b1 shl 8) or (b2 shl 16)) / 8388608.0)
        }
        C.ENCODING_PCM_32BIT -> buf.int.toDouble() / 2147483648.0
        C.ENCODING_PCM_FLOAT -> buf.float.toDouble()
        else -> 0.0
    }

    private fun writeSample(buf: ByteBuffer, sample: Double, encoding: Int) {
        val clamped = sample.coerceIn(-1.0, 1.0)
        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                buf.putShort((clamped * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort())
            }
            C.ENCODING_PCM_24BIT -> {
                val scaled = (clamped * 8388607.0).roundToInt().coerceIn(-8388608, 8388607)
                buf.put((scaled and 0xFF).toByte())
                buf.put(((scaled shr 8) and 0xFF).toByte())
                buf.put(((scaled shr 16) and 0xFF).toByte())
            }
            C.ENCODING_PCM_32BIT -> {
                buf.putInt((clamped * 2147483647.0).roundToLong().coerceIn(-2147483648L, 2147483647L).toInt())
            }
            C.ENCODING_PCM_FLOAT -> {
                buf.putFloat(clamped.toFloat())
            }
        }
    }
}
