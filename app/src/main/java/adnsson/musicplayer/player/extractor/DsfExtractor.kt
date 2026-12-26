package adnsson.musicplayer.player.extractor

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.ParserException
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

@UnstableApi
class DsfExtractor : Extractor {

    companion object {
        const val MIME_TYPE_DSD_LSBF_PLANAR = "audio/dsd-lsbf-planar"
        const val MIME_TYPE_DSD_MSBF_PLANAR = "audio/dsd-msbf-planar"

        // Batas validasi header: melindungi dari file korup/berbahaya (alokasi besar, pembagian nol, dsb).
        private const val MAX_HEADER_CHUNK_BYTES = 1L shl 20
        private const val MAX_FMT_CHUNK_BYTES = 4096L
        private const val MAX_CHANNELS = 8
        private const val MAX_BLOCK_SIZE_PER_CHANNEL = 65_536
        private const val MIN_SAMPLING_FREQUENCY = 2_822_400
        private const val MAX_SAMPLING_FREQUENCY = 45_158_400
    }

    private var extractorOutput: ExtractorOutput? = null
    private var trackOutput: TrackOutput? = null

    private var channels = 2
    private var samplingFrequency = 2822400
    private var bitsPerSample = 1 // 1 = LSB first, 8 = MSB first
    private var sampleCountPerChannel = 0L
    private var blockSizePerChannel = 4096
    private var totalBlockBytes = 8192

    private var dataStartPosition = -1L
    private var audioDataBytes = 0L
    private var lastBlockIndex = 0L
    private var lastBlockBytesPerChannel = 4096
    private var bytesReadFromData = 0L
    private var headerParsed = false

    private var blockBuffer = ByteArray(8192)

    // Beberapa blok DSF digabung per sample agar durasi tiap buffer ke decoder ~23 ms di semua rate DSD.
    private var blocksPerSample = 2
    private var sampleBuffer = ByteArray(16_384)

    override fun sniff(input: ExtractorInput): Boolean {
        val header = ByteArray(4)
        if (!input.peekFully(header, 0, 4, true)) return false
        return String(header, Charsets.US_ASCII) == "DSD "
    }

    override fun init(output: ExtractorOutput) {
        extractorOutput = output
        trackOutput = output.track(0, C.TRACK_TYPE_AUDIO)
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        if (!headerParsed) {
            parseHeaders(input)
            headerParsed = true
        }

        if (input.position < dataStartPosition) {
            input.skipFully((dataStartPosition - input.position).toInt())
        }

        val remaining = audioDataBytes - bytesReadFromData
        if (remaining <= 0L) {
            return Extractor.RESULT_END_OF_INPUT
        }

        val blocksReadSoFar = bytesReadFromData / totalBlockBytes
        val blockCount = min(blocksPerSample.toLong(), remaining / totalBlockBytes).toInt()
        if (blockCount <= 0) {
            return Extractor.RESULT_END_OF_INPUT
        }

        // Susun ulang menjadi planar gabungan: semua blok kanal 0, lalu semua blok kanal 1, dst.
        val stride = blockCount * blockSizePerChannel
        for (block in 0 until blockCount) {
            if (!input.readFully(blockBuffer, 0, totalBlockBytes, true)) {
                return Extractor.RESULT_END_OF_INPUT
            }
            for (ch in 0 until channels) {
                System.arraycopy(
                    blockBuffer, ch * blockSizePerChannel,
                    sampleBuffer, ch * stride + block * blockSizePerChannel,
                    blockSizePerChannel
                )
            }
        }

        val samplesPerBlock = blockSizePerChannel * 8L
        val timeUs = (blocksReadSoFar * samplesPerBlock * C.MICROS_PER_SECOND) / samplingFrequency

        // Blok terakhir DSF diisi padding sampai penuh. Buang padding agar tidak terdengar sebagai bunyi/klik
        // di akhir lagu (bit 0 pada DSD berarti -1, bukan senyap). Susunan planar dipertahankan.
        val containsLastBlock = blocksReadSoFar + blockCount - 1 >= lastBlockIndex
        val bytesPerChannel = if (containsLastBlock) {
            stride - (blockSizePerChannel - lastBlockBytesPerChannel)
        } else {
            stride
        }
        val sampleBytes = bytesPerChannel * channels
        if (bytesPerChannel < stride) {
            for (ch in 1 until channels) {
                System.arraycopy(sampleBuffer, ch * stride, sampleBuffer, ch * bytesPerChannel, bytesPerChannel)
            }
        }

        trackOutput?.sampleData(ParsableByteArray(sampleBuffer, sampleBytes), sampleBytes)
        trackOutput?.sampleMetadata(
            timeUs,
            C.BUFFER_FLAG_KEY_FRAME,
            sampleBytes,
            0,
            null
        )

        bytesReadFromData += blockCount.toLong() * totalBlockBytes
        return Extractor.RESULT_CONTINUE
    }

    override fun seek(position: Long, timeUs: Long) {
        if (!headerParsed || totalBlockBytes <= 0) {
            bytesReadFromData = 0L
            return
        }
        // Posisi byte dari SeekMap adalah sumber yang pasti (input sudah diposisikan di sana); perhitungan dari
        // waktu hanya cadangan bila posisi berada sebelum awal data.
        val targetBlock = if (position >= dataStartPosition) {
            (position - dataStartPosition) / totalBlockBytes
        } else {
            val samplesPerBlock = blockSizePerChannel * 8L
            val targetSample = (timeUs.coerceAtLeast(0L) * samplingFrequency) / C.MICROS_PER_SECOND
            targetSample / samplesPerBlock
        }
        bytesReadFromData = (targetBlock * totalBlockBytes).coerceIn(0L, audioDataBytes)
    }

    override fun release() {
        extractorOutput = null
        trackOutput = null
    }

    private fun malformed(message: String): Nothing =
        throw ParserException.createForMalformedContainer(message, null)

    private fun unsupported(message: String): Nothing =
        throw ParserException.createForUnsupportedContainerFeature(message)

    private fun parseHeaders(input: ExtractorInput) {
        val dsdChunk = ByteArray(28)
        input.readFully(dsdChunk, 0, 28)
        if (String(dsdChunk, 0, 4, Charsets.US_ASCII) != "DSD ") {
            malformed("Invalid DSF header")
        }
        val dsdBuf = ByteBuffer.wrap(dsdChunk, 4, 24).order(ByteOrder.LITTLE_ENDIAN)
        val dsdChunkSize = dsdBuf.long
        val totalFileSize = dsdBuf.long
        val metadataOffset = dsdBuf.long
        if (dsdChunkSize < 28L || dsdChunkSize > MAX_HEADER_CHUNK_BYTES) {
            malformed("Invalid DSF header chunk size: $dsdChunkSize")
        }
        if (dsdChunkSize > 28L) {
            input.skipFully((dsdChunkSize - 28L).toInt())
        }

        val fmtHeader = ByteArray(12)
        input.readFully(fmtHeader, 0, 12)
        if (String(fmtHeader, 0, 4, Charsets.US_ASCII) != "fmt ") {
            malformed("Missing fmt chunk in DSF")
        }
        val fmtSize = ByteBuffer.wrap(fmtHeader, 4, 8).order(ByteOrder.LITTLE_ENDIAN).long
        if (fmtSize < 52L || fmtSize > MAX_FMT_CHUNK_BYTES) {
            malformed("Invalid DSF fmt chunk size: $fmtSize")
        }
        val fmtBodySize = (fmtSize - 12L).toInt()
        val fmtBody = ByteArray(fmtBodySize)
        input.readFully(fmtBody, 0, fmtBodySize)

        val fmtBuf = ByteBuffer.wrap(fmtBody).order(ByteOrder.LITTLE_ENDIAN)
        val formatVersion = fmtBuf.int
        val formatId = fmtBuf.int
        if (formatVersion != 1 || formatId != 0) {
            unsupported("Unsupported DSF format version=$formatVersion id=$formatId")
        }
        fmtBuf.int // channelType
        val channelCount = fmtBuf.int
        val rate = fmtBuf.int
        val bits = fmtBuf.int
        val sampleCount = fmtBuf.long
        val blockSize = fmtBuf.int

        if (channelCount !in 1..MAX_CHANNELS) unsupported("Unsupported DSF channel count: $channelCount")
        if (rate < MIN_SAMPLING_FREQUENCY || rate > MAX_SAMPLING_FREQUENCY ||
            (rate % 44_100 != 0 && rate % 48_000 != 0)
        ) {
            unsupported("Unsupported DSF sampling frequency: $rate")
        }
        if (bits != 1 && bits != 8) unsupported("Unsupported DSF bits per sample: $bits")
        if (sampleCount < 0L) malformed("Invalid DSF sample count: $sampleCount")
        if (blockSize <= 0 || blockSize > MAX_BLOCK_SIZE_PER_CHANNEL || blockSize % 4 != 0) {
            unsupported("Unsupported DSF block size per channel: $blockSize")
        }

        channels = channelCount
        samplingFrequency = rate
        bitsPerSample = bits
        sampleCountPerChannel = sampleCount
        blockSizePerChannel = blockSize
        totalBlockBytes = channels * blockSizePerChannel
        if (blockBuffer.size < totalBlockBytes) {
            blockBuffer = ByteArray(totalBlockBytes)
        }

        blocksPerSample = (2 * (samplingFrequency / 2_822_400)).coerceIn(1, 16)
        val sampleCapacity = totalBlockBytes * blocksPerSample
        if (sampleBuffer.size < sampleCapacity) {
            sampleBuffer = ByteArray(sampleCapacity)
        }

        val dataHeader = ByteArray(12)
        input.readFully(dataHeader, 0, 12)
        if (String(dataHeader, 0, 4, Charsets.US_ASCII) != "data") {
            malformed("Missing data chunk in DSF")
        }
        val dataChunkSize = ByteBuffer.wrap(dataHeader, 4, 8).order(ByteOrder.LITTLE_ENDIAN).long
        if (dataChunkSize < 12L) malformed("Invalid DSF data chunk size: $dataChunkSize")

        dataStartPosition = input.position
        val declaredEnd = if (dataChunkSize - 12L <= Long.MAX_VALUE - dataStartPosition) {
            dataStartPosition + (dataChunkSize - 12L)
        } else {
            Long.MAX_VALUE
        }
        var dataEnd = if (metadataOffset in (dataStartPosition + 1)..totalFileSize) metadataOffset else declaredEnd
        val inputLength = input.length
        if (inputLength != C.LENGTH_UNSET.toLong() && inputLength > 0L) {
            dataEnd = min(dataEnd, inputLength) // file terpotong: jangan membaca melewati akhir berkas
        }

        // Hanya blok utuh yang dibaca; sisa yang tidak penuh (file terpotong) dibuang.
        var availableBytes = (dataEnd - dataStartPosition).coerceAtLeast(0L)
        availableBytes -= availableBytes % totalBlockBytes
        val capacityBlocks = availableBytes / totalBlockBytes
        if (capacityBlocks <= 0L) malformed("DSF contains no audio data")

        // sampleCount adalah jumlah sample per kanal yang sebenarnya; blok terakhir berisi padding.
        val capacityBytesPerChannel = capacityBlocks * blockSizePerChannel
        val declaredBytesPerChannel = (sampleCountPerChannel + 7L) / 8L
        val validBytesPerChannel = if (sampleCountPerChannel > 0L && declaredBytesPerChannel <= capacityBytesPerChannel) {
            declaredBytesPerChannel
        } else {
            capacityBytesPerChannel
        }
        val blocksToEmit = (validBytesPerChannel + blockSizePerChannel - 1) / blockSizePerChannel
        audioDataBytes = blocksToEmit * totalBlockBytes
        lastBlockIndex = blocksToEmit - 1
        lastBlockBytesPerChannel = (validBytesPerChannel - lastBlockIndex * blockSizePerChannel).toInt()
            .coerceIn(4, blockSizePerChannel)
        val validSamplesPerChannel = if (sampleCountPerChannel > 0L && declaredBytesPerChannel <= capacityBytesPerChannel) {
            sampleCountPerChannel
        } else {
            validBytesPerChannel * 8L
        }

        val mimeType = if (bitsPerSample == 8) {
            MIME_TYPE_DSD_MSBF_PLANAR
        } else {
            MIME_TYPE_DSD_LSBF_PLANAR
        }

        val initBytes = ByteBuffer.allocate(4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(blockSizePerChannel)
            .array()

        val format = Format.Builder()
            .setSampleMimeType(mimeType)
            .setChannelCount(channels)
            .setSampleRate(samplingFrequency)
            .setMaxInputSize(totalBlockBytes * blocksPerSample)
            .setAverageBitrate(samplingFrequency * channels)
            .setInitializationData(listOf(initBytes))
            .build()

        trackOutput?.format(format)

        val durationUs = (validSamplesPerChannel * C.MICROS_PER_SECOND) / samplingFrequency
        extractorOutput?.seekMap(
            DsfSeekMap(
                durationUs = durationUs,
                dataStart = dataStartPosition,
                totalBlockBytes = totalBlockBytes,
                blockSizePerChannel = blockSizePerChannel,
                samplingFrequency = samplingFrequency,
                audioDataBytes = audioDataBytes
            )
        )
        extractorOutput?.endTracks()
    }

    private class DsfSeekMap(
        private val durationUs: Long,
        private val dataStart: Long,
        private val totalBlockBytes: Int,
        private val blockSizePerChannel: Int,
        private val samplingFrequency: Int,
        private val audioDataBytes: Long
    ) : SeekMap {
        override fun isSeekable(): Boolean = true
        override fun getDurationUs(): Long = durationUs

        override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
            val clampedTimeUs = timeUs.coerceIn(0L, durationUs)
            val samplesPerBlock = blockSizePerChannel * 8L
            val targetSample = (clampedTimeUs * samplingFrequency) / C.MICROS_PER_SECOND
            val targetBlock = targetSample / samplesPerBlock
            val byteOffset = (targetBlock * totalBlockBytes).coerceIn(0L, audioDataBytes)
            val actualSample = (byteOffset / totalBlockBytes) * samplesPerBlock
            val actualTimeUs = (actualSample * C.MICROS_PER_SECOND) / samplingFrequency
            return SeekMap.SeekPoints(SeekPoint(actualTimeUs, dataStart + byteOffset))
        }
    }
}
