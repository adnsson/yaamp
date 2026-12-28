package adnsson.musicplayer.data.audio

import java.io.File
import java.io.RandomAccessFile

/**
 * Reads only the year (DATE/YEAR) tag. Everything else, including artwork and lyrics,
 * is skipped with seek instead of being loaded into memory.
 */
internal object YearTagReader {
    private val FOUR_DIGITS = Regex("\\d{4}")

    /** The year, 0 when the file has no year tag, or null when reading failed. */
    fun read(file: File): Int? = try {
        RandomAccessFile(file, "r").use { raf -> readYear(raf) }
    } catch (e: Exception) {
        android.util.Log.w("MusicPlayer.YearTag", "Failed to read year: ${file.name}", e)
        null
    }

    private fun parse(value: String?): Int =
        value?.let { FOUR_DIGITS.find(it)?.value?.toInt() } ?: 0

    private fun RandomAccessFile.bytesAt(pos: Long, size: Int): ByteArray =
        ByteArray(size).also { seek(pos); readFully(it) }

    private fun le64(b: ByteArray, i: Int): Long =
        (le32(b, i).toLong() and 0xFFFFFFFFL) or (le32(b, i + 4).toLong() shl 32)

    private fun readYear(raf: RandomAccessFile): Int {
        val len = raf.length()
        if (len < 12) return 0
        val head = raf.bytesAt(0, 12)
        return when {
            startsWith(head, "ID3") -> {
                val after = 10L + synchsafe(head, 6)
                val flac = if (after + 4 <= len && startsWith(raf.bytesAt(after, 4), "fLaC")) {
                    flac(raf, after)
                } else 0
                flac.takeIf { it > 0 } ?: id3(raf, 0L).takeIf { it > 0 } ?: id3v1(raf)
            }
            startsWith(head, "fLaC") -> flac(raf, 0L)
            startsWith(head, "OggS") -> ogg(raf)
            ascii(head, 4, 4) == "ftyp" -> mp4(raf, 0L, len, 0)
            startsWith(head, "FORM") -> chunks(raf, bigEndian = true)
            startsWith(head, "RIFF") && ascii(head, 8, 4) == "WAVE" -> chunks(raf, bigEndian = false)
            startsWith(head, "DSD ") && len >= 28 -> {
                val offset = le64(raf.bytesAt(20, 8), 0)
                if (offset > 0) id3(raf, offset) else 0
            }
            startsWith(head, "wvpk") || startsWith(head, "MAC ") ||
                startsWith(head, "MPCK") || startsWith(head, "MP+") -> ape(raf).takeIf { it > 0 } ?: id3v1(raf)
            u8(head, 0) == 0xFF && (u8(head, 1) and 0xE0) == 0xE0 -> id3v1(raf)
            else -> 0
        }
    }

    private fun id3v1(raf: RandomAccessFile): Int {
        val len = raf.length()
        if (len < 128) return 0
        val tag = raf.bytesAt(len - 128, 128)
        return if (startsWith(tag, "TAG")) parse(String(tag, 93, 4, Charsets.ISO_8859_1)) else 0
    }

    private fun id3(raf: RandomAccessFile, offset: Long): Int {
        val len = raf.length()
        if (offset < 0 || offset + 10 > len) return 0
        val header = raf.bytesAt(offset, 10)
        if (!startsWith(header, "ID3")) return 0
        val version = u8(header, 3)
        val flags = u8(header, 5)
        val size = synchsafe(header, 6)
        if (version !in 2..4 || size <= 0 || size > 64 * 1024 * 1024 || offset + 10 + size > len) return 0

        fun yearOf(body: ByteArray, bodyFlags: Int): Int = parse(
            parseId3Frames(version, bodyFlags, body).flatMap { it.entries }
                .firstOrNull { it.key == TagKeys.DATE }?.value
        )
        // Unsynchronised tags shift frame positions, so they have to be decoded as a whole.
        if (flags and 0x80 != 0) return yearOf(raf.bytesAt(offset + 10, size), flags)

        val end = offset + 10 + size
        var pos = offset + 10
        if (version >= 3 && flags and 0x40 != 0 && pos + 4 <= end) {
            val ext = raf.bytesAt(pos, 4)
            pos += if (version == 4) synchsafe(ext, 0).toLong() else be32(ext, 0).toLong() + 4
        }
        val headerSize = if (version == 2) 6 else 10
        while (pos + headerSize <= end) {
            val frame = raf.bytesAt(pos, headerSize)
            if (frame[0] == 0.toByte()) break
            val id = ascii(frame, 0, if (version == 2) 3 else 4)
            val frameSize = when (version) {
                2 -> (u8(frame, 3) shl 16) or (u8(frame, 4) shl 8) or u8(frame, 5)
                3 -> be32(frame, 4)
                else -> synchsafe(frame, 4)
            }
            if (frameSize <= 0 || pos + headerSize + frameSize > end) break
            if ((id == "TDRC" || id == "TYER" || id == "TYE") && frameSize <= 1024) {
                val year = yearOf(raf.bytesAt(pos, headerSize + frameSize), flags and 0x40.inv())
                if (year > 0) return year
            }
            pos += headerSize + frameSize
        }
        return 0
    }

    private fun flac(raf: RandomAccessFile, base: Long): Int {
        val len = raf.length()
        var pos = base + 4
        while (pos + 4 <= len) {
            val h = raf.bytesAt(pos, 4)
            val size = (u8(h, 1) shl 16) or (u8(h, 2) shl 8) or u8(h, 3)
            if (u8(h, 0) and 0x7F == 4) {
                var cursor = pos + 4
                return vorbis(
                    read = { n -> raf.bytesAt(cursor, n).also { cursor += n } },
                    skip = { n -> cursor += n }
                )
            }
            if (u8(h, 0) and 0x80 != 0) break
            pos += 4 + size
        }
        return 0
    }

    /** Walks Vorbis comments and loads only the DATE or YEAR value. DATE wins over YEAR. */
    private fun vorbis(read: (Int) -> ByteArray, skip: (Int) -> Unit): Int {
        fun number(): Int = le32(read(4), 0)
        val vendor = number()
        if (vendor < 0) return 0
        skip(vendor)
        val count = number()
        var fallback = 0
        for (i in 0 until count) {
            val size = number()
            if (size < 0) break
            val peek = read(minOf(size, 5))
            val name = String(peek, Charsets.US_ASCII).uppercase(java.util.Locale.ROOT)
            if ((name == "DATE=" || name == "YEAR=") && size <= 256) {
                val year = parse(String(read(size - 5), Charsets.UTF_8))
                if (name == "DATE=" && year > 0) return year
                if (year > 0) fallback = year
            } else {
                skip(size - peek.size)
            }
        }
        return fallback
    }

    /** Reads the second Ogg packet (the comments) as a stream that spans pages. */
    private fun ogg(raf: RandomAccessFile): Int {
        val len = raf.length()
        var pagePos = 0L
        var lacing = ByteArray(0)
        var segment = 0
        var dataPos = 0L
        var segmentLeft = 0
        var packetEnded = false

        fun nextSegment(): Boolean {
            while (segment >= lacing.size) {
                if (pagePos + 27 > len) return false
                val header = raf.bytesAt(pagePos, 27)
                if (!startsWith(header, "OggS")) return false
                lacing = raf.bytesAt(pagePos + 27, u8(header, 26))
                dataPos = pagePos + 27 + lacing.size
                pagePos = dataPos + lacing.sumOf { it.toInt() and 0xFF }
                segment = 0
            }
            segmentLeft = u8(lacing, segment++)
            packetEnded = segmentLeft < 255
            return true
        }

        fun consume(count: Int, out: ByteArray?) {
            var done = 0
            while (done < count) {
                if (segmentLeft == 0) {
                    check(!packetEnded && nextSegment()) { "Truncated Ogg packet" }
                    continue
                }
                val step = minOf(count - done, segmentLeft)
                if (out != null) {
                    raf.seek(dataPos)
                    raf.readFully(out, done, step)
                }
                dataPos += step
                segmentLeft -= step
                done += step
            }
        }

        // Skip the identification packet.
        do {
            if (!nextSegment()) return 0
            dataPos += segmentLeft
            segmentLeft = 0
        } while (!packetEnded)
        packetEnded = false

        val read: (Int) -> ByteArray = { n -> ByteArray(n).also { consume(n, it) } }
        val start = read(7)
        if (start[0] == 3.toByte() && ascii(start, 1, 6) == "vorbis") return vorbis(read) { consume(it, null) }
        if (ascii(start, 0, 7) == "OpusTag") {
            consume(1, null)
            return vorbis(read) { consume(it, null) }
        }
        return 0
    }

    private fun mp4(raf: RandomAccessFile, start: Long, end: Long, depth: Int): Int {
        val path = listOf("moov", "udta", "meta", "ilst", "\u00a9day", "data")
        var pos = start
        while (pos + 8 <= end) {
            val h = raf.bytesAt(pos, 8)
            var size = be32(h, 0).toLong() and 0xFFFFFFFFL
            var header = 8L
            if (size == 1L) {
                val wide = raf.bytesAt(pos + 8, 8)
                size = (be32(wide, 0).toLong() shl 32) or (be32(wide, 4).toLong() and 0xFFFFFFFFL)
                header = 16L
            } else if (size == 0L) {
                size = end - pos
            }
            if (size < header || pos + size > end) break
            if (String(h, 4, 4, Charsets.ISO_8859_1) == path[depth]) {
                var body = pos + header
                if (path[depth] == "data") {
                    val count = minOf(size - header - 8, 64L).toInt()
                    return if (count > 0) parse(String(raf.bytesAt(body + 8, count), Charsets.UTF_8)) else 0
                }
                // "meta" carries 4 bytes of version and flags before its children.
                if (path[depth] == "meta") body += 4
                return mp4(raf, body, pos + size, depth + 1)
            }
            pos += size
        }
        return 0
    }

    /** AIFF and WAV: an ID3 chunk wins, WAV's LIST/INFO ICRD is the fallback. */
    private fun chunks(raf: RandomAccessFile, bigEndian: Boolean): Int {
        val len = raf.length()
        var pos = 12L
        var infoYear = 0
        while (pos + 8 <= len) {
            val h = raf.bytesAt(pos, 8)
            val id = ascii(h, 0, 4)
            val size = (if (bigEndian) be32(h, 4) else le32(h, 4)).toLong() and 0xFFFFFFFFL
            if (pos + 8 + size > len) break
            if (id == "ID3 " || id == "id3 ") {
                val year = id3(raf, pos + 8)
                if (year > 0) return year
            } else if (!bigEndian && id == "LIST" && size >= 4 && ascii(raf.bytesAt(pos + 8, 4), 0, 4) == "INFO") {
                var sub = pos + 12
                while (sub + 8 <= pos + 8 + size) {
                    val s = raf.bytesAt(sub, 8)
                    val subSize = le32(s, 4).toLong() and 0xFFFFFFFFL
                    if (sub + 8 + subSize > pos + 8 + size) break
                    if (ascii(s, 0, 4) == "ICRD" && subSize in 1..64) {
                        infoYear = parse(String(raf.bytesAt(sub + 8, subSize.toInt()), Charsets.UTF_8))
                    }
                    sub += 8 + subSize + (subSize and 1L)
                }
            }
            pos += 8 + size + (size and 1L)
        }
        return infoYear
    }

    private fun ape(raf: RandomAccessFile): Int {
        val len = raf.length()
        var end = len
        if (len >= 128 && startsWith(raf.bytesAt(len - 128, 3), "TAG")) end -= 128
        if (end < 32) return 0
        val footer = raf.bytesAt(end - 32, 32)
        if (!startsWith(footer, "APETAGEX")) return 0
        val size = le32(footer, 12).toLong()
        val count = le32(footer, 16)
        if (size < 32 || size > end) return 0
        var pos = end - size
        for (i in 0 until count) {
            if (pos + 8 >= end - 32) break
            val item = raf.bytesAt(pos, minOf(8 + 256L, end - 32 - pos).toInt())
            val valueSize = le32(item, 0)
            var nul = 8
            while (nul < item.size && item[nul] != 0.toByte()) nul++
            if (valueSize < 0 || nul >= item.size) break
            val key = String(item, 8, nul - 8, Charsets.US_ASCII)
            val valuePos = pos + nul + 1
            if (valuePos + valueSize > end) break
            if ((key.equals("Year", true) || key.equals("Date", true)) && valueSize in 1..64) {
                return parse(String(raf.bytesAt(valuePos, valueSize), Charsets.UTF_8))
            }
            pos = valuePos + valueSize
        }
        return 0
    }
}
