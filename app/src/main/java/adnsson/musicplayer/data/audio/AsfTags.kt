package adnsson.musicplayer.data.audio

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Ekstensi yang tidak dibaca MediaStore dengan benar, jadi dibaca sendiri dari file. */
val SELF_PARSED_EXTENSIONS = setOf("ape", "wv", "wma")

private fun le(b: ByteArray): ByteBuffer = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)

private fun guid(hex: String): ByteArray =
    ByteArray(16) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

private fun bytes(size: Int, fill: ByteBuffer.() -> Unit): ByteArray =
    ByteArray(size).also { le(it).fill() }

private fun utf16(s: String): ByteArray = (s + "\u0000").toByteArray(Charsets.UTF_16LE)

private fun text(b: ByteArray): String = String(b, Charsets.UTF_16LE).substringBefore('\u0000').trim()

private fun ByteBuffer.take(n: Int): ByteArray {
    require(n in 0..remaining())
    return ByteArray(n).also { get(it) }
}

private fun ByteBuffer.u16(): Int = short.toInt() and 0xFFFF

/** Metadata ASF (WMA): baca tag, cover, durasi, dan tulis ulang objek header. */
internal object AsfFormat {
    private val HEADER = guid("3026B2758E66CF11A6D900AA0062CE6C")
    private val FILE_PROPERTIES = guid("A1DCAB8C47A9CF118EE400C00C205365")
    private val CONTENT = guid("3326B2758E66CF11A6D900AA0062CE6C")
    private val EXTENDED = guid("40A4D0D207E3D21197F000A0C95EA850")
    private val EXTENSION = guid("B503BF5F2EA9CF118EE300C00C205365")
    private val METADATA = guid("EACBF8C5AF5B77488467AA8C44FA4CCA")
    private val LIBRARY = guid("941C23449894D149A1411D134E457054")
    private val EXTENSION_RESERVED = guid("11D2D3ABBAA9CF118EE600C00C205365")

    private const val PICTURE = "WM/Picture"

    private val CONTENT_KEYS =
        listOf(TagKeys.TITLE, TagKeys.ARTIST, "COPYRIGHT", TagKeys.COMMENT, "RATING")

    private val NAMES = mapOf(
        TagKeys.ALBUM to "WM/AlbumTitle", TagKeys.ALBUMARTIST to "WM/AlbumArtist",
        TagKeys.COMPOSER to "WM/Composer", TagKeys.GENRE to "WM/Genre",
        TagKeys.DATE to "WM/Year", TagKeys.TRACKNUMBER to "WM/TrackNumber",
        TagKeys.DISCNUMBER to "WM/PartOfSet", TagKeys.LYRICS to "WM/Lyrics",
        "PUBLISHER" to "WM/Publisher", "ISRC" to "WM/ISRC", "BPM" to "WM/BeatsPerMinute",
        "CONDUCTOR" to "WM/Conductor", "LYRICIST" to "WM/Writer",
        "SUBTITLE" to "WM/SubTitle", "MOOD" to "WM/Mood"
    )

    private class Obj(val id: ByteArray, var data: ByteArray)

    /** Satu atribut; `language`/`stream` hanya dipakai objek Metadata dan Library. */
    private class Attr(val name: String, val type: Int, val value: ByteArray, val language: Int = 0, val stream: Int = 0)

    private class Header(val size: Long, val objects: MutableList<Obj>)

    fun isAsf(head: ByteArray): Boolean = head.size >= 12 && head.copyOf(12).contentEquals(HEADER.copyOf(12))

    private fun children(data: ByteArray): MutableList<Obj> {
        val out = mutableListOf<Obj>()
        val b = le(data)
        while (b.remaining() >= 24) {
            val id = b.take(16)
            val size = b.long
            require(size >= 24 && size - 24 <= b.remaining())
            out.add(Obj(id, b.take((size - 24).toInt())))
        }
        return out
    }

    private fun readHeader(raf: RandomAccessFile, len: Long): Header? {
        if (len < 30) return null
        val head = ByteArray(30)
        raf.seek(0)
        raf.readFully(head)
        if (!isAsf(head)) return null
        val size = le(head).getLong(16)
        if (size < 30 || size > minOf(len, 48L shl 20)) return null
        val body = ByteArray((size - 30).toInt())
        raf.readFully(body)
        return Header(size, children(body))
    }

    private fun extensionChildren(header: Header): MutableList<Obj> {
        val ext = header.objects.firstOrNull { it.id.contentEquals(EXTENSION) } ?: return mutableListOf()
        val b = le(ext.data)
        b.position(18)
        return children(b.take(b.int))
    }

    private fun parseExtended(data: ByteArray): List<Attr> {
        val b = le(data)
        return List(b.u16()) {
            val name = text(b.take(b.u16()))
            val type = b.u16()
            Attr(name, type, b.take(b.u16()))
        }
    }

    private fun parseRecords(data: ByteArray): List<Attr> {
        val b = le(data)
        return List(b.u16()) {
            val language = b.u16()
            val stream = b.u16()
            val nameLength = b.u16()
            val type = b.u16()
            val valueLength = b.int
            val name = text(b.take(nameLength))
            Attr(name, type, b.take(valueLength), language, stream)
        }
    }

    private fun attributes(header: Header): List<Attr> {
        val out = mutableListOf<Attr>()
        header.objects.filter { it.id.contentEquals(EXTENDED) }.forEach { out += parseExtended(it.data) }
        extensionChildren(header)
            .filter { it.id.contentEquals(LIBRARY) || it.id.contentEquals(METADATA) }
            .forEach { out += parseRecords(it.data) }
        return out
    }

    private fun keyOf(name: String): String? = NAMES.entries.firstOrNull { it.value.equals(name, true) }?.key
        ?: if (name.startsWith("WM/", true) || name.startsWith("WMFSDK", true) || name == "IsVBR") null
        else TagKeys.normalize(name)

    private fun entriesOf(attr: Attr): List<TagEntry> {
        val key = keyOf(attr.name) ?: return emptyList()
        val value = when (attr.type) {
            0 -> text(attr.value)
            3 -> if (attr.value.size >= 4) le(attr.value).int.toString() else ""
            5 -> if (attr.value.size >= 2) le(attr.value).u16().toString() else ""
            else -> ""
        }
        return vorbisToEntries(key, value)
    }

    private fun contentEntries(header: Header): List<TagEntry> {
        val data = header.objects.firstOrNull { it.id.contentEquals(CONTENT) }?.data ?: return emptyList()
        val b = le(data)
        val lengths = IntArray(5) { b.u16() }
        return lengths.indices.mapNotNull { i ->
            val value = text(b.take(lengths[i]))
            if (value.isEmpty()) null else TagEntry(CONTENT_KEYS[i], value)
        }
    }

    fun read(raf: RandomAccessFile, len: Long): SongTagData? {
        val header = readHeader(raf, len) ?: return null
        val attrs = attributes(header)
        val entries = (contentEntries(header) + attrs.flatMap { entriesOf(it) }).distinct()
        return SongTagData("WMA", entries, writable = true, hasArtwork = attrs.any { it.name == PICTURE })
    }

    fun artwork(raf: RandomAccessFile, len: Long): ByteArray? {
        val header = readHeader(raf, len) ?: return null
        val pictures = attributes(header).filter { it.name == PICTURE && it.value.size > 9 }
        val value = (pictures.firstOrNull { it.value[0] == 3.toByte() } ?: pictures.firstOrNull())?.value
            ?: return null
        var p = 5
        repeat(2) { // MIME lalu deskripsi, masing-masing UTF-16 berakhiran 00 00
            while (p + 1 < value.size && (value[p] != 0.toByte() || value[p + 1] != 0.toByte())) p += 2
            p += 2
        }
        val size = le(value).getInt(1)
        return if (size > 0 && p + size <= value.size) value.copyOfRange(p, p + size) else null
    }

    fun durationMs(raf: RandomAccessFile, len: Long): Long {
        val props = readHeader(raf, len)?.objects?.firstOrNull { it.id.contentEquals(FILE_PROPERTIES) }
            ?: return 0L
        val b = le(props.data)
        return maxOf(0L, b.getLong(40) / 10_000 - b.getLong(56))
    }

    private fun contentObject(values: List<String>): Obj {
        val parts = values.map { if (it.isEmpty()) ByteArray(0) else utf16(it.take(32000)) }
        return Obj(CONTENT, bytes(10) { parts.forEach { putShort(it.size.toShort()) } } +
            parts.fold(ByteArray(0)) { acc, p -> acc + p })
    }

    private fun countBytes(n: Int) = bytes(2) { putShort(n.toShort()) }

    private fun extendedObject(attrs: List<Attr>): Obj {
        val out = ByteArrayOutputStream()
        out.write(countBytes(attrs.size))
        for (a in attrs) {
            val name = utf16(a.name)
            out.write(countBytes(name.size))
            out.write(name)
            out.write(bytes(4) { putShort(a.type.toShort()); putShort(a.value.size.toShort()) })
            out.write(a.value)
        }
        return Obj(EXTENDED, out.toByteArray())
    }

    private fun recordsObject(id: ByteArray, attrs: List<Attr>): Obj {
        val out = ByteArrayOutputStream()
        out.write(countBytes(attrs.size))
        for (a in attrs) {
            val name = utf16(a.name)
            out.write(bytes(12) {
                putShort(a.language.toShort()); putShort(a.stream.toShort())
                putShort(name.size.toShort()); putShort(a.type.toShort()); putInt(a.value.size)
            })
            out.write(name)
            out.write(a.value)
        }
        return Obj(id, out.toByteArray())
    }

    private fun serialize(objects: List<Obj>): ByteArray {
        val out = ByteArrayOutputStream()
        for (o in objects) {
            out.write(o.id)
            out.write(bytes(8) { putLong(o.data.size + 24L) })
            out.write(o.data)
        }
        return out.toByteArray()
    }

    private fun replace(list: MutableList<Obj>, new: Obj) {
        val i = list.indexOfFirst { it.id.contentEquals(new.id) }
        if (i >= 0) list[i] = new else list.add(new)
    }

    fun plan(
        raf: RandomAccessFile,
        len: Long,
        changesIn: Map<String, String>,
        artwork: ArtworkPayload?
    ): List<PatchOp>? {
        val header = readHeader(raf, len) ?: return null
        val current = HashMap<String, String>()
        (contentEntries(header) + attributes(header).flatMap { entriesOf(it) })
            .forEach { current.putIfAbsent(it.key, it.value) }
        val changes = completeTagPairs(changesIn, current)

        fun affected(a: Attr): Boolean {
            if (a.name == PICTURE) return artwork != null
            if (a.name.equals("WM/Track", true)) return TagKeys.TRACKNUMBER in changes
            return entriesOf(a).any { it.key in changes }
        }

        val content = CONTENT_KEYS.map { key ->
            changes[key]?.trim() ?: contentEntries(header).firstOrNull { it.key == key }?.value.orEmpty()
        }

        val added = mutableListOf<Attr>()
        fun pair(number: String, total: String) {
            if (number !in changes && total !in changes) return
            val n = changes[number].orEmpty().trim()
            val t = changes[total].orEmpty().trim()
            if (n.isNotEmpty()) added.add(Attr(NAMES.getValue(number), 0, utf16(if (t.isEmpty()) n else "$n/$t")))
        }
        pair(TagKeys.TRACKNUMBER, TagKeys.TRACKTOTAL)
        pair(TagKeys.DISCNUMBER, TagKeys.DISCTOTAL)
        val paired = setOf(TagKeys.TRACKNUMBER, TagKeys.TRACKTOTAL, TagKeys.DISCNUMBER, TagKeys.DISCTOTAL)
        for ((key, raw) in changes) {
            val value = raw.trim()
            if (value.isEmpty() || key in paired || key in CONTENT_KEYS || key.startsWith("URL_")) continue
            added.add(Attr(NAMES[key] ?: key, 0, utf16(value)))
        }

        val extended = header.objects.filter { it.id.contentEquals(EXTENDED) }
            .flatMap { parseExtended(it.data) }.filterNot { affected(it) } +
            added.filter { it.value.size <= 0xFFFF }

        val extension = extensionChildren(header)
        val metadata = extension.filter { it.id.contentEquals(METADATA) }.flatMap { parseRecords(it.data) }
        val library = extension.filter { it.id.contentEquals(LIBRARY) }
            .flatMap { parseRecords(it.data) }.filterNot { affected(it) }.toMutableList()
        library += added.filter { it.value.size > 0xFFFF }
        if (artwork != null && artwork.bytes.isNotEmpty()) {
            val value = byteArrayOf(3) + bytes(4) { putInt(artwork.bytes.size) } +
                utf16(artwork.mimeType) + utf16("") + artwork.bytes
            library.add(Attr(PICTURE, 1, value))
        }
        replace(extension, recordsObject(LIBRARY, library))
        if (metadata.isNotEmpty()) {
            replace(extension, recordsObject(METADATA, metadata.filterNot { affected(it) }))
        }

        val objects = header.objects
        replace(objects, contentObject(content))
        replace(objects, extendedObject(extended))
        val extensionData = serialize(extension)
        replace(
            objects,
            Obj(EXTENSION, EXTENSION_RESERVED + bytes(6) { putShort(6); putInt(extensionData.size) } + extensionData)
        )

        // Ukuran file di File Properties harus mengikuti ukuran header baru.
        val newSize = 30L + objects.sumOf { it.data.size + 24L }
        objects.firstOrNull { it.id.contentEquals(FILE_PROPERTIES) }?.let {
            le(it.data).putLong(16, len - header.size + newSize)
        }
        val head = HEADER + bytes(14) { putLong(newSize); putInt(objects.size); put(1); put(2) }
        return listOf(PatchOp.Bytes(head + serialize(objects)), PatchOp.Copy(header.size, len))
    }
}

/** Durasi APE, WavPack, dan WMA langsung dari header; 0 jika tidak terbaca. */
fun selfParsedDurationMs(file: File): Long = runCatching {
    RandomAccessFile(file, "r").use { raf ->
        val head = ByteArray(32)
        raf.readFully(head)
        val b = le(head)
        when {
            AsfFormat.isAsf(head) -> AsfFormat.durationMs(raf, raf.length())
            startsWith(head, "wvpk") -> {
                val rates = intArrayOf(
                    6000, 8000, 9600, 11025, 12000, 16000, 22050, 24000,
                    32000, 44100, 48000, 64000, 88200, 96000, 192000
                )
                val rate = rates.getOrNull((b.getInt(24) ushr 23) and 0xF) ?: return@use 0L
                val low = b.getInt(12).toLong() and 0xFFFFFFFFL
                if (low == 0xFFFFFFFFL) 0L
                else (low + ((head[11].toLong() and 0xFF) shl 32)) * 1000 / rate
            }
            startsWith(head, "MAC ") && b.getShort(4) >= 3980 -> {
                val data = ByteArray(24)
                raf.seek(b.getInt(8).toLong())
                raf.readFully(data)
                val h = le(data)
                val frames = h.getInt(12)
                val rate = h.getInt(20)
                if (frames <= 0 || rate <= 0) 0L
                else ((frames - 1L) * h.getInt(4) + h.getInt(8)) * 1000 / rate
            }
            else -> 0L
        }
    }
}.getOrDefault(0L)
