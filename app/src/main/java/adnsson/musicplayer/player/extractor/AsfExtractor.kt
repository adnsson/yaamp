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
import java.nio.ByteBuffer

/** Kontainer ASF untuk audio WMA v1/v2/Pro/Lossless tanpa DRM. */
@OptIn(UnstableApi::class)
class AsfExtractor : Extractor {

    private companion object {
        // 8 byte pertama GUID (little-endian) sudah cukup untuk membedakan objek.
        const val HEADER = 0x11CF668E75B22630L
        const val DATA = 0x11CF668E75B22636L
        const val FILE_PROPERTIES = 0x11CFA9478CABDCA1L
        const val STREAM_PROPERTIES = 0x11CFA9B7B7DC0791L
        const val AUDIO_MEDIA = 0x11CF5B4DF8699E40L
    }

    private lateinit var output: ExtractorOutput
    private lateinit var track: TrackOutput

    private var packetSize = 0
    private var dataStart = 0L
    private var packetCount = 0L
    private var packetIndex = 0L
    private var durationUs = 0L
    private var prerollMs = 0L
    private var streamNumber = -1

    // De-interleave "audio spread"
    private var span = 1
    private var virtualPacket = 0
    private var virtualChunk = 0

    private var sample: ByteArray? = null
    private var filled = 0
    private var sampleTimeUs = 0L

    override fun sniff(input: ExtractorInput): Boolean {
        val head = ByteArray(8)
        input.peekFully(head, 0, 8)
        return le(head).getLong(0) == HEADER
    }

    override fun init(output: ExtractorOutput) {
        this.output = output
        track = output.track(0, C.TRACK_TYPE_AUDIO)
        output.endTracks()
    }

    private fun malformed(message: String): Nothing =
        throw ParserException.createForMalformedContainer(message, null)

    private fun readHeader(input: ExtractorInput) {
        val header = le(input.readBytes(30))
        val headerSize = header.getLong(16)
        if (headerSize !in 30L..(32L shl 20)) malformed("Header ASF tidak wajar")
        val objects = le(input.readBytes((headerSize - 30).toInt()))
        var format: Format? = null
        while (objects.remaining() >= 24) {
            val start = objects.position()
            val guid = objects.long
            objects.long
            val size = objects.long
            if (size < 24 || size > objects.limit() - start) break
            when (guid) {
                FILE_PROPERTIES -> {
                    val base = start + 24
                    packetCount = objects.getLong(base + 32)
                    val playDuration = objects.getLong(base + 40)
                    prerollMs = objects.getLong(base + 56)
                    packetSize = objects.getInt(base + 68)
                    durationUs = maxOf(0L, playDuration / 10 - prerollMs * 1000)
                }
                STREAM_PROPERTIES -> if (format == null) format = readStream(objects, start + 24)
            }
            objects.position((start + size).toInt())
        }
        val audio = format ?: malformed("Tidak ada stream WMA")
        if (packetSize <= 0) malformed("Ukuran paket ASF tidak ada")

        val data = le(input.readBytes(50))
        if (data.getLong(0) != DATA) malformed("Objek data ASF tidak ditemukan")
        dataStart = input.position
        data.getLong(40).let { if (it > 0) packetCount = it }
        track.format(audio)
        output.seekMap(
            if (durationUs <= 0 || packetCount <= 0) SeekMap.Unseekable(durationUs)
            else object : SeekMap {
                override fun isSeekable() = true
                override fun getDurationUs() = this@AsfExtractor.durationUs
                override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
                    val packet = packetAt(timeUs)
                    return SeekMap.SeekPoints(SeekPoint(timeUs, dataStart + packet * packetSize))
                }
            }
        )
    }

    private fun packetAt(timeUs: Long): Long =
        (packetCount * (timeUs.toDouble() / durationUs)).toLong().coerceIn(0L, packetCount - 1)

    private fun readStream(b: ByteBuffer, base: Int): Format? {
        if (b.getLong(base) != AUDIO_MEDIA) return null
        val typeLength = b.getInt(base + 40)
        val errorLength = b.getInt(base + 44)
        val number = b.getShort(base + 48).toInt() and 0x7F
        val wave = base + 54
        val mime = when (b.getShort(wave).toInt() and 0xFFFF) {
            0x160 -> "audio/x-wma1"
            0x161 -> "audio/x-wma2"
            0x162 -> "audio/x-wmapro"
            0x163 -> "audio/x-wmalossless"
            else -> return null
        }
        val channels = b.getShort(wave + 2).toInt()
        val rate = b.getInt(wave + 4)
        val bitRate = b.getInt(wave + 8) * 8
        val blockAlign = b.getShort(wave + 12).toInt() and 0xFFFF
        val bits = b.getShort(wave + 14).toInt()
        val extra = ByteArray(b.getShort(wave + 16).toInt() and 0xFFFF)
        for (i in extra.indices) extra[i] = b.get(wave + 18 + i)
        if (errorLength >= 5) {
            val error = wave + typeLength
            span = b.get(error).toInt() and 0xFF
            virtualPacket = b.getShort(error + 1).toInt() and 0xFFFF
            virtualChunk = b.getShort(error + 3).toInt() and 0xFFFF
        }
        streamNumber = number
        return Format.Builder()
            .setSampleMimeType(mime)
            .setChannelCount(channels)
            .setSampleRate(rate)
            .setAverageBitrate(bitRate)
            .setMaxInputSize(1 shl 20)
            .setInitializationData(
                listOf(codecData(channels, bits, rate, blockAlign, bitRate, extra))
            )
            .build()
    }

    /** Field panjang variabel ASF: tipe 0..3 = 0, 1, 2, atau 4 byte. */
    private fun ByteBuffer.field(type: Int): Int = when (type and 3) {
        1 -> get().toInt() and 0xFF
        2 -> short.toInt() and 0xFFFF
        3 -> int
        else -> 0
    }

    private fun parsePacket(packet: ByteArray) {
        val b = le(packet)
        var flags = b.field(1)
        if (flags and 0x80 != 0) {
            b.position(b.position() + (flags and 0x0F))
            flags = b.field(1)
        }
        val property = b.field(1)
        val packetLength = b.field(flags shr 5)
        b.field(flags shr 1) // sequence
        var padding = b.field(flags shr 3)
        if (flags shr 5 and 3 != 0 && packetLength < packetSize) padding += packetSize - packetLength
        b.int // send time
        b.short // duration
        val multiple = flags and 1 != 0
        val payloadFlags = if (multiple) b.field(1) else 1

        repeat(payloadFlags and 0x3F) {
            val number = b.field(1) and 0x7F
            b.field(property shr 4) // nomor media object
            var offset = b.field(property shr 2)
            val replicated = b.field(property)
            var objectSize = 0
            var timeMs = 0L
            var delta = 0
            if (replicated == 1) {
                timeMs = offset.toLong() and 0xFFFFFFFFL
                delta = b.field(1)
            } else if (replicated >= 8) {
                val start = b.position()
                objectSize = b.int
                timeMs = b.int.toLong() and 0xFFFFFFFFL
                b.position(start + replicated)
            } else {
                b.position(b.position() + replicated)
            }
            val length = if (multiple) b.field(payloadFlags shr 6)
            else packet.size - b.position() - padding
            if (length < 0 || length > b.remaining()) malformed("Payload ASF rusak")
            val end = b.position() + length

            if (number == streamNumber) {
                if (replicated == 1) {
                    // Beberapa media object kecil digabung dalam satu payload.
                    while (b.position() < end) {
                        val size = b.field(1)
                        if (size > end - b.position()) break
                        sample = packet.copyOfRange(b.position(), b.position() + size)
                        filled = size
                        sampleTimeUs = timeUs(timeMs)
                        emit()
                        timeMs += delta
                        b.position(b.position() + size)
                    }
                } else {
                    if (offset == 0 && objectSize in 1..(1 shl 20)) {
                        sample = ByteArray(objectSize)
                        filled = 0
                        sampleTimeUs = timeUs(timeMs)
                    }
                    val target = sample
                    // Potongan tanpa awal (setelah seek) dibuang.
                    if (target != null && offset == filled && offset + length <= target.size) {
                        System.arraycopy(packet, b.position(), target, offset, length)
                        filled += length
                        if (filled == target.size) emit()
                    }
                }
            }
            b.position(end)
        }
    }

    private fun timeUs(timeMs: Long): Long = maxOf(0L, timeMs - prerollMs) * 1000

    private fun emit() {
        var data = sample ?: return
        sample = null
        if (span > 1 && virtualChunk > 0 && data.size == virtualPacket * span) {
            val scrambled = data
            data = ByteArray(scrambled.size)
            val perPacket = virtualPacket / virtualChunk
            for (i in 0 until scrambled.size / virtualChunk) {
                val source = i / span + (i % span) * perPacket
                System.arraycopy(scrambled, source * virtualChunk, data, i * virtualChunk, virtualChunk)
            }
        }
        track.sampleData(ParsableByteArray(data), data.size)
        track.sampleMetadata(sampleTimeUs, C.BUFFER_FLAG_KEY_FRAME, data.size, 0, null)
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        if (dataStart == 0L) {
            if (input.position != 0L) {
                seekPosition.position = 0L
                return Extractor.RESULT_SEEK
            }
            readHeader(input)
        }
        if (packetCount > 0 && packetIndex >= packetCount) return Extractor.RESULT_END_OF_INPUT
        val packet = ByteArray(packetSize)
        if (!input.tryRead(packet)) return Extractor.RESULT_END_OF_INPUT
        parsePacket(packet)
        packetIndex++
        return Extractor.RESULT_CONTINUE
    }

    override fun seek(position: Long, timeUs: Long) {
        sample = null
        filled = 0
        packetIndex = if (dataStart == 0L || position < dataStart) 0 else (position - dataStart) / packetSize
    }

    override fun release() = Unit
}
