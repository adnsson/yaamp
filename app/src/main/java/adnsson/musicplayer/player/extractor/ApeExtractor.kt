package adnsson.musicplayer.player.extractor

import androidx.annotation.OptIn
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

/** Monkey's Audio versi 3.98 ke atas. Satu sample = satu frame APE (format paket FFmpeg). */
@OptIn(UnstableApi::class)
class ApeExtractor : Extractor {

    private class Frame(val position: Long, val size: Int, val blocks: Int, val skip: Int, val timeUs: Long)

    private lateinit var output: ExtractorOutput
    private lateinit var track: TrackOutput
    private var frames: List<Frame> = emptyList()
    private var index = 0

    override fun sniff(input: ExtractorInput): Boolean {
        val head = ByteArray(10)
        input.peekFully(head, 0, 10)
        if (String(head, 0, 3) == "ID3") {
            val size = (6..9).fold(0) { acc, i -> (acc shl 7) or (head[i].toInt() and 0x7F) }
            input.advancePeekPosition(size)
            input.peekFully(head, 0, 6)
        }
        return String(head, 0, 4) == "MAC " && le(head).getShort(4) >= 3980
    }

    override fun init(output: ExtractorOutput) {
        this.output = output
        track = output.track(0, C.TRACK_TYPE_AUDIO)
        output.endTracks()
    }

    private fun readHeader(input: ExtractorInput) {
        var start = input.position
        var head = input.readBytes(10)
        if (String(head, 0, 3) == "ID3") {
            val size = (6..9).fold(0) { acc, i -> (acc shl 7) or (head[i].toInt() and 0x7F) }
            input.skipFully(size)
            start = input.position
            head = input.readBytes(10)
        }
        val descriptor = le(head + input.readBytes(42))
        val version = descriptor.getShort(4).toInt()
        val descriptorLength = descriptor.getInt(8)
        val headerLength = descriptor.getInt(12)
        val seekTableLength = descriptor.getInt(16)
        val wavHeaderLength = descriptor.getInt(20)
        val wavTailLength = descriptor.getInt(32)
        input.skipFully(descriptorLength - 52)

        val header = le(input.readBytes(24))
        val compression = header.getShort(0)
        val flags = header.getShort(2)
        val blocksPerFrame = header.getInt(4)
        val finalBlocks = header.getInt(8)
        val totalFrames = header.getInt(12)
        val bits = header.getShort(16).toInt()
        val channels = header.getShort(18).toInt()
        val sampleRate = header.getInt(20)
        if (totalFrames <= 0 || sampleRate <= 0 || seekTableLength / 4 < totalFrames) {
            throw ParserException.createForMalformedContainer("Header APE rusak", null)
        }
        input.skipFully(headerLength - 24)
        val table = le(input.readBytes(seekTableLength))

        val first = start + descriptorLength + headerLength + seekTableLength + wavHeaderLength
        val positions = LongArray(totalFrames) { i ->
            if (i == 0) first else start + (table.getInt(i * 4).toLong() and 0xFFFFFFFFL)
        }
        frames = List(totalFrames) { i ->
            val last = i == totalFrames - 1
            var size = if (!last) {
                positions[i + 1] - positions[i]
            } else {
                val rest = input.length - positions[i] - wavTailLength
                if (input.length != C.LENGTH_UNSET.toLong() && rest > 3) rest and 3L.inv()
                else finalBlocks * 8L
            }
            val skip = ((positions[i] - first) and 3L).toInt()
            size = (size + skip + 3) and 3L.inv()
            Frame(
                positions[i] - skip, size.toInt(),
                if (last) finalBlocks else blocksPerFrame, skip,
                i.toLong() * blocksPerFrame * 1_000_000L / sampleRate
            )
        }
        val durationUs =
            ((totalFrames - 1L) * blocksPerFrame + finalBlocks) * 1_000_000L / sampleRate

        val extra = le(ByteArray(6)).putShort(version.toShort()).putShort(compression).putShort(flags)
        track.format(
            Format.Builder()
                .setSampleMimeType("audio/x-ape")
                .setChannelCount(channels)
                .setSampleRate(sampleRate)
                .setMaxInputSize(frames.maxOf { it.size } + 8)
                .setInitializationData(
                    listOf(codecData(channels, bits, sampleRate, 0, 0, extra.array()))
                )
                .build()
        )
        output.seekMap(object : SeekMap {
            override fun isSeekable() = true
            override fun getDurationUs() = durationUs
            override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
                val frame = frames[frameAt(timeUs)]
                return SeekMap.SeekPoints(SeekPoint(frame.timeUs, frame.position))
            }
        })
    }

    private fun frameAt(timeUs: Long): Int = frames.indexOfLast { it.timeUs <= timeUs }.coerceAtLeast(0)

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        if (frames.isEmpty()) {
            if (input.position != 0L) {
                seekPosition.position = 0L
                return Extractor.RESULT_SEEK
            }
            readHeader(input)
        }
        val frame = frames.getOrNull(index) ?: return Extractor.RESULT_END_OF_INPUT
        // Frame boleh tumpang tindih 1-3 byte dengan frame sebelumnya.
        val gap = frame.position - input.position
        if (gap < 0 || gap > 65536) {
            seekPosition.position = frame.position
            return Extractor.RESULT_SEEK
        }
        input.skipFully(gap.toInt())

        val packet = ByteArray(frame.size + 8)
        le(packet).putInt(frame.blocks).putInt(frame.skip)
        val available = if (input.length == C.LENGTH_UNSET.toLong()) frame.size.toLong()
        else minOf(frame.size.toLong(), input.length - input.position)
        input.readFully(packet, 8, available.toInt())

        track.sampleData(ParsableByteArray(packet), packet.size)
        track.sampleMetadata(frame.timeUs, C.BUFFER_FLAG_KEY_FRAME, packet.size, 0, null)
        index++
        return Extractor.RESULT_CONTINUE
    }

    override fun seek(position: Long, timeUs: Long) {
        index = if (frames.isEmpty()) 0 else frameAt(timeUs)
    }

    override fun release() = Unit
}
