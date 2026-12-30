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
import java.io.ByteArrayOutputStream

/** WavPack PCM (bukan DSD). Satu sample = semua blok dari INITIAL sampai FINAL. */
@OptIn(UnstableApi::class)
class WavPackExtractor : Extractor {

    private companion object {
        const val MONO = 0x4
        const val INITIAL = 0x800
        const val FINAL = 0x1000
        const val DSD = 0x80000000.toInt()
        val RATES = intArrayOf(
            6000, 8000, 9600, 11025, 12000, 16000, 22050, 24000,
            32000, 44100, 48000, 64000, 88200, 96000, 192000
        )
    }

    private class Block(val header: ByteArray) {
        private val data = le(header)
        val bodySize = data.getInt(4) - 24
        val index = (data.getInt(16).toLong() and 0xFFFFFFFFL) or
            ((header[10].toLong() and 0xFF) shl 32)
        val samples = data.getInt(20)
        val flags = data.getInt(24)
        val valid = String(header, 0, 4) == "wvpk" && bodySize in 0..(1 shl 24)
    }

    private lateinit var output: ExtractorOutput
    private lateinit var track: TrackOutput
    private var sampleRate = 0
    private var channels = 0
    private var resync = false

    override fun sniff(input: ExtractorInput): Boolean {
        val head = ByteArray(32)
        input.peekFully(head, 0, 32)
        val block = Block(head)
        return block.valid && block.flags and DSD == 0
    }

    override fun init(output: ExtractorOutput) {
        this.output = output
        track = output.track(0, C.TRACK_TYPE_AUDIO)
        output.endTracks()
    }

    private fun readHeader(input: ExtractorInput) {
        input.resetPeekPosition()
        val head = ByteArray(32)
        var rate = 0
        var total = 0L
        var count = 0
        // Jumlah kanal = gabungan blok pertama (multikanal dipecah jadi beberapa blok).
        while (true) {
            input.peekFully(head, 0, 32)
            val block = Block(head)
            if (!block.valid) throw ParserException.createForMalformedContainer("Blok WavPack rusak", null)
            if (block.samples != 0) {
                if (rate == 0) {
                    rate = RATES.getOrElse((block.flags ushr 23) and 0xF) { 0 }
                    total = le(head).getInt(12).toLong() and 0xFFFFFFFFL
                    if (total != 0xFFFFFFFFL) total += (head[11].toLong() and 0xFF) shl 32
                }
                count += if (block.flags and MONO != 0) 1 else 2
                if (block.flags and FINAL != 0) break
            }
            input.advancePeekPosition(block.bodySize)
        }
        input.resetPeekPosition()
        if (rate == 0) throw ParserException.createForUnsupportedContainerFeature("Sample rate WavPack")
        sampleRate = rate
        channels = count

        track.format(
            Format.Builder()
                .setSampleMimeType("audio/x-wavpack")
                .setChannelCount(channels)
                .setSampleRate(sampleRate)
                .setMaxInputSize(1 shl 20)
                .build()
        )
        val length = input.length
        val durationUs = if (total == 0xFFFFFFFFL) C.TIME_UNSET else total * 1_000_000L / rate
        output.seekMap(
            if (durationUs <= 0 || length == C.LENGTH_UNSET.toLong()) SeekMap.Unseekable(durationUs)
            else object : SeekMap {
                override fun isSeekable() = true
                override fun getDurationUs() = durationUs
                override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
                    // Perkiraan posisi; waktu sebenarnya diambil dari header blok setelah resync.
                    val position = (length * (timeUs.toDouble() / durationUs)).toLong()
                    return SeekMap.SeekPoints(
                        SeekPoint(timeUs, position.coerceIn(0L, maxOf(0L, length - 65536)))
                    )
                }
            }
        )
    }

    /** Geser sampai header blok INITIAL berikutnya. */
    private fun findBlock(input: ExtractorInput): Boolean {
        val head = ByteArray(32)
        while (true) {
            input.resetPeekPosition()
            if (!input.peekFully(head, 0, 32, true)) return false
            val block = Block(head)
            if (block.valid && block.samples != 0 && block.flags and INITIAL != 0) {
                input.resetPeekPosition()
                return true
            }
            input.skipFully(1)
        }
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        if (sampleRate == 0) {
            if (input.position != 0L) {
                seekPosition.position = 0L
                return Extractor.RESULT_SEEK
            }
            readHeader(input)
        }
        if (resync) {
            if (!findBlock(input)) return Extractor.RESULT_END_OF_INPUT
            resync = false
        }
        val packet = ByteArrayOutputStream()
        var timeUs = 0L
        while (true) {
            val head = ByteArray(32)
            if (!input.tryRead(head)) return Extractor.RESULT_END_OF_INPUT
            val block = Block(head)
            // Tag APEv2/ID3 di akhir file bukan blok: selesai.
            if (!block.valid) return Extractor.RESULT_END_OF_INPUT
            val body = ByteArray(block.bodySize)
            if (!input.tryRead(body)) return Extractor.RESULT_END_OF_INPUT
            if (block.samples == 0) continue
            if (packet.size() == 0) timeUs = block.index * 1_000_000L / sampleRate
            packet.write(head)
            packet.write(body)
            if (block.flags and FINAL != 0) break
        }
        val bytes = packet.toByteArray()
        track.sampleData(ParsableByteArray(bytes), bytes.size)
        track.sampleMetadata(timeUs, C.BUFFER_FLAG_KEY_FRAME, bytes.size, 0, null)
        return Extractor.RESULT_CONTINUE
    }

    override fun seek(position: Long, timeUs: Long) {
        resync = position != 0L
    }

    override fun release() = Unit
}
