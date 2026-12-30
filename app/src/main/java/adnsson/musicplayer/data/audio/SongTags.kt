package adnsson.musicplayer.data.audio

import adnsson.musicplayer.R
import adnsson.musicplayer.model.Song
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale

enum class TagWriteOutcome { OK, UNSUPPORTED, ERROR }

enum class TagSaveStatus { SAVED, BASIC_ONLY, NO_ACCESS, FAILED }

/** Satu nilai tag. `key` selalu dalam bentuk kanonik (huruf besar, gaya Vorbis). */
data class TagEntry(val key: String, val value: String)

data class SongTagData(
    val container: String,
    val entries: List<TagEntry>,
    val writable: Boolean,
    val hasArtwork: Boolean = false
)

object TagKeys {
    const val TITLE = "TITLE"
    const val ARTIST = "ARTIST"
    const val ALBUM = "ALBUM"
    const val ALBUMARTIST = "ALBUMARTIST"
    const val COMPOSER = "COMPOSER"
    const val GENRE = "GENRE"
    const val DATE = "DATE"
    const val TRACKNUMBER = "TRACKNUMBER"
    const val TRACKTOTAL = "TRACKTOTAL"
    const val DISCNUMBER = "DISCNUMBER"
    const val DISCTOTAL = "DISCTOTAL"
    const val COMMENT = "COMMENT"
    const val LYRICS = "LYRICS"

    /** Tag yang bisa disimpan lewat MediaStore walaupun file tidak bisa ditulis langsung. */
    val MEDIASTORE_KEYS: Set<String> = setOf(
        TITLE, ARTIST, ALBUM, ALBUMARTIST, COMPOSER, GENRE, DATE, TRACKNUMBER, DISCNUMBER
    )

    val SUGGESTED_EXTRA: List<String> = listOf(
        "LYRICS", "COMMENT", "ISRC", "UPC", "RELEASETYPE", "CATALOGNUMBER", "LYRICIST", "CONDUCTOR",
        "REMIXER", "GROUPING", "SUBTITLE", "MOOD", "BPM", "KEY", "PUBLISHER", "COPYRIGHT", "LANGUAGE",
        "ENCODEDBY", "ORIGINALDATE", "COMPILATION", "WEBSITE"
    )

    private val LABEL_RES: Map<String, Int> = mapOf(
        "TITLE" to R.string.tag_key_title,
        "ARTIST" to R.string.tag_key_artist,
        "ALBUM" to R.string.tag_key_album,
        "ALBUMARTIST" to R.string.tag_key_albumartist,
        "COMPOSER" to R.string.tag_key_composer,
        "LYRICIST" to R.string.tag_key_lyricist,
        "CONDUCTOR" to R.string.tag_key_conductor,
        "REMIXER" to R.string.tag_key_remixer,
        "GENRE" to R.string.tag_key_genre,
        "DATE" to R.string.tag_key_date,
        "ORIGINALDATE" to R.string.tag_key_originaldate,
        "TRACKNUMBER" to R.string.tag_key_tracknumber,
        "TRACKTOTAL" to R.string.tag_key_tracktotal,
        "DISCNUMBER" to R.string.tag_key_discnumber,
        "DISCTOTAL" to R.string.tag_key_disctotal,
        "COMMENT" to R.string.tag_key_comment,
        "LYRICS" to R.string.tag_key_lyrics,
        "GROUPING" to R.string.tag_key_grouping,
        "SUBTITLE" to R.string.tag_key_subtitle,
        "MOOD" to R.string.tag_key_mood,
        "BPM" to R.string.tag_key_bpm,
        "KEY" to R.string.tag_key_key,
        "ISRC" to R.string.tag_key_isrc,
        "UPC" to R.string.tag_key_upc,
        "RELEASETYPE" to R.string.tag_key_releasetype,
        "CATALOGNUMBER" to R.string.tag_key_catalognumber,
        "PUBLISHER" to R.string.tag_key_publisher,
        "COPYRIGHT" to R.string.tag_key_copyright,
        "LANGUAGE" to R.string.tag_key_language,
        "ENCODEDBY" to R.string.tag_key_encodedby,
        "ENCODER" to R.string.tag_key_encoder,
        "COMPILATION" to R.string.tag_key_compilation,
        "WEBSITE" to R.string.tag_key_website,
        "ORIGINALALBUM" to R.string.tag_key_originalalbum,
        "ORIGINALARTIST" to R.string.tag_key_originalartist,
        "ARTISTSORT" to R.string.tag_key_artistsort,
        "ALBUMSORT" to R.string.tag_key_albumsort,
        "TITLESORT" to R.string.tag_key_titlesort,
        "ALBUMARTISTSORT" to R.string.tag_key_albumartistsort,
        "COMPOSERSORT" to R.string.tag_key_composersort,
        "MEDIA" to R.string.tag_key_media,
        "BARCODE" to R.string.tag_key_barcode,
        "RELEASEDATE" to R.string.tag_key_releasedate,
        "RELEASESTATUS" to R.string.tag_key_releasestatus,
        "RELEASECOUNTRY" to R.string.tag_key_releasecountry,
        "DESCRIPTION" to R.string.tag_key_description,
        "LONGDESCRIPTION" to R.string.tag_key_longdescription
    )

    fun labelRes(key: String): Int? = LABEL_RES[key]

    fun isMultiline(key: String): Boolean =
        key == LYRICS || key == COMMENT || key.startsWith("COMMENT:") ||
            key == "DESCRIPTION" || key == "LONGDESCRIPTION"

    fun normalize(raw: String): String {
        val up = raw.trim().uppercase(Locale.ROOT)
        return when (up) {
            "ALBUM ARTIST", "ALBUM_ARTIST", "ALBUMARTIST" -> ALBUMARTIST
            "YEAR" -> DATE
            "TOTALTRACKS", "TRACKTOTAL" -> TRACKTOTAL
            "TOTALDISCS", "DISCTOTAL" -> DISCTOTAL
            "UNSYNCEDLYRICS", "UNSYNCED LYRICS", "LYRICS" -> LYRICS
            "COMMENTS", "COMMENT" -> COMMENT
            "ENCODED-BY", "ENCODED_BY", "ENCODEDBY" -> "ENCODEDBY"
            "ORGANIZATION", "LABEL", "PUBLISHER" -> "PUBLISHER"
            else -> up
        }
    }
}

internal fun u8(b: ByteArray, i: Int): Int = b[i].toInt() and 0xFF

internal fun be32(b: ByteArray, i: Int): Int =
    (u8(b, i) shl 24) or (u8(b, i + 1) shl 16) or (u8(b, i + 2) shl 8) or u8(b, i + 3)

internal fun le32(b: ByteArray, i: Int): Int =
    u8(b, i) or (u8(b, i + 1) shl 8) or (u8(b, i + 2) shl 16) or (u8(b, i + 3) shl 24)

internal fun be64(b: ByteArray, i: Int): Long =
    (be32(b, i).toLong() shl 32) or (be32(b, i + 4).toLong() and 0xFFFFFFFFL)

internal fun synchsafe(b: ByteArray, i: Int): Int =
    ((u8(b, i) and 0x7F) shl 21) or ((u8(b, i + 1) and 0x7F) shl 14) or
        ((u8(b, i + 2) and 0x7F) shl 7) or (u8(b, i + 3) and 0x7F)

internal fun toSynchsafe(v: Int): ByteArray = byteArrayOf(
    ((v shr 21) and 0x7F).toByte(),
    ((v shr 14) and 0x7F).toByte(),
    ((v shr 7) and 0x7F).toByte(),
    (v and 0x7F).toByte()
)

internal fun toBe32(v: Int): ByteArray = byteArrayOf(
    ((v shr 24) and 0xFF).toByte(),
    ((v shr 16) and 0xFF).toByte(),
    ((v shr 8) and 0xFF).toByte(),
    (v and 0xFF).toByte()
)

internal fun ascii(b: ByteArray, off: Int, n: Int): String {
    if (off < 0 || n < 0 || off + n > b.size) return ""
    return String(b, off, n, Charsets.ISO_8859_1)
}

internal fun startsWith(b: ByteArray, text: String): Boolean {
    if (b.size < text.length) return false
    for (i in text.indices) if (b[i] != text[i].code.toByte()) return false
    return true
}

internal fun removeUnsync(data: ByteArray): ByteArray {
    val out = ByteArrayOutputStream(data.size)
    var i = 0
    while (i < data.size) {
        val v = data[i]
        out.write(v.toInt())
        if (v == 0xFF.toByte() && i + 1 < data.size && data[i + 1] == 0.toByte()) i++
        i++
    }
    return out.toByteArray()
}

internal fun isFrameId(id: String): Boolean =
    id.length >= 3 && id.all { it in 'A'..'Z' || it in '0'..'9' }

internal fun isMpegSync(h: ByteArray): Boolean =
    h.size >= 2 && u8(h, 0) == 0xFF && (u8(h, 1) and 0xE0) == 0xE0

internal class Id3FrameInfo(val id: String, val raw: ByteArray, val entries: List<TagEntry>)

internal class Id3Tag(
    val version: Int,
    val flags: Int,
    val frames: List<Id3FrameInfo>,
    /** Jumlah byte dari awal tag sampai data audio (header + isi + footer). */
    val totalSize: Int
) {
    val hasArtwork: Boolean get() = frames.any { it.id == "APIC" || it.id == "PIC" }
}

internal val ID3V1_GENRES = listOf(
    "Blues", "Classic Rock", "Country", "Dance", "Disco", "Funk", "Grunge", "Hip-Hop", "Jazz",
    "Metal", "New Age", "Oldies", "Other", "Pop", "R&B", "Rap", "Reggae", "Rock", "Techno",
    "Industrial", "Alternative", "Ska", "Death Metal", "Pranks", "Soundtrack", "Euro-Techno",
    "Ambient", "Trip-Hop", "Vocal", "Jazz+Funk", "Fusion", "Trance", "Classical", "Instrumental",
    "Acid", "House", "Game", "Sound Clip", "Gospel", "Noise", "Alternative Rock", "Bass", "Soul",
    "Punk", "Space", "Meditative", "Instrumental Pop", "Instrumental Rock", "Ethnic", "Gothic",
    "Darkwave", "Techno-Industrial", "Electronic", "Pop-Folk", "Eurodance", "Dream",
    "Southern Rock", "Comedy", "Cult", "Gangsta", "Top 40", "Christian Rap", "Pop/Funk", "Jungle",
    "Native American", "Cabaret", "New Wave", "Psychadelic", "Rave", "Showtunes", "Trailer",
    "Lo-Fi", "Tribal", "Acid Punk", "Acid Jazz", "Polka", "Retro", "Musical", "Rock & Roll",
    "Hard Rock"
)

internal val V22_TO_V23: Map<String, String> = mapOf(
    "TT2" to "TIT2", "TP1" to "TPE1", "TAL" to "TALB", "TP2" to "TPE2", "TCM" to "TCOM",
    "TCO" to "TCON", "TYE" to "TYER", "TRK" to "TRCK", "TPA" to "TPOS", "COM" to "COMM",
    "ULT" to "USLT", "TXT" to "TEXT", "TT1" to "TIT1", "TT3" to "TIT3", "TPB" to "TPUB",
    "TCR" to "TCOP", "TRC" to "TSRC", "TBP" to "TBPM", "TKE" to "TKEY", "TLA" to "TLAN",
    "TEN" to "TENC", "TSS" to "TSSE", "TXX" to "TXXX", "TP3" to "TPE3", "TCP" to "TCMP",
    "TOR" to "TORY", "PIC" to "APIC", "WXX" to "WXXX", "TP4" to "TPE4"
)

/** Frame teks sederhana ⇄ kunci kanonik (kecuali tanggal, track, disc, genre). */
internal val TEXT_FRAME_KEYS: Map<String, String> = mapOf(
    "TIT2" to "TITLE", "TPE1" to "ARTIST", "TALB" to "ALBUM", "TPE2" to "ALBUMARTIST",
    "TCOM" to "COMPOSER", "TCON" to "GENRE", "TEXT" to "LYRICIST", "TPE3" to "CONDUCTOR",
    "TPE4" to "REMIXER", "TIT1" to "GROUPING", "TIT3" to "SUBTITLE", "TPUB" to "PUBLISHER",
    "TCOP" to "COPYRIGHT", "TSRC" to "ISRC", "TBPM" to "BPM", "TKEY" to "KEY",
    "TLAN" to "LANGUAGE", "TENC" to "ENCODEDBY", "TSSE" to "ENCODER", "TMOO" to "MOOD",
    "TCMP" to "COMPILATION", "TOAL" to "ORIGINALALBUM", "TOPE" to "ORIGINALARTIST",
    "TSOP" to "ARTISTSORT", "TSOA" to "ALBUMSORT", "TSOT" to "TITLESORT",
    "TSO2" to "ALBUMARTISTSORT", "TSOC" to "COMPOSERSORT", "TMED" to "MEDIA"
)

internal val KEY_TO_TEXT_FRAME: Map<String, String> =
    TEXT_FRAME_KEYS.entries.associate { it.value to it.key }

internal fun decodeText(d: ByteArray, start: Int, count: Int, enc: Int): String {
    if (count <= 0 || start < 0 || start + count > d.size) return ""
    val cs = when (enc) {
        1 -> Charsets.UTF_16
        2 -> Charsets.UTF_16BE
        3 -> Charsets.UTF_8
        else -> Charsets.ISO_8859_1
    }
    return String(d, start, count, cs).trimEnd('\u0000')
}

internal fun splitValues(s: String): List<String> =
    s.split('\u0000').map { it.replace("\uFEFF", "").trim() }.filter { it.isNotEmpty() }

/** Membaca string ber-terminator mulai [start]; mengembalikan (teks, indeks setelah terminator). */
internal fun readTerminated(d: ByteArray, start: Int, enc: Int): Pair<String, Int> {
    val wide = enc == 1 || enc == 2
    var i = start
    if (i > d.size) return Pair("", d.size)
    if (!wide) {
        while (i < d.size && d[i] != 0.toByte()) i++
        return Pair(decodeText(d, start, i - start, enc), minOf(i + 1, d.size))
    }
    while (i + 1 < d.size && !(d[i] == 0.toByte() && d[i + 1] == 0.toByte())) i += 2
    val end = minOf(i, d.size)
    return Pair(decodeText(d, start, end - start, enc), minOf(i + 2, d.size))
}

internal fun resolveGenre(v: String): String {
    var s = v.trim()
    val m = Regex("^\\((\\d{1,3})\\)(.*)$").find(s)
    if (m != null) {
        val rest = m.groupValues[2].trim()
        if (rest.isNotEmpty()) return rest
        val idx = m.groupValues[1].toIntOrNull()
        if (idx != null && idx in ID3V1_GENRES.indices) return ID3V1_GENRES[idx]
        return s
    }
    if (s.isNotEmpty() && s.all { it.isDigit() }) {
        val idx = s.toIntOrNull()
        if (idx != null && idx in ID3V1_GENRES.indices) s = ID3V1_GENRES[idx]
    }
    return s
}

internal fun splitNumberTotal(
    value: String,
    numberKey: String,
    totalKey: String
): List<TagEntry> {
    val parts = value.split('/')
    val number = parts[0].trim()
    val total = parts.getOrNull(1)?.trim().orEmpty()
    val out = ArrayList<TagEntry>(2)
    if (number.isNotEmpty()) out.add(TagEntry(numberKey, number))
    if (total.isNotEmpty()) out.add(TagEntry(totalKey, total))
    return out
}

private fun decodeFramePayload(id: String, d: ByteArray): List<TagEntry> {
    if (d.isEmpty()) return emptyList()
    return when {
        id == "TXXX" -> {
            val enc = u8(d, 0)
            val (desc, next) = readTerminated(d, 1, enc)
            val key = TagKeys.normalize(desc.ifBlank { "TXXX" })
            splitValues(decodeText(d, next, d.size - next, enc)).map { TagEntry(key, it) }
        }
        id == "COMM" || id == "USLT" -> {
            if (d.size < 5) return emptyList()
            val enc = u8(d, 0)
            val (desc, next) = readTerminated(d, 4, enc)
            val text = decodeText(d, next, d.size - next, enc).replace("\uFEFF", "").trim()
            if (text.isEmpty()) return emptyList()
            val key = if (id == "USLT") {
                TagKeys.LYRICS
            } else if (desc.isBlank()) {
                TagKeys.COMMENT
            } else {
                "COMMENT:" + desc.trim()
            }
            listOf(TagEntry(key, text))
        }
        id == "WXXX" -> {
            val enc = u8(d, 0)
            val (desc, next) = readTerminated(d, 1, enc)
            val url = ascii(d, next, d.size - next).trimEnd('\u0000').trim()
            if (url.isEmpty()) emptyList()
            else listOf(TagEntry(if (desc.isBlank()) "WEBSITE" else "URL:" + desc.trim(), url))
        }
        id.startsWith("W") -> {
            val url = ascii(d, 0, d.size).trimEnd('\u0000').trim()
            if (url.isEmpty()) emptyList()
            else listOf(TagEntry(if (id == "WOAR") "WEBSITE" else "URL_$id", url))
        }
        id.startsWith("T") -> {
            val enc = u8(d, 0)
            val values = splitValues(decodeText(d, 1, d.size - 1, enc))
            if (values.isEmpty()) return emptyList()
            when (id) {
                "TRCK" -> splitNumberTotal(values[0], TagKeys.TRACKNUMBER, TagKeys.TRACKTOTAL)
                "TPOS" -> splitNumberTotal(values[0], TagKeys.DISCNUMBER, TagKeys.DISCTOTAL)
                "TDRC", "TYER" -> listOf(TagEntry(TagKeys.DATE, values[0]))
                "TDOR", "TORY" -> listOf(TagEntry("ORIGINALDATE", values[0]))
                "TDRL" -> listOf(TagEntry("RELEASEDATE", values[0]))
                "TDAT", "TIME", "TLEN" -> emptyList()
                "TCON" -> values.map { TagEntry(TagKeys.GENRE, resolveGenre(it)) }
                else -> {
                    val key = TEXT_FRAME_KEYS[id] ?: id
                    values.map { TagEntry(key, it) }
                }
            }
        }
        else -> emptyList()
    }
}

private fun decodeFrame(
    id: String,
    version: Int,
    fmtFlags: Int,
    tagUnsync: Boolean,
    payload: ByteArray
): List<TagEntry> {
    var group = false
    var encrypted = false
    var compressed = false
    var unsync = false
    var dli = false
    if (version == 4) {
        group = (fmtFlags and 0x40) != 0
        encrypted = (fmtFlags and 0x04) != 0
        compressed = (fmtFlags and 0x08) != 0
        unsync = (fmtFlags and 0x02) != 0
        dli = (fmtFlags and 0x01) != 0
    } else if (version == 3) {
        compressed = (fmtFlags and 0x80) != 0
        encrypted = (fmtFlags and 0x40) != 0
        group = (fmtFlags and 0x20) != 0
    }
    if (compressed || encrypted) return emptyList()
    var idx = 0
    if (group) idx += 1
    if (dli) idx += 4
    if (idx > payload.size) return emptyList()
    var data = if (idx > 0) payload.copyOfRange(idx, payload.size) else payload
    if (version == 4 && (unsync || tagUnsync)) data = removeUnsync(data)
    return decodeFramePayload(id, data)
}

internal fun parseId3Frames(version: Int, flags: Int, bodyIn: ByteArray): List<Id3FrameInfo> {
    var body = bodyIn
    if (version == 3 && (flags and 0x80) != 0) body = removeUnsync(body)
    val tagUnsync = version == 4 && (flags and 0x80) != 0
    var p = 0
    if ((flags and 0x40) != 0 && version >= 3 && body.size >= 4) {
        val extSize = if (version == 4) synchsafe(body, 0) else be32(body, 0) + 4
        if (extSize in 1..body.size) p = extSize
    }
    val idLen = if (version == 2) 3 else 4
    val hdr = if (version == 2) 6 else 10
    val frames = ArrayList<Id3FrameInfo>()
    while (p + hdr <= body.size) {
        if (body[p] == 0.toByte()) break
        val rawId = ascii(body, p, idLen)
        if (!isFrameId(rawId)) break
        val size = when (version) {
            2 -> (u8(body, p + 3) shl 16) or (u8(body, p + 4) shl 8) or u8(body, p + 5)
            4 -> synchsafe(body, p + 4)
            else -> be32(body, p + 4)
        }
        if (size < 0 || p + hdr + size > body.size) break
        val fmtFlags = if (version == 2) 0 else u8(body, p + 9)
        val raw = body.copyOfRange(p, p + hdr + size)
        val payload = body.copyOfRange(p + hdr, p + hdr + size)
        val id = if (version == 2) (V22_TO_V23[rawId] ?: rawId) else rawId
        val entries = try {
            decodeFrame(id, version, fmtFlags, tagUnsync, payload)
        } catch (e: Exception) {
            emptyList()
        }
        frames.add(Id3FrameInfo(id, raw, entries))
        p += hdr + size
    }
    return frames
}

internal fun readId3v2(raf: RandomAccessFile, offset: Long): Id3Tag? {
    val len = raf.length()
    if (offset < 0 || offset + 10 > len) return null
    val h = ByteArray(10)
    raf.seek(offset)
    raf.readFully(h)
    if (!startsWith(h, "ID3")) return null
    val version = u8(h, 3)
    if (version !in 2..4) return null
    val flags = u8(h, 5)
    val size = synchsafe(h, 6)
    if (size < 0 || size > 64 * 1024 * 1024) return null
    if (offset + 10 + size > len) return null
    val body = ByteArray(size)
    raf.readFully(body)
    val footer = version == 4 && (flags and 0x10) != 0
    val total = 10 + size + (if (footer) 10 else 0)
    return Id3Tag(version, flags, parseId3Frames(version, flags, body), total)
}

internal class VorbisBlock(val vendor: String, val raw: List<Pair<String, String>>)

internal fun parseVorbisComments(d: ByteArray, offset: Int): VorbisBlock? {
    var p = offset
    if (p + 4 > d.size) return null
    val vlen = le32(d, p)
    p += 4
    if (vlen < 0 || p + vlen > d.size) return null
    val vendor = String(d, p, vlen, Charsets.UTF_8)
    p += vlen
    if (p + 4 > d.size) return VorbisBlock(vendor, emptyList())
    val count = le32(d, p)
    p += 4
    val out = ArrayList<Pair<String, String>>()
    var i = 0
    while (i < count && p + 4 <= d.size) {
        val l = le32(d, p)
        p += 4
        if (l < 0 || p + l > d.size) break
        val s = String(d, p, l, Charsets.UTF_8)
        p += l
        val eq = s.indexOf('=')
        if (eq > 0) out.add(Pair(s.substring(0, eq), s.substring(eq + 1)))
        i++
    }
    return VorbisBlock(vendor, out)
}

internal fun vorbisToEntries(rawKey: String, value: String): List<TagEntry> {
    if (value.isBlank()) return emptyList()
    val k = TagKeys.normalize(rawKey)
    if (k == TagKeys.TRACKNUMBER) {
        return splitNumberTotal(value, TagKeys.TRACKNUMBER, TagKeys.TRACKTOTAL)
    }
    if (k == TagKeys.DISCNUMBER) {
        return splitNumberTotal(value, TagKeys.DISCNUMBER, TagKeys.DISCTOTAL)
    }
    return listOf(TagEntry(k, value))
}

internal fun isPictureKey(rawKey: String): Boolean {
    val up = rawKey.uppercase(Locale.ROOT)
    return up == "METADATA_BLOCK_PICTURE" || up == "COVERART"
}

object SongTagReader {

    fun read(file: File): SongTagData? = try {
        readInternal(file)
    } catch (e: Exception) {
        android.util.Log.w("MusicPlayer.SongTags", "Gagal membaca tag", e)
        null
    }

    fun readArtworkBytes(file: File): ByteArray? = try {
        if (!file.exists() || !file.canRead()) null
        else RandomAccessFile(file, "r").use { raf ->
            val len = raf.length()
            if (len < 12) return@use null
            val head = ByteArray(12)
            raf.readFully(head)
            when {
                startsWith(head, "FORM") -> extractChunkId3Artwork(raf, len, startPos = 12L, bigEndian = true)
                startsWith(head, "RIFF") && ascii(head, 8, 4) == "WAVE" ->
                    extractChunkId3Artwork(raf, len, startPos = 12L, bigEndian = false)
                startsWith(head, "ID3") -> {
                    val tag = readId3v2(raf, 0L)
                    tag?.frames?.firstOrNull { it.id == "APIC" || it.id == "PIC" }?.raw
                        ?.let { extractApicImageBytes(it, isV22 = tag.version == 2) }
                }
                startsWith(head, "OggS") -> extractOggArtworkBytes(raf, len)
                startsWith(head, "wvpk") || startsWith(head, "MAC ") -> extractApeArtwork(raf, len)
                AsfFormat.isAsf(head) -> AsfFormat.artwork(raf, len)
                else -> null
            }
        }
    } catch (_: Exception) {
        null
    }

    /** Item biner APEv2: "namafile\u0000data gambar". */
    private fun extractApeArtwork(raf: RandomAccessFile, len: Long): ByteArray? {
        val item = ApeFormat.readTag(raf, len)?.items
            ?.filter { ((it.flags shr 1) and 3) == 1 && it.key.startsWith("Cover Art", ignoreCase = true) }
            ?.minByOrNull { if (it.key.contains("Front", ignoreCase = true)) 0 else 1 }
            ?: return null
        val start = item.value.indexOf(0.toByte()) + 1
        return if (start in 1 until item.value.size) item.value.copyOfRange(start, item.value.size) else null
    }

    private fun extractOggArtworkBytes(raf: RandomAccessFile, len: Long): ByteArray? {
        val cap = minOf(len, 8L * 1024 * 1024).toInt()
        val buf = ByteArray(cap)
        raf.seek(0)
        raf.readFully(buf)
        val packets = ArrayList<ByteArray>()
        var cur = ByteArrayOutputStream()
        var p = 0
        var done = false
        while (!done && p + 27 <= cap && packets.size < 2) {
            if (ascii(buf, p, 4) != "OggS") break
            val nseg = u8(buf, p + 26)
            if (p + 27 + nseg > cap) break
            var dataPos = p + 27 + nseg
            for (s in 0 until nseg) {
                val seg = u8(buf, p + 27 + s)
                if (dataPos + seg > cap) {
                    done = true
                    break
                }
                cur.write(buf, dataPos, seg)
                dataPos += seg
                if (seg < 255) {
                    packets.add(cur.toByteArray())
                    cur = ByteArrayOutputStream()
                    if (packets.size >= 2) {
                        done = true
                        break
                    }
                }
            }
            p = dataPos
        }
        if (packets.size < 2) return null
        val c = packets[1]
        val offset = when {
            startsWith(c, "OpusTags") -> 8
            c.size > 7 && c[0] == 3.toByte() && ascii(c, 1, 6) == "vorbis" -> 7
            else -> -1
        }
        if (offset < 0) return null
        val vb = parseVorbisComments(c, offset) ?: return null
        val picB64 = vb.raw.firstOrNull { (k, _) -> isPictureKey(k) }?.second ?: return null
        val block = runCatching {
            Base64.decode(picB64, Base64.DEFAULT)
        }.getOrNull() ?: return null
        if (block.size < 32) return null
        val mimeLen = be32(block, 4)
        val descOff = 8 + mimeLen
        if (mimeLen < 0 || descOff + 4 > block.size) return null
        val descLen = be32(block, descOff)
        val dataLenOff = descOff + 4 + descLen + 16
        if (descLen < 0 || dataLenOff + 4 > block.size) return null
        val imgLen = be32(block, dataLenOff)
        val imgOff = dataLenOff + 4
        if (imgLen <= 0 || imgOff + imgLen > block.size) return null
        return block.copyOfRange(imgOff, imgOff + imgLen)
    }

    private fun extractChunkId3Artwork(
        raf: RandomAccessFile,
        len: Long,
        startPos: Long,
        bigEndian: Boolean
    ): ByteArray? {
        var pos = startPos
        while (pos + 8 <= len) {
            raf.seek(pos)
            val h = ByteArray(8)
            raf.readFully(h)
            val id = ascii(h, 0, 4)
            val size = if (bigEndian) {
                be32(h, 4).toLong() and 0xFFFFFFFFL
            } else {
                le32(h, 4).toLong() and 0xFFFFFFFFL
            }
            if (pos + 8 + size > len) break
            if (id == "ID3 " || id == "id3 ") {
                val tag = readId3v2(raf, pos + 8)
                val frame = tag?.frames?.firstOrNull { it.id == "APIC" || it.id == "PIC" } ?: return null
                return extractApicImageBytes(frame.raw, isV22 = tag.version == 2)
            }
            pos += 8 + size + (size and 1L)
        }
        return null
    }

    private fun extractApicImageBytes(rawFrame: ByteArray, isV22: Boolean): ByteArray? {
        val hdr = if (isV22) 6 else 10
        if (rawFrame.size <= hdr + 4) return null
        val payload = rawFrame.copyOfRange(hdr, rawFrame.size)
        val enc = u8(payload, 0)
        var p = 1
        if (isV22) {
            p += 3
        } else {
            while (p < payload.size && payload[p] != 0.toByte()) p++
            p++
        }
        if (p >= payload.size) return null
        p += 1
        val (_, afterDesc) = readTerminated(payload, p, enc)
        if (afterDesc >= payload.size) return null
        return payload.copyOfRange(afterDesc, payload.size)
    }

    fun fallbackFromSong(song: Song): SongTagData {
        val e = ArrayList<TagEntry>()
        fun add(key: String, v: String) {
            if (v.isNotBlank()) e.add(TagEntry(key, v.trim()))
        }
        add(TagKeys.TITLE, song.title)
        add(TagKeys.ARTIST, song.artist)
        add(TagKeys.ALBUM, song.album)
        add(TagKeys.ALBUMARTIST, song.albumArtist)
        add(TagKeys.COMPOSER, song.composer)
        add(TagKeys.GENRE, song.genre)
        if (song.year > 0) add(TagKeys.DATE, song.year.toString())
        if (song.trackNumber > 0) add(TagKeys.TRACKNUMBER, song.trackNumber.toString())
        if (song.discNumber > 0) add(TagKeys.DISCNUMBER, song.discNumber.toString())
        return SongTagData(song.formatLabel.ifBlank { "Audio" }, e, writable = false)
    }

    private fun readInternal(file: File): SongTagData? {
        if (!file.exists() || !file.canRead()) return null
        return RandomAccessFile(file, "r").use { raf ->
            val len = raf.length()
            if (len < 12) return@use null
            val head = ByteArray(12)
            raf.readFully(head)
            when {
                startsWith(head, "ID3") -> readId3Prefixed(raf, len, file)
                startsWith(head, "fLaC") -> readFlac(raf, len, 0L)
                startsWith(head, "OggS") -> readOgg(raf, len)
                ascii(head, 4, 4) == "ftyp" -> readMp4(raf, len)
                startsWith(head, "FORM") -> readAiff(raf, len)
                startsWith(head, "DSD ") -> readDsf(raf, len)
                startsWith(head, "RIFF") && ascii(head, 8, 4) == "WAVE" -> readWav(raf, len)
                AsfFormat.isAsf(head) -> AsfFormat.read(raf, len)
                startsWith(head, "wvpk") -> readApe(raf, len, "WV")
                startsWith(head, "MAC ") -> readApe(raf, len, "APE")
                startsWith(head, "MPCK") || startsWith(head, "MP+") -> readApe(raf, len, "MPC")
                isMpegSync(head) -> readMp3(raf, len, null, "MP3")
                else -> null
            }
        }
    }

    private fun readId3Prefixed(raf: RandomAccessFile, len: Long, file: File): SongTagData? {
        val tag = readId3v2(raf, 0L)
        if (tag == null) return null
        val after = tag.totalSize.toLong()
        if (after + 4 <= len) {
            val peek = ByteArray(4)
            raf.seek(after)
            raf.readFully(peek)
            if (startsWith(peek, "fLaC")) {
                val flac = readFlac(raf, len, after)
                if (flac != null && flac.entries.isNotEmpty()) return flac
                return flac?.copy(entries = tag.frames.flatMap { it.entries })
            }
        }
        val ext = file.extension.lowercase(Locale.ROOT)
        val name = if (ext.isBlank() || ext == "mp3" || ext == "mp2") "MP3" else ext.uppercase(Locale.ROOT)
        return readMp3(raf, len, tag, name)
    }

    private fun readMp3(raf: RandomAccessFile, len: Long, tagIn: Id3Tag?, name: String): SongTagData {
        val tag = tagIn
        val entries = ArrayList<TagEntry>()
        val writable = true
        var art = false
        if (tag != null) {
            tag.frames.forEach { entries.addAll(it.entries) }
            art = tag.hasArtwork
        }
        if (entries.isEmpty() && len >= 128) {
            val v1 = ByteArray(128)
            raf.seek(len - 128)
            raf.readFully(v1)
            if (startsWith(v1, "TAG")) {
                fun f(off: Int, n: Int) = String(v1, off, n, Charsets.ISO_8859_1).trimEnd('\u0000', ' ')
                val title = f(3, 30)
                val artist = f(33, 30)
                val album = f(63, 30)
                val year = f(93, 4)
                if (title.isNotEmpty()) entries.add(TagEntry(TagKeys.TITLE, title))
                if (artist.isNotEmpty()) entries.add(TagEntry(TagKeys.ARTIST, artist))
                if (album.isNotEmpty()) entries.add(TagEntry(TagKeys.ALBUM, album))
                if (year.isNotEmpty()) entries.add(TagEntry(TagKeys.DATE, year))
                val g = u8(v1, 127)
                if (g in ID3V1_GENRES.indices) entries.add(TagEntry(TagKeys.GENRE, ID3V1_GENRES[g]))
                if (v1[125] == 0.toByte() && u8(v1, 126) > 0) {
                    entries.add(TagEntry(TagKeys.TRACKNUMBER, u8(v1, 126).toString()))
                }
            }
        }
        return SongTagData(name, entries, writable, art)
    }

    private fun readFlac(raf: RandomAccessFile, len: Long, base: Long): SongTagData? {
        var pos = base + 4
        val entries = ArrayList<TagEntry>()
        var art = false
        while (pos + 4 <= len) {
            raf.seek(pos)
            val b = raf.read()
            val l = (raf.read() shl 16) or (raf.read() shl 8) or raf.read()
            if (b < 0 || l < 0) break
            val last = (b and 0x80) != 0
            val type = b and 0x7F
            val dataStart = pos + 4
            if (dataStart + l > len) break
            when (type) {
                4 -> if (l in 8..(8 * 1024 * 1024)) {
                    val d = ByteArray(l)
                    raf.readFully(d)
                    val vb = parseVorbisComments(d, 0)
                    if (vb != null) {
                        for ((k, v) in vb.raw) {
                            if (k.equals("YEAR", true) && vb.raw.any { it.first.equals("DATE", true) }) continue
                            if (isPictureKey(k)) {
                                art = true
                            } else {
                                entries.addAll(vorbisToEntries(k, v))
                            }
                        }
                    }
                }
                6 -> art = true
            }
            pos = dataStart + l
            if (last) break
        }
        return SongTagData("FLAC", entries, writable = true, hasArtwork = art)
    }

    private fun readOgg(raf: RandomAccessFile, len: Long): SongTagData? {
        val cap = minOf(len, 8L * 1024 * 1024).toInt()
        val buf = ByteArray(cap)
        raf.seek(0)
        raf.readFully(buf)
        val packets = ArrayList<ByteArray>()
        var cur = ByteArrayOutputStream()
        var p = 0
        var done = false
        while (!done && p + 27 <= cap && packets.size < 2) {
            if (ascii(buf, p, 4) != "OggS") break
            val nseg = u8(buf, p + 26)
            if (p + 27 + nseg > cap) break
            var dataPos = p + 27 + nseg
            for (s in 0 until nseg) {
                val seg = u8(buf, p + 27 + s)
                if (dataPos + seg > cap) {
                    done = true
                    break
                }
                cur.write(buf, dataPos, seg)
                dataPos += seg
                if (seg < 255) {
                    packets.add(cur.toByteArray())
                    cur = ByteArrayOutputStream()
                    if (packets.size >= 2) {
                        done = true
                        break
                    }
                }
            }
            p = dataPos
        }
        if (packets.isEmpty()) return null
        val id = packets[0]
        val isOpus = startsWith(id, "OpusHead")
        val isVorbis = id.size > 7 && id[0] == 1.toByte() && ascii(id, 1, 6) == "vorbis"
        val name = if (isOpus) "OPUS" else if (isVorbis) "OGG" else "OGG"
        val entries = ArrayList<TagEntry>()
        var art = false
        if (packets.size >= 2) {
            val c = packets[1]
            val offset = when {
                startsWith(c, "OpusTags") -> 8
                c.size > 7 && c[0] == 3.toByte() && ascii(c, 1, 6) == "vorbis" -> 7
                else -> -1
            }
            if (offset >= 0) {
                val vb = parseVorbisComments(c, offset)
                if (vb != null) {
                    for ((k, v) in vb.raw) {
                        // YEAR hanya cadangan untuk DATE, jangan tampil dua kali
                        if (k.equals("YEAR", true) && vb.raw.any { it.first.equals("DATE", true) }) continue
                        if (isPictureKey(k)) art = true else entries.addAll(vorbisToEntries(k, v))
                    }
                }
            }
        }
        return SongTagData(name, entries, writable = isOpus || isVorbis, hasArtwork = art)
    }

    private fun readAiff(raf: RandomAccessFile, len: Long): SongTagData {
        var pos = 12L
        var tag: Id3Tag? = null
        val legacy = ArrayList<TagEntry>()
        while (pos + 8 <= len) {
            raf.seek(pos)
            val h = ByteArray(8)
            raf.readFully(h)
            val id = ascii(h, 0, 4)
            val size = be32(h, 4).toLong() and 0xFFFFFFFFL
            if (pos + 8 + size > len) break
            if (id == "ID3 " || id == "id3 ") {
                tag = readId3v2(raf, pos + 8)
            } else {
                val key = when (id) {
                    "NAME" -> TagKeys.TITLE
                    "AUTH" -> TagKeys.ARTIST
                    "ANNO" -> TagKeys.COMMENT
                    "(c) " -> "COPYRIGHT"
                    else -> null
                }
                if (key != null && size in 1..65536) {
                    val d = ByteArray(size.toInt())
                    raf.readFully(d)
                    val t = String(d, Charsets.UTF_8).trimEnd('\u0000').trim()
                    if (t.isNotEmpty()) legacy.add(TagEntry(key, t))
                }
            }
            pos += 8 + size + (size and 1L)
        }
        val id3Entries = tag?.frames?.flatMap { it.entries } ?: emptyList()
        val keys = id3Entries.map { it.key }.toSet()
        val entries = id3Entries + legacy.filter { it.key !in keys }
        return SongTagData("AIFF", entries, writable = true, hasArtwork = tag?.hasArtwork ?: false)
    }

    private fun readWav(raf: RandomAccessFile, len: Long): SongTagData {
        var pos = 12L
        var tag: Id3Tag? = null
        val info = ArrayList<TagEntry>()
        val infoKeys = mapOf(
            "INAM" to TagKeys.TITLE, "IART" to TagKeys.ARTIST, "IPRD" to TagKeys.ALBUM,
            "ICMT" to TagKeys.COMMENT, "ICRD" to TagKeys.DATE, "IGNR" to TagKeys.GENRE,
            "ITRK" to TagKeys.TRACKNUMBER, "ICOP" to "COPYRIGHT", "ISFT" to "ENCODER"
        )
        while (pos + 8 <= len) {
            raf.seek(pos)
            val h = ByteArray(8)
            raf.readFully(h)
            val id = ascii(h, 0, 4)
            val size = le32(h, 4).toLong() and 0xFFFFFFFFL
            if (pos + 8 + size > len) break
            when {
                id == "id3 " || id == "ID3 " -> tag = readId3v2(raf, pos + 8)
                id == "LIST" && size in 4..(4L * 1024 * 1024) -> {
                    val d = ByteArray(size.toInt())
                    raf.readFully(d)
                    if (ascii(d, 0, 4) == "INFO") {
                        var q = 4
                        while (q + 8 <= d.size) {
                            val sid = ascii(d, q, 4)
                            val ssz = le32(d, q + 4)
                            if (ssz < 0 || q + 8 + ssz > d.size) break
                            val key = infoKeys[sid]
                            if (key != null) {
                                val t = String(d, q + 8, ssz, Charsets.UTF_8).trimEnd('\u0000').trim()
                                if (t.isNotEmpty()) info.add(TagEntry(key, t))
                            }
                            q += 8 + ssz + (ssz and 1)
                        }
                    }
                }
            }
            pos += 8 + size + (size and 1L)
        }
        val id3Entries = tag?.frames?.flatMap { it.entries } ?: emptyList()
        val keys = id3Entries.map { it.key }.toSet()
        val entries = id3Entries + info.filter { it.key !in keys }
        return SongTagData("WAV", entries, writable = true, hasArtwork = tag?.hasArtwork ?: false)
    }

    private fun readApe(raf: RandomAccessFile, len: Long, name: String): SongTagData {
        val tag = ApeFormat.readTag(raf, len)
        val entries = tag?.items?.flatMap { ApeFormat.itemEntries(it) } ?: emptyList()
        val art = tag?.items?.any { ((it.flags shr 1) and 3) == 1 } ?: false
        return SongTagData(name, entries, writable = true, hasArtwork = art)
    }

    private fun readDsf(raf: RandomAccessFile, len: Long): SongTagData {
        raf.seek(20)
        val p = ByteArray(8)
        raf.readFully(p)
        val ptr = (le32(p, 0).toLong() and 0xFFFFFFFFL) or (le32(p, 4).toLong() shl 32)
        val tag = if (ptr in 1 until len) readId3v2(raf, ptr) else null
        val entries = tag?.frames?.flatMap { it.entries } ?: emptyList()
        return SongTagData("DSF", entries, writable = true, hasArtwork = tag?.hasArtwork ?: false)
    }

    private fun findAtom(m: ByteArray, start: Int, end: Int, type: String): Pair<Int, Int>? {
        var p = start
        while (p + 8 <= end) {
            val size = be32(m, p)
            if (size < 8 || p + size > end) return null
            if (ascii(m, p + 4, 4) == type) return Pair(p + 8, p + size)
            p += size
        }
        return null
    }

    private fun readMp4(raf: RandomAccessFile, len: Long): SongTagData {
        var pos = 0L
        var moov: ByteArray? = null
        while (pos + 8 <= len) {
            raf.seek(pos)
            val h = ByteArray(8)
            raf.readFully(h)
            var size = be32(h, 0).toLong() and 0xFFFFFFFFL
            val type = ascii(h, 4, 4)
            var hdr = 8
            if (size == 1L) {
                val e = ByteArray(8)
                raf.readFully(e)
                size = be64(e, 0)
                hdr = 16
            } else if (size == 0L) {
                size = len - pos
            }
            if (size < hdr) break
            if (type == "moov") {
                val bodyLen = size - hdr
                if (bodyLen in 1..(48L * 1024 * 1024)) {
                    val b = ByteArray(bodyLen.toInt())
                    raf.readFully(b)
                    moov = b
                }
                break
            }
            pos += size
        }
        val m = moov ?: return SongTagData("M4A", emptyList(), writable = true)
        val udta = findAtom(m, 0, m.size, "udta")
        val meta = udta?.let { findAtom(m, it.first, it.second, "meta") }
        val ilst = meta?.let { findAtom(m, it.first + 4, it.second, "ilst") }
        if (ilst == null) return SongTagData("M4A", emptyList(), writable = true)
        val entries = ArrayList<TagEntry>()
        var art = false
        var p = ilst.first
        while (p + 8 <= ilst.second) {
            val size = be32(m, p)
            if (size < 8 || p + size > ilst.second) break
            val itemType = ascii(m, p + 4, 4)
            val bs = p + 8
            val be = p + size
            if (itemType == "covr") {
                art = true
            } else if (itemType == "----") {
                parseFreeform(m, bs, be, entries)
            } else {
                val data = findAtom(m, bs, be, "data")
                if (data != null) parseMp4Item(m, itemType, data.first, data.second, entries)
            }
            p += size
        }
        return SongTagData("M4A", entries, writable = true, hasArtwork = art)
    }

    private fun parseFreeform(m: ByteArray, s: Int, e: Int, out: MutableList<TagEntry>) {
        val nameAtom = findAtom(m, s, e, "name") ?: return
        val dataAtom = findAtom(m, s, e, "data") ?: return
        val name = String(m, nameAtom.first + 4, maxOf(0, nameAtom.second - nameAtom.first - 4), Charsets.UTF_8)
            .trim()
        if (name.isEmpty() || name.uppercase(Locale.ROOT).startsWith("ITUN")) return
        if (dataAtom.second - dataAtom.first <= 8) return
        val flags = be32(m, dataAtom.first) and 0xFFFFFF
        if (flags != 1) return
        val v = String(m, dataAtom.first + 8, dataAtom.second - dataAtom.first - 8, Charsets.UTF_8).trim()
        if (v.isNotEmpty()) out.add(TagEntry(TagKeys.normalize(name), v))
    }

    private fun parseMp4Item(m: ByteArray, type: String, s: Int, e: Int, out: MutableList<TagEntry>) {
        if (e - s < 8) return
        val flags = be32(m, s) and 0xFFFFFF
        val ps = s + 8
        val n = e - ps
        if (n <= 0) return
        fun text() = String(m, ps, n, Charsets.UTF_8).trim()
        when (type) {
            "trkn", "disk" -> {
                if (n >= 6) {
                    val num = (u8(m, ps + 2) shl 8) or u8(m, ps + 3)
                    val tot = (u8(m, ps + 4) shl 8) or u8(m, ps + 5)
                    val isTrack = type == "trkn"
                    if (num > 0) out.add(TagEntry(if (isTrack) TagKeys.TRACKNUMBER else TagKeys.DISCNUMBER, num.toString()))
                    if (tot > 0) out.add(TagEntry(if (isTrack) TagKeys.TRACKTOTAL else TagKeys.DISCTOTAL, tot.toString()))
                }
            }
            "gnre" -> if (n >= 2) {
                val idx = (u8(m, ps) shl 8) or u8(m, ps + 1)
                if (idx - 1 in ID3V1_GENRES.indices) out.add(TagEntry(TagKeys.GENRE, ID3V1_GENRES[idx - 1]))
            }
            "tmpo" -> if (n >= 2) {
                val bpm = (u8(m, ps) shl 8) or u8(m, ps + 1)
                if (bpm > 0) out.add(TagEntry("BPM", bpm.toString()))
            }
            "cpil" -> if (u8(m, ps + n - 1) != 0) out.add(TagEntry("COMPILATION", "1"))
            else -> {
                if (flags != 1) return
                val key = when (type) {
                    "\u00A9nam" -> TagKeys.TITLE
                    "\u00A9ART" -> TagKeys.ARTIST
                    "\u00A9alb" -> TagKeys.ALBUM
                    "aART" -> TagKeys.ALBUMARTIST
                    "\u00A9wrt" -> TagKeys.COMPOSER
                    "\u00A9gen" -> TagKeys.GENRE
                    "\u00A9day" -> TagKeys.DATE
                    "\u00A9cmt" -> TagKeys.COMMENT
                    "\u00A9lyr" -> TagKeys.LYRICS
                    "cprt" -> "COPYRIGHT"
                    "\u00A9too" -> "ENCODER"
                    "\u00A9grp" -> "GROUPING"
                    "desc" -> "DESCRIPTION"
                    "ldes" -> "LONGDESCRIPTION"
                    "\u00A9pub" -> "PUBLISHER"
                    "soal" -> "ALBUMSORT"
                    "soar" -> "ARTISTSORT"
                    "sonm" -> "TITLESORT"
                    "soaa" -> "ALBUMARTISTSORT"
                    "soco" -> "COMPOSERSORT"
                    else -> null
                }
                if (key != null) {
                    val v = text()
                    if (v.isNotEmpty()) out.add(TagEntry(key, v))
                }
            }
        }
    }
}
