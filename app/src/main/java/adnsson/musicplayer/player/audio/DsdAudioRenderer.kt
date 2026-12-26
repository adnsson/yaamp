package adnsson.musicplayer.player.audio

import adnsson.musicplayer.player.extractor.DsfExtractor
import com.decent.usbaudio.media3.UsbAudioSink
import android.os.Handler
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.CryptoConfig
import androidx.media3.decoder.DecoderException
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.decoder.SimpleDecoder
import androidx.media3.decoder.SimpleDecoderOutputBuffer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DecoderAudioRenderer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@UnstableApi
class DsdAudioRenderer(
    eventHandler: Handler?,
    eventListener: AudioRendererEventListener?,
    private val sink: AudioSink
) : DecoderAudioRenderer<DsdAudioRenderer.DsdDecoder>(eventHandler, eventListener, sink) {

    enum class DsdOutputMode {
        NATIVE_DSD,
        DOP,
        PCM
    }

    data class DsdPlaybackInfo(
        val mode: DsdOutputMode,
        val dsdSampleRate: Int,
        val outputSampleRate: Int,
        val channelCount: Int
    )

    override fun getName(): String = "DsdAudioRenderer"

    override fun supportsFormatInternal(format: Format): Int {
        val mime = format.sampleMimeType
        return if (mime == DsfExtractor.MIME_TYPE_DSD_LSBF_PLANAR ||
            mime == DsfExtractor.MIME_TYPE_DSD_MSBF_PLANAR
        ) {
            C.FORMAT_HANDLED
        } else {
            C.FORMAT_UNSUPPORTED_TYPE
        }
    }

    /**
     * Native DSD / DoP hanya valid untuk sink USB. Sink lain (mis. DefaultAudioSink) mengabaikan
     * `codecs` dan menjawab true untuk PCM 32-bit biasa, sehingga bit DSD mentah/DoP akan
     * dimainkan ke speaker sebagai hissing keras (atau error AudioTrack di 352.8 kHz).
     */
    private fun supportsDsdPassthrough(probe: Format): Boolean =
        sink is UsbAudioSink && sink.supportsFormat(probe)

    override fun createDecoder(format: Format, cryptoConfig: CryptoConfig?): DsdDecoder {
        val channelCount = format.channelCount.coerceAtLeast(1)
        val dsdSampleRate = format.sampleRate.coerceAtLeast(2822400)

        val nativeProbe = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_RAW)
            .setCodecs(CODEC_DSD_NATIVE)
            .setChannelCount(channelCount)
            .setSampleRate((dsdSampleRate / 32).coerceAtLeast(44100))
            .setPcmEncoding(C.ENCODING_PCM_32BIT)
            .build()

        val dopSampleRate = dsdSampleRate / 16
        val dopProbe = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_RAW)
            .setCodecs(CODEC_DSD_DOP)
            .setChannelCount(channelCount)
            .setSampleRate(dopSampleRate.coerceAtLeast(44100))
            .setPcmEncoding(C.ENCODING_PCM_32BIT)
            .build()

        val mode: DsdOutputMode
        val preferredPcmRate: Int

        when {
            supportsDsdPassthrough(nativeProbe) -> {
                mode = DsdOutputMode.NATIVE_DSD
                preferredPcmRate = nativeProbe.sampleRate
            }
            dsdSampleRate % 16 == 0 && supportsDsdPassthrough(dopProbe) -> {
                mode = DsdOutputMode.DOP
                preferredPcmRate = dopProbe.sampleRate
            }
            else -> {
                mode = DsdOutputMode.PCM
                val candidates = if (dsdSampleRate % 48000 == 0) {
                    intArrayOf(192000, 96000, 48000, 44100)
                } else {
                    intArrayOf(176400, 88200, 44100, 48000)
                }
                preferredPcmRate = candidates.firstOrNull { rate ->
                    val probe = Format.Builder()
                        .setSampleMimeType(MimeTypes.AUDIO_RAW)
                        .setChannelCount(channelCount)
                        .setSampleRate(rate)
                        .setPcmEncoding(C.ENCODING_PCM_32BIT)
                        .build()
                    sink.supportsFormat(probe)
                } ?: candidates.first()
            }
        }

        val holder = DecoderHolder()
        val decoder = DsdDecoder(format, mode, preferredPcmRate, holder).also { holder.decoder = it }
        Log.i("DsdAudioRenderer", "createDecoder: dsdRate=$dsdSampleRate mode=$mode " +
            "outRate=${decoder.outputSampleRate} sink=${sink.javaClass.simpleName}")
        _activePlaybackInfo.value = DsdPlaybackInfo(
            mode = mode,
            dsdSampleRate = dsdSampleRate,
            outputSampleRate = decoder.outputSampleRate,
            channelCount = channelCount
        )
        return decoder
    }

    override fun onDisabled() {
        _activePlaybackInfo.value = null
        super.onDisabled()
    }

    override fun getOutputFormat(decoder: DsdDecoder): Format {
        val codec = when (decoder.outputMode) {
            DsdOutputMode.NATIVE_DSD -> CODEC_DSD_NATIVE
            DsdOutputMode.DOP -> CODEC_DSD_DOP
            DsdOutputMode.PCM -> null
        }
        return Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_RAW)
            .setCodecs(codec)
            .setChannelCount(decoder.channelCount)
            .setSampleRate(decoder.outputSampleRate)
            .setPcmEncoding(C.ENCODING_PCM_32BIT)
            .build()
    }

    class DecoderHolder {
        var decoder: DsdDecoder? = null
    }

    /** Koefisien half-band simetris: tap tengah + pasangan tap ganjil pada offset ±[offsets]. */
    class HalfBandKernel(
        val length: Int,
        val center: Int,
        val centerCoeff: Float,
        val offsets: IntArray,
        val coeffs: FloatArray
    )

    class DsdDecoderException(message: String, cause: Throwable? = null) : DecoderException(message, cause)

    class DsdDecoder(
        format: Format,
        val outputMode: DsdOutputMode,
        targetPcmRate: Int,
        private val holder: DecoderHolder
    ) : SimpleDecoder<DecoderInputBuffer, SimpleDecoderOutputBuffer, DsdDecoderException>(
        Array(8) { DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL) },
        Array(8) { SimpleDecoderOutputBuffer { out -> holder.decoder?.releaseOutputBuffer(out) } }
    ) {
        val channelCount: Int = format.channelCount.coerceAtLeast(1)
        private val dsdSampleRate: Int = format.sampleRate.coerceAtLeast(2822400)
        private val isMsbFirst: Boolean = format.sampleMimeType == DsfExtractor.MIME_TYPE_DSD_MSBF_PLANAR
        private val isRawPassthrough: Boolean = outputMode != DsdOutputMode.PCM

        private val blockSizePerChannel: Int = format.initializationData
            .firstOrNull()
            ?.takeIf { it.size >= 4 }
            ?.let { ByteBuffer.wrap(it, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int }
            ?.takeIf { it > 0 }
            ?: 4096

        /**
         * Jalur PCM: tahap 1 = FIR berbasis LUT per byte (decimasi 8:1, DSD -> PCM ~352.8 kHz untuk DSD64),
         * lalu [halvingStages] tahap half-band 2:1 sampai sample rate keluaran. Tiap tahap hanya perlu menolak
         * pita alias miliknya sendiri, sehingga seluruh rantai jauh lebih tajam daripada satu FIR pendek
         * dan noise ultrasonik DSD tidak lagi terlipat (alias) ke pita audio.
         */
        private val halvingStages: Int = if (isRawPassthrough) {
            0
        } else {
            val ratio = (dsdSampleRate / targetPcmRate.coerceAtLeast(44100)).coerceAtLeast(8)
            val units = (ratio / 8).coerceAtLeast(1)
            (31 - units.countLeadingZeroBits()).coerceIn(0, MAX_HALVING_STAGES)
        }
        private val decimationFactor: Int = 8 shl halvingStages

        val outputSampleRate: Int = when (outputMode) {
            DsdOutputMode.NATIVE_DSD -> (dsdSampleRate / 32).coerceAtLeast(44100)
            DsdOutputMode.DOP -> (dsdSampleRate / 16).coerceAtLeast(44100)
            DsdOutputMode.PCM -> (dsdSampleRate / decimationFactor).coerceAtLeast(44100)
        }

        /** Tepi pita lolos: 20 kHz untuk 44.1 kHz, sampai 40 kHz untuk keluaran 88.2 kHz ke atas. */
        private val passbandHz: Double = min(0.4535 * outputSampleRate, MAX_PASSBAND_HZ)

        private val stage1Taps: DoubleArray = if (isRawPassthrough) {
            DoubleArray(0)
        } else {
            designStage1(dsdSampleRate.toDouble(), passbandHz)
        }
        private val filterBytes: Int = if (isRawPassthrough) 8 else stage1Taps.size / 8
        private val overlapBytes: Int = if (isRawPassthrough) 0 else filterBytes - 1

        private val lut: FloatArray = if (isRawPassthrough) {
            FloatArray(0)
        } else {
            buildStage1Lut(isMsbFirst, stage1Taps)
        }

        /** Kernel half-band tiap tahap (dipakai bersama semua kanal). Indeks 0 = tahap pertama setelah 8:1. */
        private val halfBands: Array<HalfBandKernel> = Array(halvingStages) { stage ->
            // Tahap ke-stage menerima sample rate keluaran * 2^(halvingStages - stage).
            val inputRate = outputSampleRate.toDouble() * (1 shl (halvingStages - stage))
            designHalfBand(passbandHz, inputRate)
        }
        private val stageDelay: Array<Array<FloatArray>> = Array(halvingStages) { stage ->
            Array(channelCount) { FloatArray(halfBands[stage].length - 1) }
        }
        private val stagePhase = IntArray(halvingStages)
        private val stagePhaseNext = IntArray(halvingStages)
        private val stageCounts = IntArray(halvingStages + 1)

        private val history: Array<ByteArray> = if (isRawPassthrough) {
            emptyArray()
        } else {
            Array(channelCount) { ByteArray(overlapBytes) { DSD_SILENCE_BYTE } }
        }
        private var channelWorkBuffer = if (isRawPassthrough) {
            ByteArray(0)
        } else {
            ByteArray(overlapBytes + blockSizePerChannel)
        }
        private var floatBufA = FloatArray(0)
        private var floatBufB = FloatArray(0)
        private var floatWork = FloatArray(0)

        private var dopFrameParity: Int = 0

        override fun getName(): String = when (outputMode) {
            DsdOutputMode.NATIVE_DSD -> "DsdNativeRepacker"
            DsdOutputMode.DOP -> "DsdDopRepacker"
            DsdOutputMode.PCM -> "DsdSoftwareDecoder"
        }

        override fun createInputBuffer(): DecoderInputBuffer =
            DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)

        override fun createOutputBuffer(): SimpleDecoderOutputBuffer =
            SimpleDecoderOutputBuffer { out -> holder.decoder?.releaseOutputBuffer(out) }

        override fun createUnexpectedDecodeException(error: Throwable): DsdDecoderException =
            DsdDecoderException("Unexpected DSD decode error", error)

        override fun decode(
            inputBuffer: DecoderInputBuffer,
            outputBuffer: SimpleDecoderOutputBuffer,
            reset: Boolean
        ): DsdDecoderException? {
            val inData = inputBuffer.data ?: return null
            val totalInputBytes = inData.remaining()
            if (totalInputBytes <= 0) {
                outputBuffer.init(inputBuffer.timeUs, 0)
                return null
            }

            if (reset) {
                dopFrameParity = 0
                if (!isRawPassthrough) {
                    for (ch in 0 until channelCount) {
                        history[ch].fill(DSD_SILENCE_BYTE)
                    }
                    for (stage in 0 until halvingStages) {
                        for (ch in 0 until channelCount) stageDelay[stage][ch].fill(0f)
                        stagePhase[stage] = 0
                    }
                }
            }

            return when (outputMode) {
                DsdOutputMode.NATIVE_DSD ->
                    repackNativeDsdU32(inData, totalInputBytes, inputBuffer.timeUs, outputBuffer)
                DsdOutputMode.DOP ->
                    repackDop32(inData, totalInputBytes, inputBuffer.timeUs, outputBuffer)
                DsdOutputMode.PCM ->
                    decodeToPcm(inData, totalInputBytes, inputBuffer.timeUs, outputBuffer)
            }
        }

        private fun decodeToPcm(
            inData: ByteBuffer,
            totalInputBytes: Int,
            timeUs: Long,
            outputBuffer: SimpleDecoderOutputBuffer
        ): DsdDecoderException? {
            val perChannelBytes = totalInputBytes / channelCount
            if (perChannelBytes <= 0) {
                outputBuffer.init(timeUs, 0)
                return null
            }

            // Jumlah sample tiap tahap ditentukan lebih dulu (sama untuk semua kanal), termasuk fase 2:1 yang dibawa
            // antar buffer, sehingga ukuran keluaran diketahui sebelum memproses dan tidak ada sample yang hilang.
            stageCounts[0] = perChannelBytes
            for (stage in 0 until halvingStages) {
                val n = stageCounts[stage]
                val phase = stagePhase[stage]
                val produced = if (n - 1 >= phase) (n - 1 - phase) / 2 + 1 else 0
                stageCounts[stage + 1] = produced
                stagePhaseNext[stage] = phase + 2 * produced - n
            }
            val pcmFrames = stageCounts[halvingStages]
            val outBytes = pcmFrames * channelCount * 4
            val outData = outputBuffer.init(timeUs, outBytes)
            outData.order(ByteOrder.LITTLE_ENDIAN)

            if (channelWorkBuffer.size < overlapBytes + perChannelBytes) {
                channelWorkBuffer = ByteArray(overlapBytes + perChannelBytes)
            }
            if (floatBufA.size < perChannelBytes) {
                floatBufA = FloatArray(perChannelBytes)
                floatBufB = FloatArray(perChannelBytes)
            }

            val source = inData.duplicate()
            val basePos = inData.position()
            val stride = channelCount * 4
            val scale = PCM_GAIN * 2147483648f

            for (ch in 0 until channelCount) {
                val hist = history[ch]
                System.arraycopy(hist, 0, channelWorkBuffer, 0, overlapBytes)
                source.position(basePos + ch * perChannelBytes)
                source.get(channelWorkBuffer, overlapBytes, perChannelBytes)
                if (overlapBytes > 0) {
                    System.arraycopy(channelWorkBuffer, perChannelBytes, hist, 0, overlapBytes)
                }

                // Tahap 1: 8:1 lewat LUT (satu sample keluaran per byte masukan).
                var current = floatBufA
                var spare = floatBufB
                val work = channelWorkBuffer
                val taps = filterBytes
                for (i in 0 until perChannelBytes) {
                    var acc = 0f
                    for (b in 0 until taps) {
                        acc += lut[(b shl 8) or (work[i + b].toInt() and 0xFF)]
                    }
                    current[i] = acc
                }

                // Tahap half-band 2:1 berikutnya.
                for (stage in 0 until halvingStages) {
                    val produced = halfBandDecimate(
                        kernel = halfBands[stage],
                        delay = stageDelay[stage][ch],
                        input = current,
                        count = stageCounts[stage],
                        phase = stagePhase[stage],
                        output = spare
                    )
                    val swap = current
                    current = spare
                    spare = swap
                    check(produced == stageCounts[stage + 1])
                }

                var outByteOffset = ch * 4
                for (frame in 0 until pcmFrames) {
                    outData.putInt(outByteOffset, (current[frame] * scale).toInt())
                    outByteOffset += stride
                }
            }

            for (stage in 0 until halvingStages) stagePhase[stage] = stagePhaseNext[stage]

            outData.position(0)
            outData.limit(outBytes)
            return null
        }

        /**
         * Dekimasi 2:1 dengan filter half-band simetris (hanya tap ganjil + tap tengah). [delay] menyimpan
         * N-1 sample masukan terakhir sehingga hasilnya kontinu antar buffer. Mengembalikan jumlah keluaran.
         */
        private fun halfBandDecimate(
            kernel: HalfBandKernel,
            delay: FloatArray,
            input: FloatArray,
            count: Int,
            phase: Int,
            output: FloatArray
        ): Int {
            val history = kernel.length - 1
            if (floatWork.size < history + count) floatWork = FloatArray(history + count)
            val buf = floatWork
            System.arraycopy(delay, 0, buf, 0, history)
            System.arraycopy(input, 0, buf, history, count)

            val offsets = kernel.offsets
            val coeffs = kernel.coeffs
            val center = kernel.center
            val centerCoeff = kernel.centerCoeff
            var p = phase
            var produced = 0
            while (p <= count - 1) {
                val base = p + center
                var acc = centerCoeff * buf[base]
                for (j in offsets.indices) {
                    val o = offsets[j]
                    acc += coeffs[j] * (buf[base - o] + buf[base + o])
                }
                output[produced++] = acc
                p += 2
            }
            System.arraycopy(buf, count, delay, 0, history)
            return produced
        }

        private fun repackNativeDsdU32(
            inData: ByteBuffer,
            totalInputBytes: Int,
            timeUs: Long,
            outputBuffer: SimpleDecoderOutputBuffer
        ): DsdDecoderException? {
            val perChannelBytes = totalInputBytes / channelCount
            val wordCount = perChannelBytes / 4
            if (wordCount <= 0) {
                outputBuffer.init(timeUs, 0)
                return null
            }

            val outBytes = wordCount * channelCount * 4
            val outData = outputBuffer.init(timeUs, outBytes)
            val basePos = inData.position()
            val reverse = !isMsbFirst

            for (w in 0 until wordCount) {
                val wordOffset = w * 4
                for (ch in 0 until channelCount) {
                    val srcPos = basePos + ch * perChannelBytes + wordOffset
                    for (b in 0 until 4) {
                        val rawByte = inData.get(srcPos + b).toInt() and 0xFF
                        outData.put(if (reverse) BIT_REVERSE_TABLE[rawByte] else rawByte.toByte())
                    }
                }
            }

            outData.position(0)
            outData.limit(outBytes)
            return null
        }

        private fun repackDop32(
            inData: ByteBuffer,
            totalInputBytes: Int,
            timeUs: Long,
            outputBuffer: SimpleDecoderOutputBuffer
        ): DsdDecoderException? {
            val perChannelBytes = totalInputBytes / channelCount
            val dopFrames = perChannelBytes / 2
            if (dopFrames <= 0) {
                outputBuffer.init(timeUs, 0)
                return null
            }

            val outBytes = dopFrames * channelCount * 4
            val outData = outputBuffer.init(timeUs, outBytes)
            outData.order(ByteOrder.LITTLE_ENDIAN)

            val basePos = inData.position()
            val reverse = !isMsbFirst
            var parity = dopFrameParity

            for (f in 0 until dopFrames) {
                val marker = if ((parity and 1) == 0) 0x05 else 0xFA
                parity++
                val byteOffset = f * 2

                for (ch in 0 until channelCount) {
                    val srcPos = basePos + ch * perChannelBytes + byteOffset
                    val raw0 = inData.get(srcPos).toInt() and 0xFF
                    val raw1 = inData.get(srcPos + 1).toInt() and 0xFF
                    val b0 = if (reverse) (BIT_REVERSE_TABLE[raw0].toInt() and 0xFF) else raw0
                    val b1 = if (reverse) (BIT_REVERSE_TABLE[raw1].toInt() and 0xFF) else raw1
                    outData.putInt((marker shl 24) or (b0 shl 16) or (b1 shl 8))
                }
            }

            dopFrameParity = parity and 1
            outData.position(0)
            outData.limit(outBytes)
            return null
        }

        companion object {
            private const val DSD_SILENCE_BYTE: Byte = 0x55

            private val BIT_REVERSE_TABLE = ByteArray(256) { v ->
                var x = v
                var r = 0
                for (bit in 0 until 8) {
                    r = (r shl 1) or (x and 1)
                    x = x ushr 1
                }
                r.toByte()
            }

            /** Penekanan stopband target (dB) untuk semua tahap. */
            private const val STOPBAND_DB = 120.0

            /** Gain keluaran PCM: 100% modulasi = 0 dBFS, maka 0 dB DSD (50% modulasi) dikali 2 (+6 dB). */
            private const val PCM_GAIN = 2.0f

            private const val MAX_PASSBAND_HZ = 40_000.0
            private const val MAX_HALVING_STAGES = 6

            private fun besselI0(x: Double): Double {
                var sum = 1.0
                var term = 1.0
                val q = x * x / 4.0
                var k = 1
                while (term > 1e-12 * sum) {
                    term *= q / (k.toDouble() * k)
                    sum += term
                    k++
                }
                return sum
            }

            private fun kaiserBeta(attenuationDb: Double): Double = when {
                attenuationDb > 50.0 -> 0.1102 * (attenuationDb - 8.7)
                attenuationDb >= 21.0 -> 0.5842 * (attenuationDb - 21.0).pow(0.4) + 0.07886 * (attenuationDb - 21.0)
                else -> 0.0
            }

            /** Nilai jendela Kaiser pada offset [m] dari tengah (|m| <= halfSpan). */
            private fun kaiserWindow(m: Double, halfSpan: Double, beta: Double): Double {
                val r = m / halfSpan
                val inside = (1.0 - r * r).coerceAtLeast(0.0)
                return besselI0(beta * sqrt(inside)) / besselI0(beta)
            }

            private fun kaiserOrder(attenuationDb: Double, normalizedTransition: Double): Int =
                ceil((attenuationDb - 7.95) / (14.36 * normalizedTransition)).toInt()

            /**
             * Tahap 1: low-pass 8:1 pada sample rate DSD. Cutoff di fs/16 (Nyquist keluaran tahap 1), transisi dari
             * [passbandHz] sampai F1 - [passbandHz] karena hanya pita di sekitar kelipatan F1 yang teralias ke audio.
             */
            private fun designStage1(dsdRate: Double, passbandHz: Double): DoubleArray {
                val f1 = dsdRate / 8.0
                val transition = ((f1 - 2.0 * passbandHz) / dsdRate).coerceAtLeast(0.02)
                val bytes = ceil(kaiserOrder(STOPBAND_DB, transition) / 8.0).toInt().coerceIn(8, 32)
                val taps = bytes * 8
                val center = (taps - 1) / 2.0
                val beta = kaiserBeta(STOPBAND_DB)
                val h = DoubleArray(taps) { n ->
                    val m = n - center
                    val ideal = if (abs(m) < 1e-9) 0.125 else sin(PI * m / 8.0) / (PI * m)
                    ideal * kaiserWindow(m, center, beta)
                }
                val sum = h.sum()
                for (i in h.indices) h[i] /= sum // gain DC = 1
                return h
            }

            private fun buildStage1Lut(msbFirst: Boolean, taps: DoubleArray): FloatArray {
                val filterBytes = taps.size / 8
                val lut = FloatArray(filterBytes * 256)
                for (bytePos in 0 until filterBytes) {
                    for (byteVal in 0 until 256) {
                        var sum = 0.0
                        for (bit in 0 until 8) {
                            val tapIdx = if (msbFirst) bytePos * 8 + (7 - bit) else bytePos * 8 + bit
                            val sign = if (((byteVal ushr bit) and 1) != 0) 1.0 else -1.0
                            sum += sign * taps[tapIdx]
                        }
                        lut[(bytePos shl 8) or byteVal] = sum.toFloat()
                    }
                }
                return lut
            }

            /**
             * Half-band 2:1 dengan jendela Kaiser. Panjang N = 4k + 3; hanya tap ganjil dari tengah yang tidak nol.
             * Transisi simetris: [passbandHz] sampai (inputRate/2 - passbandHz).
             */
            private fun designHalfBand(passbandHz: Double, inputRate: Double): HalfBandKernel {
                val transition = (0.5 - 2.0 * passbandHz / inputRate).coerceAtLeast(0.02)
                val order = kaiserOrder(STOPBAND_DB, transition)
                val k = ceil((order - 3) / 4.0).toInt().coerceIn(1, 80)
                val length = 4 * k + 3
                val center = 2 * k + 1
                val beta = kaiserBeta(STOPBAND_DB)

                val offsets = IntArray(k + 1) { 2 * it + 1 }
                val raw = DoubleArray(offsets.size) { idx ->
                    val m = offsets[idx].toDouble()
                    val ideal = sin(PI * m / 2.0) / (PI * m)
                    ideal * kaiserWindow(m, center.toDouble(), beta)
                }
                val total = 0.5 + 2.0 * raw.sum()
                return HalfBandKernel(
                    length = length,
                    center = center,
                    centerCoeff = (0.5 / total).toFloat(),
                    offsets = offsets,
                    coeffs = FloatArray(raw.size) { (raw[it] / total).toFloat() }
                )
            }
        }
    }

    companion object {
        const val CODEC_DSD_NATIVE = "dsd-native"
        const val CODEC_DSD_DOP = "dsd-dop"

        private val _activePlaybackInfo = MutableStateFlow<DsdPlaybackInfo?>(null)
        val activePlaybackInfo: StateFlow<DsdPlaybackInfo?> = _activePlaybackInfo.asStateFlow()
    }
}
