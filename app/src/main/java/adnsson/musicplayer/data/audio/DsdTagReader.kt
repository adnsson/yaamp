package adnsson.musicplayer.data.audio

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

data class DsdMetadata(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val durationMs: Long = 0L,
    val sampleRate: Int = 0,
    val channelCount: Int = 2,
    val bitsPerSample: Int = 1,
    val artworkBytes: ByteArray? = null,
    val artworkMimeType: String? = null
)

object DsdTagReader {

    private const val MAX_TAG_BYTES = 16 * 1024 * 1024 // 16 MB cap for embedded cover art

    fun readFromPath(path: String): DsdMetadata? {
        val file = File(path)
        if (!file.exists() || !file.canRead()) return null
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val ext = file.extension.lowercase()
                when (ext) {
                    "dsf" -> parseDsf(raf)
                    "dff" -> parseDff(raf)
                    else -> {
                        val magic = ByteArray(4)
                        if (raf.read(magic) < 4) return@use null
                        raf.seek(0L)
                        when (String(magic, Charsets.US_ASCII)) {
                            "DSD " -> parseDsf(raf)
                            "FRM8" -> parseDff(raf)
                            else -> null
                        }
                    }
                }
            }
        }.getOrNull()
    }

    fun readFromUri(context: Context, uri: Uri): DsdMetadata? {
        if (uri.scheme == "file") {
            return uri.path?.let { readFromPath(it) }
        }
        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val dup = android.os.ParcelFileDescriptor.dup(pfd.fileDescriptor)
                dup.use {
                    RandomAccessFile("/proc/self/fd/${it.fd}", "r").use { raf ->
                        val magic = ByteArray(4)
                        if (raf.read(magic) < 4) return@use null
                        raf.seek(0L)
                        when (String(magic, Charsets.US_ASCII)) {
                            "DSD " -> parseDsf(raf)
                            "FRM8" -> parseDff(raf)
                            else -> null
                        }
                    }
                }
            }
        }.getOrNull()
    }

    private fun parseDsf(raf: RandomAccessFile): DsdMetadata? {
        val fileLength = raf.length()
        if (fileLength < 80L) return null

        val header = ByteArray(80)
        raf.seek(0L)
        raf.readFully(header)

        if (String(header, 0, 4, Charsets.US_ASCII) != "DSD ") return null
        if (String(header, 28, 4, Charsets.US_ASCII) != "fmt ") return null

        val buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val totalFileSize = buf.getLong(12).takeIf { it > 0L } ?: fileLength
        val metadataOffset = buf.getLong(20)
        val channelCount = buf.getInt(52).coerceAtLeast(1)
        val sampleRate = buf.getInt(56).coerceAtLeast(0)
        val bitsPerSample = buf.getInt(60).coerceAtLeast(1)
        val sampleCount = buf.getLong(64).coerceAtLeast(0L)

        val durationMs = if (sampleRate > 0 && sampleCount > 0L) {
            (sampleCount * 1000L) / sampleRate
        } else {
            0L
        }

        val base = DsdMetadata(
            durationMs = durationMs,
            sampleRate = sampleRate,
            channelCount = channelCount,
            bitsPerSample = bitsPerSample
        )

        if (metadataOffset <= 0L || metadataOffset + 10L > totalFileSize) {
            return base
        }

        raf.seek(metadataOffset)
        val id3Tag = readId3v2AtCurrentPos(raf, totalFileSize - metadataOffset)
        return id3Tag?.copy(
            durationMs = durationMs,
            sampleRate = sampleRate,
            channelCount = channelCount,
            bitsPerSample = bitsPerSample
        ) ?: base
    }

    private fun parseDff(raf: RandomAccessFile): DsdMetadata? {
        val fileLength = raf.length()
        if (fileLength < 16L) return null

        val rootHeader = ByteArray(16)
        raf.seek(0L)
        raf.readFully(rootHeader)

        if (String(rootHeader, 0, 4, Charsets.US_ASCII) != "FRM8") return null
        if (String(rootHeader, 12, 4, Charsets.US_ASCII) != "DSD ") return null

        var sampleRate = 0
        var channelCount = 2
        var dsdDataBytes = 0L
        var dffTitle: String? = null
        var dffArtist: String? = null
        var id3Meta: DsdMetadata? = null

        var pos = 16L
        val chunkHdr = ByteArray(12)

        while (pos + 12L <= fileLength) {
            raf.seek(pos)
            if (raf.read(chunkHdr) < 12) break

            val chunkId = String(chunkHdr, 0, 4, Charsets.US_ASCII)
            val chunkSize = ByteBuffer.wrap(chunkHdr, 4, 8).order(ByteOrder.BIG_ENDIAN).long
            if (chunkSize < 0L || pos + 12L + chunkSize > fileLength) break

            val payloadStart = pos + 12L
            when (chunkId) {
                "PROP" -> {
                    if (chunkSize >= 4L) {
                        val propType = ByteArray(4)
                        raf.readFully(propType)
                        if (String(propType, Charsets.US_ASCII) == "SND ") {
                            var subPos = payloadStart + 4L
                            val subEnd = payloadStart + chunkSize
                            while (subPos + 12L <= subEnd) {
                                raf.seek(subPos)
                                if (raf.read(chunkHdr) < 12) break
                                val subId = String(chunkHdr, 0, 4, Charsets.US_ASCII)
                                val subSize = ByteBuffer.wrap(chunkHdr, 4, 8)
                                    .order(ByteOrder.BIG_ENDIAN).long
                                if (subSize < 0L || subPos + 12L + subSize > subEnd) break

                                if (subId == "FS  " && subSize >= 4L) {
                                    val b = ByteArray(4)
                                    raf.readFully(b)
                                    sampleRate = ByteBuffer.wrap(b).order(ByteOrder.BIG_ENDIAN).int
                                } else if (subId == "CHNL" && subSize >= 2L) {
                                    val b = ByteArray(2)
                                    raf.readFully(b)
                                    channelCount = ByteBuffer.wrap(b).order(ByteOrder.BIG_ENDIAN).short.toInt() and 0xFFFF
                                }
                                subPos += 12L + subSize + (subSize and 1L)
                            }
                        }
                    }
                }
                "DSD " -> {
                    dsdDataBytes = chunkSize
                }
                "DIIN" -> {
                    var subPos = payloadStart
                    val subEnd = payloadStart + chunkSize
                    while (subPos + 12L <= subEnd) {
                        raf.seek(subPos)
                        if (raf.read(chunkHdr) < 12) break
                        val subId = String(chunkHdr, 0, 4, Charsets.US_ASCII)
                        val subSize = ByteBuffer.wrap(chunkHdr, 4, 8)
                            .order(ByteOrder.BIG_ENDIAN).long
                        if (subSize < 0L || subPos + 12L + subSize > subEnd) break

                        if ((subId == "DITI" || subId == "DIAR") && subSize >= 4L) {
                            val lenBytes = ByteArray(4)
                            raf.readFully(lenBytes)
                            val txtLen = ByteBuffer.wrap(lenBytes).order(ByteOrder.BIG_ENDIAN).int
                            if (txtLen > 0 && txtLen <= (subSize - 4L).toInt()) {
                                val txtBuf = ByteArray(txtLen)
                                raf.readFully(txtBuf)
                                val text = String(txtBuf, Charsets.UTF_8).trim('\u0000', ' ')
                                if (subId == "DITI" && text.isNotEmpty()) dffTitle = text
                                if (subId == "DIAR" && text.isNotEmpty()) dffArtist = text
                            }
                        }
                        subPos += 12L + subSize + (subSize and 1L)
                    }
                }
                "ID3 " -> {
                    raf.seek(payloadStart)
                    id3Meta = readId3v2AtCurrentPos(raf, chunkSize)
                }
            }

            pos += 12L + chunkSize + (chunkSize and 1L)
        }

        val durationMs = if (sampleRate > 0 && channelCount > 0 && dsdDataBytes > 0L) {
            (dsdDataBytes * 8L * 1000L) / (channelCount.toLong() * sampleRate.toLong())
        } else {
            0L
        }

        return (id3Meta ?: DsdMetadata()).let { base ->
            base.copy(
                title = base.title ?: dffTitle,
                artist = base.artist ?: dffArtist,
                durationMs = durationMs,
                sampleRate = sampleRate,
                channelCount = channelCount,
                bitsPerSample = 1
            )
        }
    }

    private fun readId3v2AtCurrentPos(raf: RandomAccessFile, maxAvailable: Long): DsdMetadata? {
        if (maxAvailable < 10L) return null
        val hdr = ByteArray(10)
        if (raf.read(hdr) < 10) return null

        if (hdr[0] != 0x49.toByte() || hdr[1] != 0x44.toByte() || hdr[2] != 0x33.toByte()) {
            return null
        }

        val majorVersion = hdr[3].toInt() and 0xFF
        if (majorVersion !in 2..4) return null

        val flags = hdr[5].toInt() and 0xFF
        val unsync = (flags and 0x80) != 0
        val hasExtendedHeader = (flags and 0x40) != 0

        val tagSize = readSyncsafeInt(hdr, 6)
        if (tagSize <= 0) return null

        val readLen = minOf(tagSize.toLong(), maxAvailable - 10L, MAX_TAG_BYTES.toLong()).toInt()
        if (readLen <= 0) return null

        var body = ByteArray(readLen)
        raf.readFully(body)

        if (unsync && majorVersion == 3) {
            body = removeUnsynchronisation(body)
        }

        var offset = 0
        if (hasExtendedHeader && body.size >= 4) {
            offset = if (majorVersion == 4) {
                readSyncsafeInt(body, 0).coerceAtLeast(4)
            } else {
                (4 + readBigEndianInt(body, 0)).coerceAtLeast(4)
            }
        }

        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var albumArtist: String? = null
        var year: Int? = null
        var trackNumber: Int? = null
        var artworkBytes: ByteArray? = null
        var artworkMime: String? = null
        var hasFrontCover = false

        val frameHeaderLen = if (majorVersion == 2) 6 else 10

        while (offset + frameHeaderLen <= body.size) {
            if (body[offset] == 0.toByte()) break

            val frameId: String
            val frameSize: Int
            val frameUnsync: Boolean

            if (majorVersion == 2) {
                frameId = String(body, offset, 3, Charsets.US_ASCII)
                frameSize = ((body[offset + 3].toInt() and 0xFF) shl 16) or
                    ((body[offset + 4].toInt() and 0xFF) shl 8) or
                    (body[offset + 5].toInt() and 0xFF)
                frameUnsync = false
            } else {
                frameId = String(body, offset, 4, Charsets.US_ASCII)
                val rawSyncsafe = readSyncsafeInt(body, offset + 4)
                val rawBe = readBigEndianInt(body, offset + 4)
                frameSize = if (majorVersion == 4) {
                    val nextSyncPos = offset + 10 + rawSyncsafe
                    if (rawSyncsafe == rawBe ||
                        nextSyncPos == body.size ||
                        (nextSyncPos + 4 <= body.size && isLikelyFrameId(body, nextSyncPos))
                    ) {
                        rawSyncsafe
                    } else {
                        rawBe
                    }
                } else {
                    rawBe
                }
                val frameFlags = ((body[offset + 8].toInt() and 0xFF) shl 8) or
                    (body[offset + 9].toInt() and 0xFF)
                frameUnsync = (majorVersion == 4) && ((frameFlags and 0x0002) != 0)
            }

            if (frameSize <= 0 || offset + frameHeaderLen + frameSize > body.size) break

            var payload = body.copyOfRange(offset + frameHeaderLen, offset + frameHeaderLen + frameSize)
            if (frameUnsync) {
                payload = removeUnsynchronisation(payload)
            }

            when (frameId) {
                "TIT2", "TT2" -> title = decodeTextFrame(payload) ?: title
                "TPE1", "TP1" -> artist = decodeTextFrame(payload) ?: artist
                "TALB", "TAL" -> album = decodeTextFrame(payload) ?: album
                "TPE2", "TP2" -> albumArtist = decodeTextFrame(payload) ?: albumArtist
                "TDRC", "TYER", "TYE" -> {
                    val rawYear = decodeTextFrame(payload)
                    year = rawYear?.take(4)?.toIntOrNull() ?: year
                }
                "TRCK", "TRK" -> {
                    val rawTrack = decodeTextFrame(payload)
                    trackNumber = rawTrack?.substringBefore('/')?.trim()?.toIntOrNull() ?: trackNumber
                }
                "APIC" -> {
                    val parsed = decodeApicFrame(payload)
                    if (parsed != null && (!hasFrontCover || parsed.picType == 3)) {
                        artworkBytes = parsed.data
                        artworkMime = parsed.mime
                        if (parsed.picType == 3) hasFrontCover = true
                    }
                }
                "PIC" -> {
                    val parsed = decodePicV22Frame(payload)
                    if (parsed != null && (!hasFrontCover || parsed.picType == 3)) {
                        artworkBytes = parsed.data
                        artworkMime = parsed.mime
                        if (parsed.picType == 3) hasFrontCover = true
                    }
                }
            }

            offset += frameHeaderLen + frameSize
        }

        return DsdMetadata(
            title = title,
            artist = artist,
            album = album,
            albumArtist = albumArtist,
            year = year,
            trackNumber = trackNumber,
            artworkBytes = artworkBytes,
            artworkMimeType = artworkMime
        )
    }

    private fun decodeTextFrame(payload: ByteArray): String? {
        if (payload.size <= 1) return null
        val encoding = payload[0].toInt() and 0xFF
        val charset = encodingToCharset(encoding)
        val raw = String(payload, 1, payload.size - 1, charset)
        val cleaned = raw.substringBefore('\u0000').trim()
        return cleaned.ifEmpty { null }
    }

    private data class ParsedPicture(val mime: String, val picType: Int, val data: ByteArray)

    private fun decodeApicFrame(payload: ByteArray): ParsedPicture? {
        if (payload.size < 6) return null
        val encoding = payload[0].toInt() and 0xFF
        var idx = 1
        while (idx < payload.size && payload[idx] != 0.toByte()) idx++
        if (idx + 2 >= payload.size) return null

        val mime = String(payload, 1, idx - 1, Charsets.ISO_8859_1)
            .ifBlank { "image/jpeg" }
        idx++ // skip null terminator

        val picType = payload[idx].toInt() and 0xFF
        idx++

        // Skip null-terminated description (2-byte null for UTF-16, 1-byte for ISO-8859-1/UTF-8)
        if (encoding == 1 || encoding == 2) {
            while (idx + 1 < payload.size && !(payload[idx] == 0.toByte() && payload[idx + 1] == 0.toByte())) {
                idx += 2
            }
            idx += 2
        } else {
            while (idx < payload.size && payload[idx] != 0.toByte()) {
                idx++
            }
            idx += 1
        }

        if (idx >= payload.size) return null
        return ParsedPicture(mime, picType, payload.copyOfRange(idx, payload.size))
    }

    private fun decodePicV22Frame(payload: ByteArray): ParsedPicture? {
        if (payload.size < 7) return null
        val encoding = payload[0].toInt() and 0xFF
        val fmt = String(payload, 1, 3, Charsets.ISO_8859_1).uppercase()
        val mime = if (fmt == "PNG") "image/png" else "image/jpeg"
        val picType = payload[4].toInt() and 0xFF
        var idx = 5
        if (encoding == 1 || encoding == 2) {
            while (idx + 1 < payload.size && !(payload[idx] == 0.toByte() && payload[idx + 1] == 0.toByte())) {
                idx += 2
            }
            idx += 2
        } else {
            while (idx < payload.size && payload[idx] != 0.toByte()) {
                idx++
            }
            idx += 1
        }
        if (idx >= payload.size) return null
        return ParsedPicture(mime, picType, payload.copyOfRange(idx, payload.size))
    }

    private fun encodingToCharset(encoding: Int): Charset = when (encoding) {
        1 -> Charsets.UTF_16
        2 -> Charsets.UTF_16BE
        3 -> Charsets.UTF_8
        else -> Charsets.ISO_8859_1
    }

    private fun readSyncsafeInt(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0x7F) shl 21) or
            ((b[off + 1].toInt() and 0x7F) shl 14) or
            ((b[off + 2].toInt() and 0x7F) shl 7) or
            (b[off + 3].toInt() and 0x7F)

    private fun readBigEndianInt(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or
            ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or
            (b[off + 3].toInt() and 0xFF)

    private fun isLikelyFrameId(b: ByteArray, off: Int): Boolean {
        if (b[off] == 0.toByte()) return true
        for (i in 0 until 4) {
            val c = b[off + i].toInt() and 0xFF
            val isUpper = c in 0x41..0x5A
            val isDigit = c in 0x30..0x39
            if (!isUpper && !isDigit) return false
        }
        return true
    }

    private fun removeUnsynchronisation(data: ByteArray): ByteArray {
        val out = ByteArray(data.size)
        var j = 0
        var i = 0
        while (i < data.size) {
            out[j++] = data[i]
            if (data[i] == 0xFF.toByte() && i + 1 < data.size && data[i + 1] == 0x00.toByte()) {
                i += 2
            } else {
                i++
            }
        }
        return out.copyOf(j)
    }
}
