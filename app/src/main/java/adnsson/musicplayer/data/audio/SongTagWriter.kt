package adnsson.musicplayer.data.audio

import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.io.RandomAccessFile
import java.util.Locale

data class ArtworkPayload(
    val bytes: ByteArray,
    val mimeType: String = "image/jpeg"
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ArtworkPayload) return false
        return mimeType == other.mimeType && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int = 31 * mimeType.hashCode() + bytes.contentHashCode()
}

internal sealed class PatchOp {
    abstract val size: Long

    class Copy(val start: Long, val end: Long) : PatchOp() {
        override val size: Long get() = end - start
    }

    class Bytes(val data: ByteArray) : PatchOp() {
        override val size: Long get() = data.size.toLong()
    }

    class OggRenumber(val start: Long, val end: Long, val serial: Int, val delta: Int) : PatchOp() {
        override val size: Long get() = end - start
    }
}

internal fun completeTagPairs(changes: Map<String, String>, current: Map<String, String>): Map<String, String> {
    val eff = LinkedHashMap(changes)
    fun pair(a: String, b: String) {
        if (eff.containsKey(a) || eff.containsKey(b)) {
            if (!eff.containsKey(a)) eff[a] = current[a].orEmpty()
            if (!eff.containsKey(b)) eff[b] = current[b].orEmpty()
        }
    }
    pair(TagKeys.TRACKNUMBER, TagKeys.TRACKTOTAL)
    pair(TagKeys.DISCNUMBER, TagKeys.DISCTOTAL)
    return eff
}

private fun isPairKey(k: String): Boolean =
    k == TagKeys.TRACKNUMBER || k == TagKeys.TRACKTOTAL || k == TagKeys.DISCNUMBER || k == TagKeys.DISCTOTAL

internal object PictureBlockCodec {
    fun buildFlacPictureBlock(
        imageBytes: ByteArray,
        mimeType: String,
        pictureType: Int = 3,
        description: String = ""
    ): ByteArray {
        val mime = mimeType.ifBlank { "image/jpeg" }.toByteArray(Charsets.US_ASCII)
        val desc = description.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream(32 + mime.size + desc.size + imageBytes.size)
        out.write(toBe32(pictureType))
        out.write(toBe32(mime.size))
        out.write(mime)
        out.write(toBe32(desc.size))
        out.write(desc)
        out.write(toBe32(0))
        out.write(toBe32(0))
        out.write(toBe32(0))
        out.write(toBe32(0))
        out.write(toBe32(imageBytes.size))
        out.write(imageBytes)
        return out.toByteArray()
    }

    fun encodeBase64(imageBytes: ByteArray, mimeType: String): String {
        val block = buildFlacPictureBlock(imageBytes, mimeType)
        return android.util.Base64.encodeToString(block, android.util.Base64.NO_WRAP)
    }
}

object SongTagWriter {
    private const val TAG = "MusicPlayer.SongTags"
    private const val BUF = 256 * 1024

    fun write(
        file: File,
        changes: Map<String, String>,
        backupDir: File? = null,
        artwork: ArtworkPayload? = null
    ): TagWriteOutcome {
        if (changes.isEmpty() && artwork == null) return TagWriteOutcome.OK
        if (!file.exists() || !file.canWrite()) return TagWriteOutcome.ERROR

        return try {
            writeInternal(file, changes, backupDir, artwork)
        } catch (e: Exception) {
            android.util.Log.w(TAG, "Gagal menulis tag", e)
            TagWriteOutcome.ERROR
        }
    }

    private fun writeInternal(
        file: File,
        changes: Map<String, String>,
        backupDir: File?,
        artwork: ArtworkPayload?
    ): TagWriteOutcome {
        if (changes.isEmpty() && artwork == null) return TagWriteOutcome.OK
        if (!file.exists() || !file.canWrite()) return TagWriteOutcome.ERROR
        val srcLen = file.length()
        val ops: List<PatchOp> = RandomAccessFile(file, "r").use { raf ->
            planFor(raf, srcLen, changes, artwork)
        } ?: run {
            android.util.Log.w(TAG, "planFor null (UNSUPPORTED) untuk ${file.name}, artwork=${artwork?.bytes?.size ?: 0}")
            return TagWriteOutcome.UNSUPPORTED
        }
        val dir = file.parentFile ?: return TagWriteOutcome.ERROR
        val neededSpace = srcLen + 8L * 1024 * 1024 + (artwork?.bytes?.size ?: 0)
        if (dir.usableSpace < neededSpace) return TagWriteOutcome.ERROR

        val tmp = File(dir, "." + file.name + ".tagtmp")
        try {
            RandomAccessFile(file, "r").use { src ->
                FileOutputStream(tmp).use { fos ->
                    val out = BufferedOutputStream(fos, BUF)
                    for (op in ops) writeOp(src, out, op)
                    out.flush()
                    fos.fd.sync()
                }
            }
            val expected = ops.sumOf { it.size }
            if (tmp.length() != expected) {
                android.util.Log.w(TAG, "Ukuran tmp tidak sesuai untuk ${file.name}: ${tmp.length()} != $expected")
                return TagWriteOutcome.ERROR
            }
            if (!verify(tmp, changes, artwork)) {
                val readBack = SongTagReader.read(tmp)
                android.util.Log.w(
                    TAG,
                    "Verify gagal untuk ${file.name}: artReq=${artwork?.bytes?.size ?: 0}, " +
                        "container=${readBack?.container}, hasArtwork=${readBack?.hasArtwork}"
                )
                return TagWriteOutcome.ERROR
            }

            val backup = if (backupDir != null) makeBackup(file, backupDir) else null
            try {
                tmp.inputStream().use { input ->
                    FileOutputStream(file).use { out ->
                        input.copyTo(out, BUF)
                        out.fd.sync()
                    }
                }
                if (file.length() != expected || !verify(file, changes, artwork)) {
                    throw IOException("Verifikasi akhir gagal")
                }
            } catch (e: Exception) {
                android.util.Log.w(TAG, "Menimpa file gagal, memulihkan dari backup", e)
                if (backup != null) restoreBackup(backup, file)
                return TagWriteOutcome.ERROR
            }
            return TagWriteOutcome.OK
        } finally {
            tmp.delete()
        }
    }

    private fun planFor(
        raf: RandomAccessFile,
        len: Long,
        changes: Map<String, String>,
        artwork: ArtworkPayload?
    ): List<PatchOp>? {
        if (len < 12) return null
        val head = ByteArray(12)
        raf.seek(0)
        raf.readFully(head)
        return when {
            startsWith(head, "ID3") -> {
                val tag = readId3v2(raf, 0L) ?: return null
                val after = tag.totalSize.toLong()
                var isFlac = false
                if (after + 4 <= len) {
                    val peek = ByteArray(4)
                    raf.seek(after)
                    raf.readFully(peek)
                    isFlac = startsWith(peek, "fLaC")
                }
                if (isFlac) planFlac(raf, len, after, changes, artwork) else planMp3(raf, len, changes, true, artwork)
            }
            startsWith(head, "fLaC") -> planFlac(raf, len, 0L, changes, artwork)
            startsWith(head, "OggS") -> OggTagWriter.plan(raf, len, changes, artwork)
            ascii(head, 4, 4) == "ftyp" -> Mp4TagWriter.plan(raf, len, changes, artwork)
            startsWith(head, "RIFF") && ascii(head, 8, 4) == "WAVE" -> RiffTagWriter.planWav(raf, len, changes, artwork)
            startsWith(head, "FORM") -> RiffTagWriter.planAiff(raf, len, changes, artwork)
            startsWith(head, "DSD ") -> RiffTagWriter.planDsf(raf, len, changes, artwork)
            AsfFormat.isAsf(head) -> AsfFormat.plan(raf, len, changes, artwork)
            startsWith(head, "wvpk") || startsWith(head, "MAC ") ||
                startsWith(head, "MPCK") || startsWith(head, "MP+") -> ApeFormat.plan(raf, len, changes, artwork)
            isMpegSync(head) -> planMp3(raf, len, changes, false, artwork)
            else -> null
        }
    }

    private fun planMp3(
        raf: RandomAccessFile,
        len: Long,
        changes: Map<String, String>,
        hasId3: Boolean,
        artwork: ArtworkPayload?
    ): List<PatchOp>? {
        val tag = if (hasId3) readId3v2(raf, 0L) else null
        if (hasId3 && tag == null) return null
        val padding = if (artwork != null && artwork.bytes.isNotEmpty()) 2048 else 512
        val newTag = Id3Editor.build(tag, changes, padding, artwork) ?: return null
        val oldTotal = tag?.totalSize?.toLong() ?: 0L
        return listOf(PatchOp.Bytes(newTag), PatchOp.Copy(oldTotal, len))
    }

    private fun planFlac(
        raf: RandomAccessFile,
        len: Long,
        base: Long,
        changesIn: Map<String, String>,
        artwork: ArtworkPayload?
    ): List<PatchOp>? {
        var pos = base + 4
        val blocks = ArrayList<Pair<Int, ByteArray>>()
        var commentIndex = -1
        var vendor = "adnsson.musicplayer"
        var rawComments: List<Pair<String, String>> = emptyList()
        var reachedLast = false
        while (pos + 4 <= len) {
            raf.seek(pos)
            val b = raf.read()
            val l = (raf.read() shl 16) or (raf.read() shl 8) or raf.read()
            if (b < 0 || l < 0) return null
            val last = (b and 0x80) != 0
            val type = b and 0x7F
            val dataStart = pos + 4
            if (dataStart + l > len || l > 64 * 1024 * 1024) return null
            val data = ByteArray(l)
            raf.readFully(data)
            when (type) {
                1 -> { /* padding dibuang, dibuat ulang di akhir */ }
                6 -> if (artwork == null) blocks.add(Pair(type, data))
                4 -> if (commentIndex < 0) {
                    val vb = parseVorbisComments(data, 0) ?: return null
                    vendor = vb.vendor
                    rawComments = vb.raw
                    commentIndex = blocks.size
                    blocks.add(Pair(4, ByteArray(0)))
                } else {
                    blocks.add(Pair(type, data))
                }
                else -> blocks.add(Pair(type, data))
            }
            pos = dataStart + l
            if (last) {
                reachedLast = true
                break
            }
        }
        if (!reachedLast) return null
        val audioStart = pos

        val current = HashMap<String, String>()
        for ((k, v) in rawComments) {
            vorbisToEntries(k, v).forEach { if (!current.containsKey(it.key)) current[it.key] = it.value }
        }
        val changes = completeTagPairs(changesIn, current)
        val affected = changes.keys
        val kept = rawComments.filter { (k, v) ->
            if (isPictureKey(k)) return@filter artwork == null
            val keys = vorbisToEntries(k, v).map { it.key }
            val normalized = TagKeys.normalize(k)
            !(normalized in affected || keys.any { it in affected })
        }
        val finalComments = ArrayList<Pair<String, String>>(kept)
        for ((k, v) in changes) {
            val value = v.trim()
            if (value.isEmpty()) continue
            val rawKey = sanitizeVorbisKey(k)
            if (rawKey.isEmpty()) continue
            finalComments.add(Pair(rawKey, value))
        }
        SongTagWriter.addYearTag(finalComments, changes)
        val commentBlock = buildVorbisBlock(vendor, finalComments)
        if (commentBlock.size >= (1 shl 24)) return null
        if (commentIndex >= 0) {
            blocks[commentIndex] = Pair(4, commentBlock)
        } else {
            commentIndex = minOf(1, blocks.size)
            blocks.add(commentIndex, Pair(4, commentBlock))
        }

        if (artwork != null && artwork.bytes.isNotEmpty()) {
            val picBlock = PictureBlockCodec.buildFlacPictureBlock(artwork.bytes, artwork.mimeType)
            if (picBlock.size < (1 shl 24)) {
                blocks.add(minOf(commentIndex + 1, blocks.size), Pair(6, picBlock))
            }
        }

        val out = ByteArrayOutputStream()
        if (base > 0) {
            raf.seek(0)
            val prefix = ByteArray(base.toInt())
            raf.readFully(prefix)
            out.write(prefix)
        }
        out.write("fLaC".toByteArray(Charsets.US_ASCII))
        for ((type, data) in blocks) writeFlacBlock(out, type, data, last = false)
        writeFlacBlock(out, 1, ByteArray(1024), last = true)
        return listOf(PatchOp.Bytes(out.toByteArray()), PatchOp.Copy(audioStart, len))
    }

    private fun writeFlacBlock(out: ByteArrayOutputStream, type: Int, data: ByteArray, last: Boolean) {
        out.write((if (last) 0x80 else 0) or (type and 0x7F))
        out.write((data.size shr 16) and 0xFF)
        out.write((data.size shr 8) and 0xFF)
        out.write(data.size and 0xFF)
        out.write(data)
    }

    // Pemindai Android membaca tahun Vorbis dari YEAR, jadi tulis bersama DATE
    internal fun addYearTag(out: MutableList<Pair<String, String>>, changes: Map<String, String>) {
        val year = changes[TagKeys.DATE]?.trim()?.take(4).orEmpty()
        if (year.isNotEmpty()) out.add(Pair("YEAR", year))
    }

    internal fun sanitizeVorbisKey(k: String): String =
        k.filter { it.code in 0x20..0x7D && it != '=' }.trim()

    internal fun le32Bytes(v: Int): ByteArray = byteArrayOf(
        (v and 0xFF).toByte(),
        ((v shr 8) and 0xFF).toByte(),
        ((v shr 16) and 0xFF).toByte(),
        ((v shr 24) and 0xFF).toByte()
    )

    internal fun buildVorbisBlock(vendor: String, comments: List<Pair<String, String>>): ByteArray {
        val out = ByteArrayOutputStream()
        val vb = vendor.toByteArray(Charsets.UTF_8)
        out.write(le32Bytes(vb.size))
        out.write(vb)
        out.write(le32Bytes(comments.size))
        for ((k, v) in comments) {
            val e = "$k=$v".toByteArray(Charsets.UTF_8)
            out.write(le32Bytes(e.size))
            out.write(e)
        }
        return out.toByteArray()
    }

    private fun writeOp(src: RandomAccessFile, out: OutputStream, op: PatchOp) {
        when (op) {
            is PatchOp.Bytes -> out.write(op.data)
            is PatchOp.Copy -> copyRange(src, out, op.start, op.end)
            is PatchOp.OggRenumber -> OggTagWriter.renumber(src, out, op)
        }
    }

    private fun copyRange(src: RandomAccessFile, out: OutputStream, start: Long, end: Long) {
        src.seek(start)
        var remaining = end - start
        val buf = ByteArray(BUF)
        while (remaining > 0) {
            val n = src.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
            if (n < 0) throw IOException("EOF tak terduga")
            out.write(buf, 0, n)
            remaining -= n
        }
    }

    private fun sameValue(key: String, actualRaw: String, wantRaw: String): Boolean {
        val a = actualRaw.replace("\r\n", "\n").trim()
        val w = wantRaw.replace("\r\n", "\n").trim()
        if (a == w) return true
        val an = a.toLongOrNull()
        val wn = w.toLongOrNull()
        if (an != null && wn != null && an == wn) return true
        if ((key == TagKeys.DATE || key == "ORIGINALDATE") && a.length >= 4 && w.startsWith(a)) return true
        return false
    }

    private fun verify(
        file: File,
        changes: Map<String, String>,
        artwork: ArtworkPayload? = null
    ): Boolean {
        val data = SongTagReader.read(file) ?: return false
        if (artwork != null && data.hasArtwork != artwork.bytes.isNotEmpty()) {
            return false
        }
        val byKey = HashMap<String, MutableList<String>>()
        for (e in data.entries) byKey.getOrPut(e.key) { mutableListOf() }.add(e.value)
        val trackBlank = changes.containsKey(TagKeys.TRACKNUMBER) && changes[TagKeys.TRACKNUMBER].orEmpty().isBlank()
        val discBlank = changes.containsKey(TagKeys.DISCNUMBER) && changes[TagKeys.DISCNUMBER].orEmpty().isBlank()
        for ((k, v) in changes) {
            if (k.startsWith("URL_")) continue
            if (k == TagKeys.TRACKTOTAL && trackBlank) continue
            if (k == TagKeys.DISCTOTAL && discBlank) continue
            val actual = byKey[k].orEmpty()
            val want = v.trim()
            if (want.isEmpty()) {
                if (actual.isNotEmpty()) return false
            } else if (actual.none { sameValue(k, it, want) }) {
                return false
            }
        }
        return true
    }

    private fun makeBackup(file: File, dir: File): File? = try {
        dir.mkdirs()
        if (dir.usableSpace < file.length() + 1024L * 1024) {
            null
        } else {
            val b = File(dir, "last_tag_backup.bin")
            file.inputStream().use { input ->
                FileOutputStream(b).use { out -> input.copyTo(out, BUF) }
            }
            File(dir, "last_tag_backup.txt").writeText(file.absolutePath)
            b
        }
    } catch (_: Exception) {
        null
    }

    private fun restoreBackup(backup: File, target: File) {
        try {
            backup.inputStream().use { input ->
                FileOutputStream(target).use { out ->
                    input.copyTo(out, BUF)
                    out.fd.sync()
                }
            }
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Gagal memulihkan backup: ${backup.absolutePath}", e)
        }
    }
}

internal object Id3Editor {

    fun build(
        tag: Id3Tag?,
        changesIn: Map<String, String>,
        padding: Int,
        artwork: ArtworkPayload? = null,
        defaultVersion: Int = 4
    ): ByteArray? {
        var version = tag?.version ?: defaultVersion
        var frames: List<Id3FrameInfo> = tag?.frames ?: emptyList()
        if (tag != null) {
            if (tag.version == 2) {
                version = 3
                frames = frames.mapNotNull { convertV22(it) }
            } else if (tag.version == 4 && (tag.flags and 0x80) != 0) {
                frames = frames.map { normalizeUnsynced(it) }
            }
        }

        val current = HashMap<String, String>()
        frames.forEach { f -> f.entries.forEach { e -> if (!current.containsKey(e.key)) current[e.key] = e.value } }
        val changes = completeTagPairs(changesIn, current)
        val affected = changes.keys

        val body = ByteArrayOutputStream()
        for (f in frames) {
            if (artwork != null && (f.id == "APIC" || f.id == "PIC")) continue
            val hit = f.entries.any { it.key in affected } || idKeys(f.id).any { it in affected }
            if (!hit) body.write(f.raw)
        }

        fun finalValue(k: String): String =
            if (changes.containsKey(k)) changes[k].orEmpty() else current[k].orEmpty()

        fun pairFrame(id: String, a: String, b: String) {
            if (!(changes.containsKey(a) || changes.containsKey(b))) return
            val n = finalValue(a).trim()
            val t = finalValue(b).trim()
            if (n.isEmpty()) return
            body.write(textFrame(id, if (t.isEmpty()) n else "$n/$t", version))
        }
        pairFrame("TRCK", TagKeys.TRACKNUMBER, TagKeys.TRACKTOTAL)
        pairFrame("TPOS", TagKeys.DISCNUMBER, TagKeys.DISCTOTAL)

        for ((k, v) in changes) {
            if (isPairKey(k)) continue
            val value = v.trim()
            if (value.isEmpty()) continue
            val frame = frameForKey(k, value, version) ?: continue
            body.write(frame)
        }

        if (artwork != null && artwork.bytes.isNotEmpty()) {
            body.write(apicFrame(artwork.bytes, artwork.mimeType, version))
        }

        val bodyBytes = body.toByteArray()
        val out = ByteArrayOutputStream(10 + bodyBytes.size + padding)
        out.write("ID3".toByteArray(Charsets.US_ASCII))
        out.write(version)
        out.write(0)
        out.write(0)
        out.write(toSynchsafe(bodyBytes.size + padding))
        out.write(bodyBytes)
        out.write(ByteArray(padding))
        return out.toByteArray()
    }

    private fun apicFrame(bytes: ByteArray, mimeType: String, version: Int): ByteArray {
        val mime = mimeType.ifBlank { "image/jpeg" }.toByteArray(Charsets.ISO_8859_1)
        val payload = ByteArrayOutputStream(mime.size + bytes.size + 4)
        payload.write(0)
        payload.write(mime)
        payload.write(0)
        payload.write(3)
        payload.write(0)
        payload.write(bytes)
        return frame("APIC", payload.toByteArray(), version)
    }

    private fun idKeys(id: String): List<String> = when (id) {
        "TRCK" -> listOf(TagKeys.TRACKNUMBER, TagKeys.TRACKTOTAL)
        "TPOS" -> listOf(TagKeys.DISCNUMBER, TagKeys.DISCTOTAL)
        "TDRC", "TYER" -> listOf(TagKeys.DATE)
        "TDOR", "TORY" -> listOf("ORIGINALDATE")
        "USLT" -> listOf(TagKeys.LYRICS)
        else -> TEXT_FRAME_KEYS[id]?.let { listOf(it) } ?: emptyList()
    }

    private fun convertV22(f: Id3FrameInfo): Id3FrameInfo? {
        if (f.id.length != 4 || f.raw.size < 6) return null
        val payloadRaw = f.raw.copyOfRange(6, f.raw.size)
        val payload = if (f.id == "APIC") (convertPic(payloadRaw) ?: return null) else payloadRaw
        val raw = ByteArrayOutputStream(payload.size + 10)
        raw.write(f.id.toByteArray(Charsets.US_ASCII))
        raw.write(toBe32(payload.size))
        raw.write(0)
        raw.write(0)
        raw.write(payload)
        return Id3FrameInfo(f.id, raw.toByteArray(), f.entries)
    }

    private fun convertPic(p: ByteArray): ByteArray? {
        if (p.size < 6) return null
        val enc = u8(p, 0)
        val fmt = ascii(p, 1, 3).uppercase(Locale.ROOT)
        val picType = p[4]
        val wide = enc == 1 || enc == 2
        var i = 5
        val descEnd: Int
        val dataStart: Int
        if (!wide) {
            while (i < p.size && p[i] != 0.toByte()) i++
            descEnd = i
            dataStart = minOf(i + 1, p.size)
        } else {
            while (i + 1 < p.size && !(p[i] == 0.toByte() && p[i + 1] == 0.toByte())) i += 2
            descEnd = minOf(i, p.size)
            dataStart = minOf(i + 2, p.size)
        }
        val mime = when (fmt) {
            "JPG" -> "image/jpeg"
            "PNG" -> "image/png"
            else -> "image/" + fmt.lowercase(Locale.ROOT)
        }
        val out = ByteArrayOutputStream(p.size + 16)
        out.write(enc)
        out.write(mime.toByteArray(Charsets.US_ASCII))
        out.write(0)
        out.write(picType.toInt())
        out.write(p, 5, descEnd - 5)
        out.write(terminator(enc))
        out.write(p, dataStart, p.size - dataStart)
        return out.toByteArray()
    }

    private fun normalizeUnsynced(f: Id3FrameInfo): Id3FrameInfo {
        if (f.raw.size < 10) return f
        val payload = removeUnsync(f.raw.copyOfRange(10, f.raw.size))
        val out = ByteArrayOutputStream(payload.size + 10)
        out.write(f.raw, 0, 4)
        out.write(toSynchsafe(payload.size))
        out.write(f.raw[8].toInt())
        out.write(f.raw[9].toInt() and 0xFD)
        out.write(payload)
        return Id3FrameInfo(f.id, out.toByteArray(), f.entries)
    }

    private fun encodeText(text: String, version: Int): Pair<Int, ByteArray> =
        if (version == 4) {
            Pair(3, text.toByteArray(Charsets.UTF_8))
        } else {
            Pair(1, byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE))
        }

    private fun terminator(enc: Int): ByteArray = if (enc == 1) byteArrayOf(0, 0) else byteArrayOf(0)

    private fun frame(id: String, payload: ByteArray, version: Int): ByteArray {
        val out = ByteArrayOutputStream(payload.size + 10)
        out.write(id.toByteArray(Charsets.US_ASCII))
        out.write(if (version == 4) toSynchsafe(payload.size) else toBe32(payload.size))
        out.write(0)
        out.write(0)
        out.write(payload)
        return out.toByteArray()
    }

    private fun textFrame(id: String, text: String, version: Int): ByteArray {
        val (enc, bytes) = encodeText(text, version)
        return frame(id, byteArrayOf(enc.toByte()) + bytes, version)
    }

    private fun langTextFrame(id: String, desc: String, text: String, version: Int): ByteArray {
        val (enc, d) = encodeText(desc, version)
        val (_, t) = encodeText(text, version)
        val payload = ByteArrayOutputStream()
        payload.write(enc)
        payload.write("eng".toByteArray(Charsets.US_ASCII))
        payload.write(d)
        payload.write(terminator(enc))
        payload.write(t)
        return frame(id, payload.toByteArray(), version)
    }

    private fun txxxFrame(desc: String, value: String, version: Int): ByteArray {
        val (enc, d) = encodeText(desc, version)
        val (_, v) = encodeText(value, version)
        val payload = ByteArrayOutputStream()
        payload.write(enc)
        payload.write(d)
        payload.write(terminator(enc))
        payload.write(v)
        return frame("TXXX", payload.toByteArray(), version)
    }

    private fun frameForKey(k: String, v: String, version: Int): ByteArray? {
        val textIdRegex = Regex("^T[A-Z0-9]{3}$")
        return when {
            k == TagKeys.DATE ->
                if (version == 4) textFrame("TDRC", v, version) else textFrame("TYER", v.take(4), version)
            k == "ORIGINALDATE" ->
                if (version == 4) textFrame("TDOR", v, version) else textFrame("TORY", v.take(4), version)
            k == TagKeys.COMMENT -> langTextFrame("COMM", "", v, version)
            k.startsWith("COMMENT:") -> langTextFrame("COMM", k.removePrefix("COMMENT:"), v, version)
            k == TagKeys.LYRICS -> langTextFrame("USLT", "", v, version)
            k == "WEBSITE" -> frame("WOAR", v.toByteArray(Charsets.ISO_8859_1), version)
            k.startsWith("URL:") -> {
                val desc = k.removePrefix("URL:")
                val (enc, d) = encodeText(desc, version)
                val payload = ByteArrayOutputStream()
                payload.write(enc)
                payload.write(d)
                payload.write(terminator(enc))
                payload.write(v.toByteArray(Charsets.ISO_8859_1))
                frame("WXXX", payload.toByteArray(), version)
            }
            k.startsWith("URL_") -> null
            KEY_TO_TEXT_FRAME.containsKey(k) -> textFrame(KEY_TO_TEXT_FRAME.getValue(k), v, version)
            textIdRegex.matches(k) && k != "TXXX" -> textFrame(k, v, version)
            else -> txxxFrame(k, v, version)
        }
    }
}

internal object Mp4TagWriter {
    private class Atom(val start: Int, val size: Int, val hdr: Int, val type: String)

    private val TYPE_TO_KEY: Map<String, String> = mapOf(
        "\u00A9nam" to "TITLE", "\u00A9ART" to "ARTIST", "\u00A9alb" to "ALBUM", "aART" to "ALBUMARTIST",
        "\u00A9wrt" to "COMPOSER", "\u00A9gen" to "GENRE", "\u00A9day" to "DATE", "\u00A9cmt" to "COMMENT",
        "\u00A9lyr" to "LYRICS", "cprt" to "COPYRIGHT", "\u00A9too" to "ENCODER", "\u00A9grp" to "GROUPING",
        "desc" to "DESCRIPTION", "ldes" to "LONGDESCRIPTION", "\u00A9pub" to "PUBLISHER",
        "soal" to "ALBUMSORT", "soar" to "ARTISTSORT", "sonm" to "TITLESORT",
        "soaa" to "ALBUMARTISTSORT", "soco" to "COMPOSERSORT"
    )
    private val KEY_TO_TYPE: Map<String, String> = TYPE_TO_KEY.entries.associate { it.value to it.key }

    private fun atoms(buf: ByteArray, s: Int, e: Int): List<Atom> {
        val out = ArrayList<Atom>()
        var p = s
        while (p + 8 <= e) {
            var sz = be32(buf, p).toLong() and 0xFFFFFFFFL
            val t = ascii(buf, p + 4, 4)
            var hdr = 8
            if (sz == 1L) {
                if (p + 16 > e) break
                sz = be64(buf, p + 8)
                hdr = 16
            } else if (sz == 0L) {
                sz = (e - p).toLong()
            }
            if (sz < hdr || p + sz > e) break
            out.add(Atom(p, sz.toInt(), hdr, t))
            p += sz.toInt()
        }
        return out
    }

    private fun box(type: String, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(content.size + 8)
        out.write(toBe32(8 + content.size))
        out.write(type.toByteArray(Charsets.ISO_8859_1))
        out.write(content)
        return out.toByteArray()
    }

    private fun dataAtom(flags: Int, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(payload.size + 8)
        out.write(toBe32(flags))
        out.write(toBe32(0))
        out.write(payload)
        return box("data", out.toByteArray())
    }

    private fun itemKeys(item: ByteArray): List<String> {
        val type = ascii(item, 4, 4)
        return when (type) {
            "trkn" -> listOf(TagKeys.TRACKNUMBER, TagKeys.TRACKTOTAL)
            "disk" -> listOf(TagKeys.DISCNUMBER, TagKeys.DISCTOTAL)
            "gnre" -> listOf(TagKeys.GENRE)
            "tmpo" -> listOf("BPM")
            "cpil" -> listOf("COMPILATION")
            "----" -> {
                val name = atoms(item, 8, item.size).firstOrNull { it.type == "name" }
                if (name == null || name.size < name.hdr + 4) {
                    emptyList()
                } else {
                    val s = name.start + name.hdr + 4
                    val txt = String(item, s, name.start + name.size - s, Charsets.UTF_8).trim()
                    listOf(TagKeys.normalize(txt))
                }
            }
            else -> TYPE_TO_KEY[type]?.let { listOf(it) } ?: emptyList()
        }
    }

    private fun itemValues(item: ByteArray): Map<String, String> {
        val type = ascii(item, 4, 4)
        if (type != "trkn" && type != "disk") return emptyMap()
        val data = atoms(item, 8, item.size).firstOrNull { it.type == "data" } ?: return emptyMap()
        val ps = data.start + data.hdr + 8
        val pe = data.start + data.size
        if (pe - ps < 6) return emptyMap()
        val num = (u8(item, ps + 2) shl 8) or u8(item, ps + 3)
        val tot = (u8(item, ps + 4) shl 8) or u8(item, ps + 5)
        return if (type == "trkn") {
            mapOf(TagKeys.TRACKNUMBER to num.toString(), TagKeys.TRACKTOTAL to tot.toString())
        } else {
            mapOf(TagKeys.DISCNUMBER to num.toString(), TagKeys.DISCTOTAL to tot.toString())
        }
    }

    private fun patchChunkOffsets(buf: ByteArray, s: Int, e: Int, oldEnd: Long, delta: Long) {
        for (a in atoms(buf, s, e)) {
            when (a.type) {
                "trak", "mdia", "minf", "stbl" -> patchChunkOffsets(buf, a.start + a.hdr, a.start + a.size, oldEnd, delta)
                "stco" -> {
                    val n = be32(buf, a.start + a.hdr + 4)
                    for (i in 0 until n) {
                        val o = a.start + a.hdr + 8 + 4 * i
                        if (o + 4 > a.start + a.size) break
                        val v = be32(buf, o).toLong() and 0xFFFFFFFFL
                        if (v >= oldEnd) System.arraycopy(toBe32((v + delta).toInt()), 0, buf, o, 4)
                    }
                }
                "co64" -> {
                    val n = be32(buf, a.start + a.hdr + 4)
                    for (i in 0 until n) {
                        val o = a.start + a.hdr + 8 + 8 * i
                        if (o + 8 > a.start + a.size) break
                        val v = be64(buf, o)
                        if (v >= oldEnd) {
                            val nv = v + delta
                            System.arraycopy(toBe32((nv shr 32).toInt()), 0, buf, o, 4)
                            System.arraycopy(toBe32((nv and 0xFFFFFFFFL).toInt()), 0, buf, o + 4, 4)
                        }
                    }
                }
            }
        }
    }

    fun plan(
        raf: RandomAccessFile,
        len: Long,
        changesIn: Map<String, String>,
        artwork: ArtworkPayload? = null
    ): List<PatchOp>? {
        var pos = 0L
        var moovPos = -1L
        var moovSize = 0L
        var moovHdr = 8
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
            if (size < hdr || pos + size > len) return null
            if (type == "moof") return null
            if (type == "moov") {
                moovPos = pos
                moovSize = size
                moovHdr = hdr
            }
            pos += size
        }
        if (moovPos < 0 || moovHdr != 8 || moovSize > 48L * 1024 * 1024) return null

        val body = ByteArray((moovSize - moovHdr).toInt())
        raf.seek(moovPos + moovHdr)
        raf.readFully(body)

        val udta = atoms(body, 0, body.size).firstOrNull { it.type == "udta" }
        var udtaBefore = ByteArray(0)
        var udtaAfter = ByteArray(0)
        var kids: List<Pair<ByteArray, String>>? = null
        if (udta != null) {
            val ub = body.copyOfRange(udta.start + udta.hdr, udta.start + udta.size)
            val meta = atoms(ub, 0, ub.size).firstOrNull { it.type == "meta" }
            if (meta != null && meta.start + meta.hdr + 4 <= meta.start + meta.size) {
                val mb = ub.copyOfRange(meta.start + meta.hdr + 4, meta.start + meta.size)
                kids = atoms(mb, 0, mb.size).map { Pair(mb.copyOfRange(it.start, it.start + it.size), it.type) }
                udtaBefore = ub.copyOfRange(0, meta.start)
                udtaAfter = ub.copyOfRange(meta.start + meta.size, ub.size)
            } else {
                udtaBefore = ub
            }
        }
        if (kids == null) {
            val hdlrContent = ByteArray(8) + "mdir".toByteArray(Charsets.ISO_8859_1) +
                "appl".toByteArray(Charsets.ISO_8859_1) + ByteArray(9)
            kids = listOf(Pair(box("hdlr", hdlrContent), "hdlr"))
        }

        var ilst: ByteArray? = null
        val other = ArrayList<ByteArray>()
        for ((raw, type) in kids) {
            when (type) {
                "ilst" -> ilst = raw
                "free", "skip" -> { }
                else -> other.add(raw)
            }
        }
        val items: List<ByteArray> = if (ilst != null) {
            atoms(ilst, 8, ilst.size).map { ilst.copyOfRange(it.start, it.start + it.size) }
        } else {
            emptyList()
        }

        val current = HashMap<String, String>()
        items.forEach { current.putAll(itemValues(it)) }
        val changes = completeTagPairs(changesIn, current)
        val affected = changes.keys
        val kept = items.filter { item ->
            if (artwork != null && ascii(item, 4, 4) == "covr") return@filter false
            itemKeys(item).none { k -> k in affected }
        }

        val newItems = ArrayList<ByteArray>()
        fun pairItem(a: String, b: String, type: String) {
            if (!(changes.containsKey(a) || changes.containsKey(b))) return
            val n = changes[a].orEmpty().trim().toIntOrNull() ?: return
            val t = changes[b].orEmpty().trim().toIntOrNull() ?: 0
            val payload = ByteArrayOutputStream()
            payload.write(0)
            payload.write(0)
            payload.write((n shr 8) and 0xFF)
            payload.write(n and 0xFF)
            payload.write((t shr 8) and 0xFF)
            payload.write(t and 0xFF)
            if (type == "trkn") {
                payload.write(0)
                payload.write(0)
            }
            newItems.add(box(type, dataAtom(0, payload.toByteArray())))
        }
        pairItem(TagKeys.TRACKNUMBER, TagKeys.TRACKTOTAL, "trkn")
        pairItem(TagKeys.DISCNUMBER, TagKeys.DISCTOTAL, "disk")

        for ((k, v) in changes) {
            if (isPairKey(k)) continue
            val value = v.trim()
            if (value.isEmpty()) continue
            val type = KEY_TO_TYPE[k]
            val bpm = if (k == "BPM") value.toIntOrNull() else null
            when {
                type != null -> newItems.add(box(type, dataAtom(1, value.toByteArray(Charsets.UTF_8))))
                bpm != null && bpm in 0..65535 -> newItems.add(
                    box("tmpo", dataAtom(21, byteArrayOf(((bpm shr 8) and 0xFF).toByte(), (bpm and 0xFF).toByte())))
                )
                k == "COMPILATION" && (value == "1" || value.equals("true", ignoreCase = true)) ->
                    newItems.add(box("cpil", dataAtom(21, byteArrayOf(1))))
                k.startsWith("URL_") -> { }
                else -> {
                    val keyBytes = k.toByteArray(Charsets.UTF_8)
                    val mean = box("mean", ByteArray(4) + "com.apple.iTunes".toByteArray(Charsets.UTF_8))
                    val name = box("name", ByteArray(4) + keyBytes)
                    newItems.add(box("----", mean + name + dataAtom(1, value.toByteArray(Charsets.UTF_8))))
                }
            }
        }

        if (artwork != null && artwork.bytes.isNotEmpty()) {
            val flags = if (artwork.mimeType.equals("image/png", ignoreCase = true)) 14 else 13
            newItems.add(box("covr", dataAtom(flags, artwork.bytes)))
        }

        val ilstContent = ByteArrayOutputStream()
        kept.forEach { ilstContent.write(it) }
        newItems.forEach { ilstContent.write(it) }
        val ilstNew = box("ilst", ilstContent.toByteArray())

        val metaContent = ByteArrayOutputStream()
        metaContent.write(ByteArray(4))
        other.forEach { metaContent.write(it) }
        metaContent.write(ilstNew)
        val metaNew = box("meta", metaContent.toByteArray())

        val udtaContent = ByteArrayOutputStream()
        udtaContent.write(udtaBefore)
        udtaContent.write(metaNew)
        udtaContent.write(udtaAfter)
        val udtaNew = box("udta", udtaContent.toByteArray())

        val nb: ByteArray = if (udta != null) {
            body.copyOfRange(0, udta.start) + udtaNew + body.copyOfRange(udta.start + udta.size, body.size)
        } else {
            body + udtaNew
        }

        val newTotal = 8L + nb.size
        val delta = newTotal - moovSize
        if (delta != 0L) patchChunkOffsets(nb, 0, nb.size, moovPos + moovSize, delta)
        val newMoov = box("moov", nb)
        return listOf(
            PatchOp.Copy(0, moovPos),
            PatchOp.Bytes(newMoov),
            PatchOp.Copy(moovPos + moovSize, len)
        )
    }
}

internal object OggTagWriter {
    private val CRC_TABLE = IntArray(256) { i ->
        var r = i shl 24
        repeat(8) {
            r = if ((r and Int.MIN_VALUE) != 0) (r shl 1) xor 0x04C11DB7 else (r shl 1)
        }
        r
    }

    private fun crc(b: ByteArray): Int {
        var c = 0
        for (x in b) c = (c shl 8) xor CRC_TABLE[((c ushr 24) xor (x.toInt() and 0xFF)) and 0xFF]
        return c
    }

    private fun putLe32(b: ByteArray, off: Int, v: Int) {
        b[off] = (v and 0xFF).toByte()
        b[off + 1] = ((v shr 8) and 0xFF).toByte()
        b[off + 2] = ((v shr 16) and 0xFF).toByte()
        b[off + 3] = ((v shr 24) and 0xFF).toByte()
    }

    private class Page(val start: Long, val end: Long, val serial: Int, val segs: IntArray, val data: ByteArray)

    private fun readPage(raf: RandomAccessFile, pos: Long, len: Long): Page? {
        if (pos + 27 > len) return null
        val h = ByteArray(27)
        raf.seek(pos)
        raf.readFully(h)
        if (!startsWith(h, "OggS")) return null
        val ns = u8(h, 26)
        val tab = ByteArray(ns)
        raf.readFully(tab)
        var dl = 0
        for (b in tab) dl += b.toInt() and 0xFF
        if (pos + 27 + ns + dl > len) return null
        val data = ByteArray(dl)
        raf.readFully(data)
        return Page(pos, pos + 27 + ns + dl, le32(h, 14), IntArray(ns) { u8(tab, it) }, data)
    }

    private fun paginate(packets: List<ByteArray>, serial: Int, seq0: Int): List<ByteArray> {
        val segData = ArrayList<ByteArray>()
        val segEnd = ArrayList<Boolean>()
        for (pk in packets) {
            val n = pk.size / 255
            for (i in 0 until n) {
                segData.add(pk.copyOfRange(i * 255, (i + 1) * 255))
                segEnd.add(false)
            }
            segData.add(pk.copyOfRange(n * 255, pk.size))
            segEnd.add(true)
        }
        val pages = ArrayList<ByteArray>()
        var seq = seq0
        var i = 0
        var cont = false
        while (i < segData.size) {
            val to = minOf(i + 255, segData.size)
            var ended = false
            var dl = 0
            for (j in i until to) {
                if (segEnd[j]) ended = true
                dl += segData[j].size
            }
            val ns = to - i
            val page = ByteArray(27 + ns + dl)
            page[0] = 'O'.code.toByte()
            page[1] = 'g'.code.toByte()
            page[2] = 'g'.code.toByte()
            page[3] = 'S'.code.toByte()
            page[4] = 0
            page[5] = (if (cont) 1 else 0).toByte()
            if (!ended) {
                for (k in 6 until 14) page[k] = 0xFF.toByte()
            }
            putLe32(page, 14, serial)
            putLe32(page, 18, seq)
            page[26] = ns.toByte()
            var off = 27 + ns
            for (j in i until to) {
                page[27 + (j - i)] = segData[j].size.toByte()
                System.arraycopy(segData[j], 0, page, off, segData[j].size)
                off += segData[j].size
            }
            putLe32(page, 22, crc(page))
            pages.add(page)
            cont = !segEnd[to - 1]
            seq++
            i = to
        }
        return pages
    }

    private fun pagesEnd(raf: RandomAccessFile, from: Long, len: Long): Long {
        var p = from
        var flags = 0
        val h = ByteArray(27)
        while (p + 27 <= len) {
            raf.seek(p)
            raf.readFully(h)
            if (!startsWith(h, "OggS")) break
            val tab = ByteArray(u8(h, 26))
            if (p + 27 + tab.size > len) break
            raf.readFully(tab)
            val next = p + 27 + tab.size + tab.sumOf { it.toInt() and 0xFF }
            if (next > len) break
            flags = u8(h, 5)
            p = next
        }
        // Buang ekor hanya jika stream sudah ditutup (EOS) dan sisanya kecil
        return if ((flags and 0x04) != 0 && len - p <= 65536) p else len
    }

    fun plan(
        raf: RandomAccessFile,
        len: Long,
        changesIn: Map<String, String>,
        artwork: ArtworkPayload? = null
    ): List<PatchOp>? {
        val pg0 = readPage(raf, 0L, len) ?: return null
        val isOpus = startsWith(pg0.data, "OpusHead")
        val isVorbis = pg0.data.size > 7 && pg0.data[0] == 1.toByte() && ascii(pg0.data, 1, 6) == "vorbis"
        if (!isOpus && !isVorbis) return null
        val need = if (isOpus) 2 else 3

        val packets = ArrayList<ByteArray>()
        var cur = ByteArrayOutputStream()
        var p = 0L
        var pagesRead = 0
        var totalRead = 0L
        while (packets.size < need) {
            val pg = readPage(raf, p, len) ?: return null
            var pos = 0
            for (s in pg.segs) {
                cur.write(pg.data, pos, s)
                pos += s
                if (s < 255) {
                    packets.add(cur.toByteArray())
                    cur = ByteArrayOutputStream()
                }
            }
            pagesRead++
            p = pg.end
            totalRead += pg.data.size
            if (totalRead > 64L * 1024 * 1024) return null
        }
        if (packets.size != need || cur.size() != 0) return null
        val headerEnd = p
        val oldHeaderPages = pagesRead - 1
        val serial = pg0.serial

        val c = packets[1]
        val prefix = if (isOpus) "OpusTags" else "\u0003vorbis"
        val prefixBytes = prefix.toByteArray(Charsets.ISO_8859_1)
        if (c.size < prefixBytes.size + 8) return null
        for (i in prefixBytes.indices) if (c[i] != prefixBytes[i]) return null
        val vb = parseVorbisComments(c, prefixBytes.size) ?: return null

        val current = HashMap<String, String>()
        for ((k, v) in vb.raw) {
            vorbisToEntries(k, v).forEach { if (!current.containsKey(it.key)) current[it.key] = it.value }
        }
        val changes = completeTagPairs(changesIn, current)
        val affected = changes.keys
        val kept = vb.raw.filter { (k, v) ->
            if (isPictureKey(k)) return@filter artwork == null
            val keys = vorbisToEntries(k, v).map { it.key }
            !(TagKeys.normalize(k) in affected || keys.any { it in affected })
        }
        val fin = ArrayList<Pair<String, String>>(kept)
        for ((k, v) in changes) {
            val value = v.trim()
            if (value.isEmpty()) continue
            val rawKey = SongTagWriter.sanitizeVorbisKey(k)
            if (rawKey.isEmpty()) continue
            fin.add(Pair(rawKey, value))
        }
        SongTagWriter.addYearTag(fin, changes)
        if (artwork != null && artwork.bytes.isNotEmpty()) {
            fin.add(Pair("METADATA_BLOCK_PICTURE", PictureBlockCodec.encodeBase64(artwork.bytes, artwork.mimeType)))
        }
        val block = SongTagWriter.buildVorbisBlock(vb.vendor, fin)
        val commentPacket = ByteArrayOutputStream()
        commentPacket.write(prefixBytes)
        commentPacket.write(block)
        if (isVorbis) commentPacket.write(1)

        val newPackets = ArrayList<ByteArray>()
        newPackets.add(commentPacket.toByteArray())
        if (isVorbis) newPackets.add(packets[2])
        val newPages = paginate(newPackets, serial, 1)
        val delta = newPages.size - oldHeaderPages

        val pagesBytes = ByteArrayOutputStream()
        newPages.forEach { pagesBytes.write(it) }
        val ops = ArrayList<PatchOp>()
        ops.add(PatchOp.Copy(0, pg0.end))
        ops.add(PatchOp.Bytes(pagesBytes.toByteArray()))
        val audioEnd = pagesEnd(raf, headerEnd, len)
        if (delta == 0) {
            ops.add(PatchOp.Copy(headerEnd, audioEnd))
        } else {
            ops.add(PatchOp.OggRenumber(headerEnd, audioEnd, serial, delta))
        }
        return ops
    }

    fun renumber(src: RandomAccessFile, out: OutputStream, op: PatchOp.OggRenumber) {
        var p = op.start
        val hdr = ByteArray(27)
        while (p < op.end) {
            src.seek(p)
            src.readFully(hdr)
            if (!startsWith(hdr, "OggS")) throw IOException("Bukan halaman Ogg pada $p")
            val ns = u8(hdr, 26)
            val tab = ByteArray(ns)
            src.readFully(tab)
            var dl = 0
            for (b in tab) dl += b.toInt() and 0xFF
            val total = 27 + ns + dl
            val page = ByteArray(total)
            System.arraycopy(hdr, 0, page, 0, 27)
            System.arraycopy(tab, 0, page, 27, ns)
            src.readFully(page, 27 + ns, dl)
            if (le32(page, 14) == op.serial) {
                putLe32(page, 18, le32(page, 18) + op.delta)
                putLe32(page, 22, 0)
                putLe32(page, 22, crc(page))
            }
            out.write(page)
            p += total
        }
        if (p != op.end) throw IOException("Halaman Ogg tidak berakhir tepat di akhir file")
    }
}

internal object RiffTagWriter {
    private const val TAG = "MusicPlayer.SongTags"

    private class Chunk(val start: Long, val id: String, val size: Long, val end: Long)

    private val INFO_KEYS: Map<String, String> = mapOf(
        "INAM" to TagKeys.TITLE,
        "IART" to TagKeys.ARTIST,
        "IPRD" to TagKeys.ALBUM,
        "ICMT" to TagKeys.COMMENT,
        "ICRD" to TagKeys.DATE,
        "IGNR" to TagKeys.GENRE,
        "ITRK" to TagKeys.TRACKNUMBER,
        "ICOP" to "COPYRIGHT",
        "ISFT" to "ENCODER"
    )
    private val KEY_TO_INFO: Map<String, String> =
        INFO_KEYS.entries.associate { it.value to it.key }

    private val AIFF_KEYS: Map<String, String> = mapOf(
        "NAME" to TagKeys.TITLE,
        "AUTH" to TagKeys.ARTIST,
        "ANNO" to TagKeys.COMMENT,
        "(c) " to "COPYRIGHT"
    )
    private val KEY_TO_AIFF: Map<String, String> =
        AIFF_KEYS.entries.associate { it.value to it.key }

    private fun readChunks(raf: RandomAccessFile, len: Long, bigEndian: Boolean): List<Chunk> {
        val out = ArrayList<Chunk>()
        var p = 12L
        while (p + 8 <= len) {
            val h = ByteArray(8)
            raf.seek(p)
            raf.readFully(h)
            val id = ascii(h, 0, 4)
            val size = (if (bigEndian) be32(h, 4) else le32(h, 4)).toLong() and 0xFFFFFFFFL
            if (p + 8 + size > len) {
                android.util.Log.w(TAG, "RIFF/AIFF chunk '$id' melebihi ukuran file pada offset $p (size=$size, len=$len)")
                break
            }
            val end = minOf(p + 8 + size + (size and 1L), len)
            out.add(Chunk(p, id, size, end))
            p = end
        }
        return out
    }

    private fun sizeBytes(v: Long, bigEndian: Boolean): ByteArray {
        val i = v.toInt()
        return if (bigEndian) toBe32(i) else SongTagWriter.le32Bytes(i)
    }

    private fun readId3Chunk(raf: RandomAccessFile, c: Chunk): Id3Tag? {
        if (c.size < 10) return null
        return try {
            readId3v2(raf, c.start + 8)
        } catch (e: Exception) {
            android.util.Log.w(TAG, "Gagal membaca chunk ID3 lama pada offset ${c.start}", e)
            null
        }
    }

    private fun buildSubChunk(id: String, text: String, bigEndian: Boolean): ByteArray {
        val data = if (bigEndian) {
            text.toByteArray(Charsets.UTF_8)
        } else {
            text.toByteArray(Charsets.UTF_8) + byteArrayOf(0)
        }
        val out = ByteArrayOutputStream(8 + data.size + 1)
        out.write(id.toByteArray(Charsets.ISO_8859_1))
        out.write(sizeBytes(data.size.toLong(), bigEndian))
        out.write(data)
        if ((data.size and 1) != 0) out.write(0)
        return out.toByteArray()
    }

    private fun plan(
        raf: RandomAccessFile,
        len: Long,
        changes: Map<String, String>,
        bigEndian: Boolean,
        artwork: ArtworkPayload?
    ): List<PatchOp>? {
        if (len < 12) return null
        val chunks = readChunks(raf, len, bigEndian)
        if (chunks.isEmpty()) {
            android.util.Log.w(TAG, "RIFF/AIFF tidak memiliki chunk valid (bigEndian=$bigEndian, len=$len)")
            return null
        }

        val id3Chunk = chunks.lastOrNull { it.id == "id3 " || it.id == "ID3 " }
        val oldTag = if (id3Chunk != null) readId3Chunk(raf, id3Chunk) else null
        if (id3Chunk != null && oldTag == null) {
            android.util.Log.w(TAG, "Chunk ID3 lama tidak valid, akan diganti dengan tag ID3v2.3 baru")
        }

        // Gunakan ID3v2.3 sebagai default agar lebih kompatibel dengan Android MediaStore.
        val newTag = Id3Editor.build(oldTag, changes, 0, artwork, defaultVersion = 3) ?: run {
            android.util.Log.w(TAG, "Id3Editor.build mengembalikan null untuk RIFF/AIFF")
            return null
        }

        val affected = HashSet<String>(changes.keys)
        if (TagKeys.TRACKNUMBER in affected || TagKeys.TRACKTOTAL in affected) {
            affected.add(TagKeys.TRACKNUMBER)
            affected.add(TagKeys.TRACKTOTAL)
        }

        val body = ArrayList<PatchOp>()
        var total = 12L
        val infoSubs = ByteArrayOutputStream()
        var hadInfoList = false

        for (c in chunks) {
            if (c.id == "id3 " || c.id == "ID3 ") continue
            if (!bigEndian && c.id == "LIST" && c.size >= 4L && c.size <= 4L * 1024 * 1024) {
                val typeBytes = ByteArray(4)
                raf.seek(c.start + 8)
                raf.readFully(typeBytes)
                if (ascii(typeBytes, 0, 4) == "INFO") {
                    hadInfoList = true
                    val contentLen = (c.size - 4L).toInt()
                    val content = if (contentLen > 0) ByteArray(contentLen).also { raf.readFully(it) } else ByteArray(0)
                    var q = 0
                    while (q + 8 <= content.size) {
                        val sid = ascii(content, q, 4)
                        val ssz = le32(content, q + 4)
                        if (ssz < 0 || q + 8 + ssz > content.size) break
                        val st = minOf(8 + ssz + (ssz and 1), content.size - q)
                        if (INFO_KEYS[sid] !in affected) infoSubs.write(content, q, st)
                        q += st
                    }
                    continue
                }
            }
            if (bigEndian && AIFF_KEYS[c.id] in affected) continue
            body.add(PatchOp.Copy(c.start, c.end))
            total += c.end - c.start
        }

        if (!bigEndian) {
            // Tulis ulang field LIST INFO (WAV) yang berubah agar MediaStore tidak menampilkan Unknown Artist.
            for ((k, v) in changes) {
                val infoId = KEY_TO_INFO[k] ?: continue
                val trimmed = v.trim()
                if (trimmed.isNotEmpty()) infoSubs.write(buildSubChunk(infoId, trimmed, bigEndian = false))
            }
            val subBytes = infoSubs.toByteArray()
            if (hadInfoList || subBytes.isNotEmpty()) {
                if (subBytes.isNotEmpty()) {
                    val listBody = "INFO".toByteArray(Charsets.ISO_8859_1) + subBytes
                    val rebuilt = ByteArrayOutputStream()
                    rebuilt.write("LIST".toByteArray(Charsets.ISO_8859_1))
                    rebuilt.write(sizeBytes(listBody.size.toLong(), false))
                    rebuilt.write(listBody)
                    if ((listBody.size and 1) != 0) rebuilt.write(0)
                    val rb = rebuilt.toByteArray()
                    body.add(PatchOp.Bytes(rb))
                    total += rb.size
                }
            }
        } else {
            // Tulis ulang chunk teks AIFF (NAME/AUTH/ANNO/(c) ) yang berubah.
            for ((k, v) in changes) {
                val aiffId = KEY_TO_AIFF[k] ?: continue
                val trimmed = v.trim()
                if (trimmed.isNotEmpty()) {
                    val cb = buildSubChunk(aiffId, trimmed, bigEndian = true)
                    body.add(PatchOp.Bytes(cb))
                    total += cb.size
                }
            }
        }

        val id3Name = if (bigEndian) "ID3 " else "id3 "
        val chunkOut = ByteArrayOutputStream()
        chunkOut.write(id3Name.toByteArray(Charsets.ISO_8859_1))
        chunkOut.write(sizeBytes(newTag.size.toLong(), bigEndian))
        chunkOut.write(newTag)
        if ((newTag.size and 1) != 0) chunkOut.write(0)
        val cb = chunkOut.toByteArray()
        body.add(PatchOp.Bytes(cb))
        total += cb.size

        val head = ByteArray(12)
        raf.seek(0)
        raf.readFully(head)
        System.arraycopy(sizeBytes(total - 8, bigEndian), 0, head, 4, 4)
        val ops = ArrayList<PatchOp>()
        ops.add(PatchOp.Bytes(head))
        ops.addAll(body)
        return ops
    }

    fun planWav(raf: RandomAccessFile, len: Long, changes: Map<String, String>, artwork: ArtworkPayload? = null): List<PatchOp>? =
        plan(raf, len, changes, false, artwork)

    fun planAiff(raf: RandomAccessFile, len: Long, changes: Map<String, String>, artwork: ArtworkPayload? = null): List<PatchOp>? =
        plan(raf, len, changes, true, artwork)

    fun planDsf(raf: RandomAccessFile, len: Long, changes: Map<String, String>, artwork: ArtworkPayload? = null): List<PatchOp>? {
        if (len < 28) return null
        val head = ByteArray(28)
        raf.seek(0)
        raf.readFully(head)
        val ptr = (le32(head, 20).toLong() and 0xFFFFFFFFL) or (le32(head, 24).toLong() shl 32)
        val dataEnd = if (ptr in 28 until len) ptr else len
        val oldTag = if (ptr in 28 until len) readId3v2(raf, ptr) else null
        val newTag = Id3Editor.build(oldTag, changes, 0, artwork, defaultVersion = 3) ?: return null

        val total = dataEnd + newTag.size
        putLe64(head, 12, total)
        putLe64(head, 20, dataEnd)
        return listOf(PatchOp.Bytes(head), PatchOp.Copy(28, dataEnd), PatchOp.Bytes(newTag))
    }

    private fun putLe64(b: ByteArray, off: Int, v: Long) {
        for (i in 0 until 8) b[off + i] = ((v shr (8 * i)) and 0xFF).toByte()
    }
}

internal object ApeFormat {
    class Item(val key: String, val flags: Int, val value: ByteArray, val raw: ByteArray)
    class Tag(val start: Long, val end: Long, val items: List<Item>)

    private fun footerAt(raf: RandomAccessFile, pos: Long, len: Long): ByteArray? {
        if (pos < 0 || pos + 32 > len) return null
        val f = ByteArray(32)
        raf.seek(pos)
        raf.readFully(f)
        return if (startsWith(f, "APETAGEX")) f else null
    }

    fun readTag(raf: RandomAccessFile, len: Long): Tag? {
        var footerPos = len - 32
        var f = footerAt(raf, footerPos, len)
        if (f == null && len >= 128 + 32) {
            val v1 = ByteArray(3)
            raf.seek(len - 128)
            raf.readFully(v1)
            if (startsWith(v1, "TAG")) {
                footerPos = len - 128 - 32
                f = footerAt(raf, footerPos, len)
            }
        }
        if (f == null) return null
        val size = le32(f, 12).toLong() and 0xFFFFFFFFL
        val count = le32(f, 16)
        val flags = le32(f, 20)
        if (size < 32 || size > 16L * 1024 * 1024 || count < 0) return null
        val itemsStart = footerPos + 32 - size
        if (itemsStart < 0) return null
        val hasHeader = (flags and Int.MIN_VALUE) != 0
        val tagStart = if (hasHeader) itemsStart - 32 else itemsStart
        if (tagStart < 0) return null
        val itemsBytes = ByteArray((size - 32).toInt())
        raf.seek(itemsStart)
        raf.readFully(itemsBytes)
        val items = ArrayList<Item>()
        var p = 0
        for (i in 0 until count) {
            if (p + 8 > itemsBytes.size) break
            val vlen = le32(itemsBytes, p)
            val fl = le32(itemsBytes, p + 4)
            var k = p + 8
            while (k < itemsBytes.size && itemsBytes[k] != 0.toByte()) k++
            if (k >= itemsBytes.size || vlen < 0 || k + 1 + vlen > itemsBytes.size) break
            val key = String(itemsBytes, p + 8, k - (p + 8), Charsets.UTF_8)
            val value = itemsBytes.copyOfRange(k + 1, k + 1 + vlen)
            items.add(Item(key, fl, value, itemsBytes.copyOfRange(p, k + 1 + vlen)))
            p = k + 1 + vlen
        }
        return Tag(tagStart, footerPos + 32, items)
    }

    private fun isText(item: Item): Boolean = ((item.flags shr 1) and 3) == 0

    fun itemEntries(item: Item): List<TagEntry> {
        if (!isText(item)) return emptyList()
        val values = String(item.value, Charsets.UTF_8).split('\u0000').map { it.trim() }.filter { it.isNotEmpty() }
        if (values.isEmpty()) return emptyList()
        val k = item.key.trim().lowercase(Locale.ROOT)
        return when (k) {
            "track" -> splitNumberTotal(values[0], TagKeys.TRACKNUMBER, TagKeys.TRACKTOTAL)
            "disc" -> splitNumberTotal(values[0], TagKeys.DISCNUMBER, TagKeys.DISCTOTAL)
            else -> {
                val key = when (k) {
                    "title" -> TagKeys.TITLE
                    "artist" -> TagKeys.ARTIST
                    "album" -> TagKeys.ALBUM
                    "album artist", "albumartist" -> TagKeys.ALBUMARTIST
                    "composer" -> TagKeys.COMPOSER
                    "genre" -> TagKeys.GENRE
                    "year" -> TagKeys.DATE
                    "comment" -> TagKeys.COMMENT
                    "lyrics" -> TagKeys.LYRICS
                    else -> TagKeys.normalize(item.key)
                }
                values.map { TagEntry(key, it) }
            }
        }
    }

    private val KEY_TO_APE: Map<String, String> = mapOf(
        TagKeys.TITLE to "Title", TagKeys.ARTIST to "Artist", TagKeys.ALBUM to "Album",
        TagKeys.ALBUMARTIST to "Album Artist", TagKeys.COMPOSER to "Composer", TagKeys.GENRE to "Genre",
        TagKeys.DATE to "Year", TagKeys.COMMENT to "Comment", TagKeys.LYRICS to "Lyrics",
        "COPYRIGHT" to "Copyright", "PUBLISHER" to "Publisher", "ISRC" to "ISRC"
    )

    private fun buildItem(key: String, value: String): ByteArray {
        val v = value.toByteArray(Charsets.UTF_8)
        val k = key.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream(8 + k.size + 1 + v.size)
        out.write(SongTagWriter.le32Bytes(v.size))
        out.write(SongTagWriter.le32Bytes(0))
        out.write(k)
        out.write(0)
        out.write(v)
        return out.toByteArray()
    }

    fun plan(
        raf: RandomAccessFile,
        len: Long,
        changesIn: Map<String, String>,
        artwork: ArtworkPayload? = null
    ): List<PatchOp>? {
        val old = readTag(raf, len)
        val items = old?.items ?: emptyList()
        val current = HashMap<String, String>()
        items.forEach { itemEntries(it).forEach { e -> if (!current.containsKey(e.key)) current[e.key] = e.value } }
        val changes = completeTagPairs(changesIn, current)
        val affected = changes.keys

        val kept = items.filter { item ->
            val isArt = ((item.flags shr 1) and 3) == 1 ||
                item.key.equals("Cover Art (Front)", ignoreCase = true)
            if (artwork != null && isArt) return@filter false
            itemEntries(item).none { e -> e.key in affected }
        }
        val newItems = ArrayList<ByteArray>()
        fun pairItem(a: String, b: String, name: String) {
            if (!(changes.containsKey(a) || changes.containsKey(b))) return
            val n = changes[a].orEmpty().trim()
            val t = changes[b].orEmpty().trim()
            if (n.isEmpty()) return
            newItems.add(buildItem(name, if (t.isEmpty()) n else "$n/$t"))
        }
        pairItem(TagKeys.TRACKNUMBER, TagKeys.TRACKTOTAL, "Track")
        pairItem(TagKeys.DISCNUMBER, TagKeys.DISCTOTAL, "Disc")
        for ((k, v) in changes) {
            if (isPairKey(k)) continue
            val value = v.trim()
            if (value.isEmpty() || k.startsWith("URL_")) continue
            newItems.add(buildItem(KEY_TO_APE[k] ?: k, value))
        }
        if (artwork != null && artwork.bytes.isNotEmpty()) {
            val ext = if (artwork.mimeType.equals("image/png", ignoreCase = true)) "cover.png" else "cover.jpg"
            val valBytes = ext.toByteArray(Charsets.UTF_8) + byteArrayOf(0) + artwork.bytes
            val keyBytes = "Cover Art (Front)".toByteArray(Charsets.UTF_8)
            val itemOut = ByteArrayOutputStream(8 + keyBytes.size + 1 + valBytes.size)
            itemOut.write(SongTagWriter.le32Bytes(valBytes.size))
            itemOut.write(SongTagWriter.le32Bytes(1 shl 1))
            itemOut.write(keyBytes)
            itemOut.write(0)
            itemOut.write(valBytes)
            newItems.add(itemOut.toByteArray())
        }

        val itemsOut = ByteArrayOutputStream()
        kept.forEach { itemsOut.write(it.raw) }
        newItems.forEach { itemsOut.write(it) }
        val itemBytes = itemsOut.toByteArray()
        val count = kept.size + newItems.size

        fun header(isHeader: Boolean): ByteArray {
            val h = ByteArray(32)
            "APETAGEX".toByteArray(Charsets.US_ASCII).copyInto(h, 0)
            SongTagWriter.le32Bytes(2000).copyInto(h, 8)
            SongTagWriter.le32Bytes(itemBytes.size + 32).copyInto(h, 12)
            SongTagWriter.le32Bytes(count).copyInto(h, 16)
            val flags = if (isHeader) 0xA0000000.toInt() else 0x80000000.toInt()
            SongTagWriter.le32Bytes(flags).copyInto(h, 20)
            return h
        }
        val tagOut = ByteArrayOutputStream()
        if (count > 0) {
            tagOut.write(header(true))
            tagOut.write(itemBytes)
            tagOut.write(header(false))
        }

        val tagStart: Long
        val tagEnd: Long
        if (old != null) {
            tagStart = old.start
            tagEnd = old.end
        } else {
            var tail = 0L
            if (len >= 128) {
                val v1 = ByteArray(3)
                raf.seek(len - 128)
                raf.readFully(v1)
                if (startsWith(v1, "TAG")) tail = 128
            }
            tagStart = len - tail
            tagEnd = len - tail
        }
        return listOf(
            PatchOp.Copy(0, tagStart),
            PatchOp.Bytes(tagOut.toByteArray()),
            PatchOp.Copy(tagEnd, len)
        )
    }
}
