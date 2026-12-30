package adnsson.musicplayer.data.audio

import android.content.ContentUris
import android.content.Context
import android.media.AudioFormat
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.util.Locale
import kotlin.math.abs

internal data class ParsedAudioHeader(
    val bitDepthLabel: String,
    val sampleRateKhzLabel: String,
    val durationMs: Long,
    val bitrate: Int = 0
)

private data class DsfTagMetadata(
    val title: String? = null,
    val artist: String? = null,
    val albumArtist: String? = null,
    val album: String? = null,
    val trackNumber: Int = 0,
    val discNumber: Int = 0,
    val composer: String? = null,
    val genre: String? = null,
    val year: Int = 0,
    val artworkBytes: ByteArray? = null,
    val artworkMimeType: String? = null
)

internal class AudioHeaderInspector(private val context: Context) {

    fun resolveFormatLabel(ext: String, mime: String): String {
        val cleanExt = ext.uppercase(Locale.ROOT)
        return when {
            cleanExt == "AIF" -> "AIFF"
            cleanExt.isNotBlank() -> cleanExt
            mime.contains("aiff") -> "AIFF"
            mime.contains("dsf") || mime.contains("dsd") -> "DSF"
            mime.contains("ape") -> "APE"
            mime.contains("opus") -> "OPUS"
            mime.contains("flac") -> "FLAC"
            mime.contains("mp4") || mime.contains("m4a") -> "M4A"
            mime.contains("aac") -> "AAC"
            else -> "AUDIO"
        }
    }

    fun probeDurationFromHeader(file: File): Long {
        if (!file.exists() || !file.canRead()) return 0L
        return when (file.extension.lowercase(Locale.ROOT)) {
            "aiff", "aif" -> parseAiffHeaderInfo(file)?.durationMs ?: 0L
            "dsf" -> parseDsfHeaderInfo(file)?.durationMs ?: 0L
            in SELF_PARSED_EXTENSIONS -> selfParsedDurationMs(file)
            else -> 0L
        }
    }

    fun parseAiffHeaderInfo(file: File): ParsedAudioHeader? {
        return try {
            RandomAccessFile(file, "r").use { raf ->
                if (raf.length() < 38L) return null
                val formHeader = ByteArray(12)
                raf.readFully(formHeader)
                val formId = String(formHeader, 0, 4, Charsets.US_ASCII)
                val formType = String(formHeader, 8, 4, Charsets.US_ASCII)
                if (formId != "FORM" || (formType != "AIFF" && formType != "AIFC")) return null

                val chunkHeader = ByteArray(8)
                while (raf.filePointer + 8 <= raf.length()) {
                    raf.readFully(chunkHeader)
                    val chunkId = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                    val chunkSize = ByteBuffer.wrap(chunkHeader, 4, 4)
                        .order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xFFFFFFFFL
                    if (chunkId == "COMM" && chunkSize >= 18L && raf.filePointer + 18 <= raf.length()) {
                        val comm = ByteArray(18)
                        raf.readFully(comm)
                        val buf = ByteBuffer.wrap(comm).order(ByteOrder.BIG_ENDIAN)
                        val channels = buf.short.toInt() and 0xFFFF
                        val numSampleFrames = buf.int.toLong() and 0xFFFFFFFFL
                        val bitsPerSample = buf.short.toInt() and 0xFFFF
                        val exp = buf.short.toInt() and 0xFFFF
                        val mantissa = buf.long

                        val sign = if ((exp and 0x8000) != 0) -1.0 else 1.0
                        val exponent = exp and 0x7FFF
                        val sampleRateHz = if (exponent == 0 && mantissa == 0L) 44100 else {
                            val unsignedMantissa = (mantissa ushr 1).toDouble() * 2.0 + (mantissa and 1L).toDouble()
                            (sign * Math.scalb(unsignedMantissa, exponent - 16383 - 63)).toInt().coerceAtLeast(8000)
                        }

                        val durationMs = if (numSampleFrames > 0L) {
                            (numSampleFrames * 1000L) / sampleRateHz
                        } else 0L
                        val khz = String.format(Locale.US, "%.1f kHz", sampleRateHz / 1000.0)
                        val bitrate = sampleRateHz * channels * bitsPerSample
                        return ParsedAudioHeader("${bitsPerSample}-bit", khz, durationMs, bitrate)
                    } else {
                        val skip = chunkSize + (chunkSize and 1L)
                        if (raf.filePointer + skip > raf.length()) break
                        raf.skipBytes(skip.toInt())
                    }
                }
                null
            }
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.AudioHeaderInspector", "Handled exception", e)
            null
        }
    }

    fun parseDsfHeaderInfo(file: File): ParsedAudioHeader? {
        return try {
            RandomAccessFile(file, "r").use { raf ->
                if (raf.length() < 80L) return null
                val header = ByteArray(80)
                raf.readFully(header)
                if (String(header, 0, 4, Charsets.US_ASCII) != "DSD ") return null
                if (String(header, 28, 4, Charsets.US_ASCII) != "fmt ") return null

                val buf = ByteBuffer.wrap(header, 40, 40).order(ByteOrder.LITTLE_ENDIAN)
                buf.int // formatVersion
                buf.int // formatId
                buf.int // channelType
                val channelNum = buf.int.coerceAtLeast(1)
                val samplingFreq = buf.int.coerceAtLeast(2822400)
                buf.int // bitsPerSample
                val sampleCount = buf.long

                val dsdMultiplier = samplingFreq / 44100
                val dsdLabel = if (dsdMultiplier >= 64) "1-bit (DSD$dsdMultiplier)" else "1-bit DSD"
                val khz = String.format(Locale.US, "%.1f kHz", samplingFreq / 1000.0)
                val durationMs = if (sampleCount > 0L) (sampleCount * 1000L) / samplingFreq else 0L
                val bitrate = samplingFreq * channelNum
                ParsedAudioHeader(dsdLabel, khz, durationMs, bitrate)
            }
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.AudioHeaderInspector", "Handled exception", e)
            null
        }
    }

    private fun parseDsfId3v2Metadata(file: File): DsfTagMetadata? {
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val fileLength = raf.length()
                if (fileLength < 38L) return null

                val dsdHeader = ByteArray(28)
                raf.readFully(dsdHeader)
                if (String(dsdHeader, 0, 4, Charsets.US_ASCII) != "DSD ") return null

                val dsdBuf = ByteBuffer.wrap(dsdHeader, 4, 24).order(ByteOrder.LITTLE_ENDIAN)
                dsdBuf.long // dsdChunkSize
                val totalFileSize = dsdBuf.long.takeIf { it > 0L } ?: fileLength
                val metadataOffset = dsdBuf.long
                if (metadataOffset <= 28L || metadataOffset + 10L > fileLength || metadataOffset >= totalFileSize) {
                    return null
                }

                raf.seek(metadataOffset)
                val id3Header = ByteArray(10)
                raf.readFully(id3Header)
                if (String(id3Header, 0, 3, Charsets.US_ASCII) != "ID3") return null

                val majorVersion = id3Header[3].toInt() and 0xFF
                if (majorVersion !in 2..4) return null
                val flags = id3Header[5].toInt() and 0xFF
                val unsync = (flags and 0x80) != 0
                val hasExtendedHeader = (flags and 0x40) != 0

                val tagSize = readSynchsafeInt(id3Header, 6)
                if (tagSize <= 0 || tagSize > 16 * 1024 * 1024) return null

                val maxAvailable = minOf(totalFileSize - raf.filePointer, fileLength - raf.filePointer)
                val readableSize = minOf(tagSize.toLong(), maxAvailable).toInt()
                if (readableSize <= 0) return null

                var tagBytes = ByteArray(readableSize)
                raf.readFully(tagBytes)

                if (unsync && majorVersion == 3) {
                    tagBytes = removeUnsynchronisation(tagBytes)
                }

                var pos = 0
                if (hasExtendedHeader && tagBytes.size >= 4) {
                    val extSize = if (majorVersion == 4) {
                        readSynchsafeInt(tagBytes, 0)
                    } else {
                        4 + ByteBuffer.wrap(tagBytes, 0, 4).order(ByteOrder.BIG_ENDIAN).int
                    }
                    pos += extSize.coerceAtLeast(4)
                }

                var title: String? = null
                var artist: String? = null
                var albumArtist: String? = null
                var album: String? = null
                var trackNumber = 0
                var discNumber = 0
                var composer: String? = null
                var genre: String? = null
                var year = 0
                var artworkBytes: ByteArray? = null
                var artworkMimeType: String? = null
                var hasFrontCover = false

                val frameHeaderLen = if (majorVersion == 2) 6 else 10

                while (pos + frameHeaderLen <= tagBytes.size) {
                    if (tagBytes[pos] == 0.toByte()) break

                    val frameId: String
                    val frameSize: Int
                    val frameUnsync: Boolean

                    if (majorVersion == 2) {
                        frameId = String(tagBytes, pos, 3, Charsets.US_ASCII)
                        frameSize = ((tagBytes[pos + 3].toInt() and 0xFF) shl 16) or
                            ((tagBytes[pos + 4].toInt() and 0xFF) shl 8) or
                            (tagBytes[pos + 5].toInt() and 0xFF)
                        frameUnsync = false
                    } else {
                        frameId = String(tagBytes, pos, 4, Charsets.US_ASCII)
                        val synchSize = readSynchsafeInt(tagBytes, pos + 4)
                        val bigEndianSize = ByteBuffer.wrap(tagBytes, pos + 4, 4).order(ByteOrder.BIG_ENDIAN).int
                        frameSize = if (majorVersion == 4) {
                            val nextAfterSync = pos + 10 + synchSize
                            if (synchSize == bigEndianSize ||
                                nextAfterSync == tagBytes.size ||
                                (nextAfterSync + 4 <= tagBytes.size && isLikelyFrameId(tagBytes, nextAfterSync))
                            ) {
                                synchSize
                            } else {
                                bigEndianSize
                            }
                        } else {
                            bigEndianSize
                        }
                        val frameFlags = ((tagBytes[pos + 8].toInt() and 0xFF) shl 8) or
                            (tagBytes[pos + 9].toInt() and 0xFF)
                        frameUnsync = (majorVersion == 4) && ((frameFlags and 0x0002) != 0)
                    }

                    pos += frameHeaderLen
                    if (frameSize <= 0 || pos + frameSize > tagBytes.size) break

                    var payload = tagBytes.copyOfRange(pos, pos + frameSize)
                    if (frameUnsync) {
                        payload = removeUnsynchronisation(payload)
                    }

                    when (frameId) {
                        "TIT2", "TT2" -> {
                            val value = decodeId3TextFrame(payload, 0, payload.size)
                            if (value.isNotBlank()) title = value
                        }
                        "TPE1", "TP1" -> {
                            val value = decodeId3TextFrame(payload, 0, payload.size)
                            if (value.isNotBlank()) artist = value
                        }
                        "TPE2", "TP2" -> {
                            val value = decodeId3TextFrame(payload, 0, payload.size)
                            if (value.isNotBlank()) albumArtist = value
                        }
                        "TALB", "TAL" -> {
                            val value = decodeId3TextFrame(payload, 0, payload.size)
                            if (value.isNotBlank()) album = value
                        }
                        "TCOM", "TCM" -> {
                            val value = decodeId3TextFrame(payload, 0, payload.size)
                            if (value.isNotBlank()) composer = value
                        }
                        "TCON", "TCO" -> {
                            val value = decodeId3TextFrame(payload, 0, payload.size)
                            if (value.isNotBlank()) genre = value
                        }
                        "TRCK", "TRK" -> {
                            val value = decodeId3TextFrame(payload, 0, payload.size)
                            trackNumber = value.substringBefore('/').trim().toIntOrNull() ?: trackNumber
                        }
                        "TPOS", "TPA" -> {
                            val value = decodeId3TextFrame(payload, 0, payload.size)
                            discNumber = value.substringBefore('/').trim().toIntOrNull() ?: discNumber
                        }
                        "TDRC", "TYER", "TYE" -> {
                            if (year == 0) {
                                val value = decodeId3TextFrame(payload, 0, payload.size)
                                year = value.take(4).toIntOrNull() ?: 0
                            }
                        }
                        "APIC" -> {
                            val pic = decodeApicFrame(payload)
                            if (pic != null && (!hasFrontCover || pic.second == 3)) {
                                artworkMimeType = pic.first
                                artworkBytes = pic.third
                                if (pic.second == 3) hasFrontCover = true
                            }
                        }
                        "PIC" -> {
                            val pic = decodePicV22Frame(payload)
                            if (pic != null && (!hasFrontCover || pic.second == 3)) {
                                artworkMimeType = pic.first
                                artworkBytes = pic.third
                                if (pic.second == 3) hasFrontCover = true
                            }
                        }
                    }
                    pos += frameSize
                }

                DsfTagMetadata(
                    title = title,
                    artist = artist,
                    albumArtist = albumArtist,
                    album = album,
                    trackNumber = trackNumber,
                    discNumber = discNumber,
                    composer = composer,
                    genre = genre,
                    year = year,
                    artworkBytes = artworkBytes,
                    artworkMimeType = artworkMimeType
                )
            }
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.AudioHeaderInspector", "Handled exception", e)
            null
        }
    }

    private fun decodeApicFrame(payload: ByteArray): Triple<String, Int, ByteArray>? {
        if (payload.size < 6) return null
        val encoding = payload[0].toInt() and 0xFF
        var idx = 1
        while (idx < payload.size && payload[idx] != 0.toByte()) idx++
        if (idx + 2 >= payload.size) return null

        val mime = String(payload, 1, idx - 1, Charsets.ISO_8859_1).ifBlank { "image/jpeg" }
        idx++ // skip null terminator

        val picType = payload[idx].toInt() and 0xFF
        idx++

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
        return Triple(mime, picType, payload.copyOfRange(idx, payload.size))
    }

    private fun decodePicV22Frame(payload: ByteArray): Triple<String, Int, ByteArray>? {
        if (payload.size < 7) return null
        val encoding = payload[0].toInt() and 0xFF
        val fmt = String(payload, 1, 3, Charsets.ISO_8859_1).uppercase(Locale.ROOT)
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
        return Triple(mime, picType, payload.copyOfRange(idx, payload.size))
    }

    private fun isLikelyFrameId(data: ByteArray, offset: Int): Boolean {
        if (data[offset] == 0.toByte()) return true
        for (i in 0 until 4) {
            val c = data[offset + i].toInt() and 0xFF
            if (c !in 0x41..0x5A && c !in 0x30..0x39) return false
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

    private fun cacheEmbeddedArtwork(sourceFile: File, artworkBytes: ByteArray, mimeType: String?): Uri? {
        if (artworkBytes.isEmpty()) return null
        return try {
            val artDir = File(context.cacheDir, "dsd_artwork")
            if (!artDir.exists()) artDir.mkdirs()
            val ext = if (mimeType?.contains("png", ignoreCase = true) == true) "png" else "jpg"
            val hash = abs(sourceFile.absolutePath.hashCode())
            val outFile = File(artDir, "dsd_cover_$hash.$ext")
            if (!outFile.exists() || outFile.length() != artworkBytes.size.toLong()) {
                outFile.writeBytes(artworkBytes)
            }
            Uri.fromFile(outFile)
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.AudioHeaderInspector", "Handled exception", e)
            null
        }
    }

    private fun readSynchsafeInt(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0x7F) shl 21) or
            ((data[offset + 1].toInt() and 0x7F) shl 14) or
            ((data[offset + 2].toInt() and 0x7F) shl 7) or
            (data[offset + 3].toInt() and 0x7F)
    }

    private fun decodeId3TextFrame(data: ByteArray, offset: Int, length: Int): String {
        if (length <= 1) return ""
        val encoding = data[offset].toInt() and 0xFF
        val charset: Charset = when (encoding) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        return String(data, offset + 1, length - 1, charset)
            .substringBefore('\u0000')
            .trim()
    }

    private fun findFolderCoverUri(folder: File?): Uri? =
        adnsson.musicplayer.data.artwork.ArtworkResolver.findFolderCoverFile(folder)?.let { Uri.fromFile(it) }

    fun extractSpecs(song: adnsson.musicplayer.model.Song): Triple<String, String, String> {
        if (song.filePath.isNotBlank()) {
            val file = File(song.filePath)
            val parsedHeader = when (file.extension.lowercase(Locale.ROOT)) {
                "aiff", "aif" -> parseAiffHeaderInfo(file)
                "dsf" -> parseDsfHeaderInfo(file)
                else -> null
            }
            if (parsedHeader != null) {
                return Triple(song.formatLabel, parsedHeader.bitDepthLabel, parsedHeader.sampleRateKhzLabel)
            }
        }

        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, song.uri, null)
            var found: Triple<String, String, String>? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    val sampleRateHz = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    } else 44100
                    val sampleRateKhz = String.format(Locale.US, "%.1f kHz", sampleRateHz / 1000.0)

                    val bitDepth = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                        format.containsKey(MediaFormat.KEY_PCM_ENCODING)
                    ) {
                        when (format.getInteger(MediaFormat.KEY_PCM_ENCODING)) {
                            AudioFormat.ENCODING_PCM_24BIT_PACKED -> "24-bit"
                            AudioFormat.ENCODING_PCM_32BIT -> "32-bit"
                            AudioFormat.ENCODING_PCM_FLOAT -> "32-bit Float"
                            else -> "16-bit"
                        }
                    } else if (song.formatLabel in setOf("FLAC", "AIFF", "APE", "ALAC")) {
                        "16/24-bit"
                    } else {
                        "16-bit"
                    }

                    found = Triple(song.formatLabel, bitDepth, sampleRateKhz)
                    break
                }
            }
            found ?: Triple(song.formatLabel, "16-bit", "44.1 kHz")
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.AudioHeaderInspector", "Handled exception", e)
            Triple(song.formatLabel, "16-bit", "44.1 kHz")
        } finally {
            try {
                extractor.release()
            } catch (e: Exception) {
                android.util.Log.w("MusicPlayer.AudioHeaderInspector", "Handled exception", e)
            }
        }
    }

    fun buildSongFromFileOrUri(
        id: Long,
        uri: Uri,
        file: File?,
        fallbackTitle: String,
        dateAddedSeconds: Long,
        sizeBytes: Long,
        mimeType: String,
        formatLabel: String
    ): adnsson.musicplayer.model.Song {
        var title = fallbackTitle
        var artist = "Unknown Artist"
        var albumArtist = ""
        var album = "Unknown Album"
        var trackNumber = 0
        var discNumber = 0
        var composer = ""
        var bitrate = 0
        var durationMs = 0L
        var genre = ""
        var year = 0
        var embeddedArtUri: Uri? = null

        val isDsf = file?.extension.equals("dsf", ignoreCase = true) ||
            formatLabel.equals("DSF", ignoreCase = true)

        if (!isDsf) {
            val retriever = MediaMetadataRetriever()
            try {
                if (file != null && file.exists()) {
                    retriever.setDataSource(file.absolutePath)
                } else {
                    retriever.setDataSource(context, uri)
                }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() }?.let { title = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.takeIf { it.isNotBlank() }?.let { artist = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                    ?.takeIf { it.isNotBlank() }?.let { albumArtist = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    ?.takeIf { it.isNotBlank() }?.let { album = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COMPOSER)
                    ?.takeIf { it.isNotBlank() }?.let { composer = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                    ?.takeIf { it.isNotBlank() }?.let { genre = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                    ?.substringBefore('/')?.trim()?.toIntOrNull()?.let { trackNumber = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)
                    ?.substringBefore('/')?.trim()?.toIntOrNull()?.let { discNumber = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                    ?.toIntOrNull()?.let { bitrate = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.let { durationMs = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                    ?.take(4)?.toIntOrNull()?.let { year = it }
            } catch (e: Exception) {
                android.util.Log.w("MusicPlayer.AudioHeaderInspector", "Handled exception", e)
            } finally {
                try {
                    retriever.release()
                } catch (e: Exception) {
                    android.util.Log.w("MusicPlayer.AudioHeaderInspector", "Handled exception", e)
                }
            }
        } else if (file != null && file.exists()) {
            parseDsfId3v2Metadata(file)?.let { tag ->
                tag.title?.let { title = it }
                tag.artist?.let { artist = it }
                tag.albumArtist?.let { albumArtist = it }
                tag.album?.let { album = it }
                if (tag.trackNumber > 0) trackNumber = tag.trackNumber
                if (tag.discNumber > 0) discNumber = tag.discNumber
                tag.composer?.let { composer = it }
                tag.genre?.let { genre = it }
                if (tag.year > 0) year = tag.year
                tag.artworkBytes?.let { bytes ->
                    embeddedArtUri = cacheEmbeddedArtwork(file, bytes, tag.artworkMimeType)
                }
            }
        }

        if (file != null && (durationMs <= 0L || bitrate <= 0)) {
            val headerInfo = when (file.extension.lowercase(Locale.ROOT)) {
                "aiff", "aif" -> parseAiffHeaderInfo(file)
                "dsf" -> parseDsfHeaderInfo(file)
                else -> null
            }
            if (headerInfo != null) {
                if (durationMs <= 0L) durationMs = headerInfo.durationMs
                if (bitrate <= 0) bitrate = headerInfo.bitrate
            }
        }

        // MediaMetadataRetriever tidak membaca tag/durasi APE, WavPack, dan WMA.
        if (file != null && file.extension.lowercase(Locale.ROOT) in SELF_PARSED_EXTENSIONS) {
            if (durationMs <= 0L) durationMs = selfParsedDurationMs(file)
            if (bitrate <= 0 && durationMs > 0L) bitrate = (file.length() * 8000L / durationMs).toInt()
            val entries = SongTagReader.read(file)?.entries.orEmpty()
            fun tag(key: String) = entries.firstOrNull { it.key == key }?.value?.trim()?.takeIf { it.isNotEmpty() }
            tag(TagKeys.TITLE)?.let { title = it }
            tag(TagKeys.ARTIST)?.let { artist = it }
            tag(TagKeys.ALBUMARTIST)?.let { albumArtist = it }
            tag(TagKeys.ALBUM)?.let { album = it }
            tag(TagKeys.COMPOSER)?.let { composer = it }
            tag(TagKeys.GENRE)?.let { genre = it }
            tag(TagKeys.TRACKNUMBER)?.toIntOrNull()?.let { trackNumber = it }
            tag(TagKeys.DISCNUMBER)?.toIntOrNull()?.let { discNumber = it }
            tag(TagKeys.DATE)?.take(4)?.toIntOrNull()?.let { year = it }
        }

        val resolvedFolderAlbum = if (album == "Unknown Album" && file?.parentFile != null) {
            file.parentFile?.name?.takeIf { it.isNotBlank() } ?: album
        } else {
            album
        }

        val albumId = abs(resolvedFolderAlbum.lowercase(Locale.ROOT).hashCode().toLong())
        val path = file?.absolutePath.orEmpty()
        val resolvedAlbumArtUri = if (adnsson.musicplayer.model.hasOwnArtwork(path)) {
            adnsson.musicplayer.model.albumArtUriFor(albumId, path)
        } else {
            embeddedArtUri
                ?: findFolderCoverUri(file?.parentFile)
                ?: ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)
        }

        return adnsson.musicplayer.model.Song(
            id = id,
            title = title,
            artist = artist,
            albumArtist = albumArtist.ifBlank { artist },
            album = resolvedFolderAlbum,
            albumId = albumId,
            trackNumber = trackNumber,
            discNumber = discNumber,
            composer = composer,
            bitrate = bitrate,
            durationMs = durationMs,
            uri = uri,
            filePath = file?.absolutePath ?: (uri.path ?: ""),
            genre = genre,
            year = year,
            dateAddedSeconds = dateAddedSeconds,
            sizeBytes = sizeBytes,
            mimeType = mimeType,
            formatLabel = formatLabel,
            albumArtUri = resolvedAlbumArtUri
        )
    }
}
