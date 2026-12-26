package adnsson.musicplayer.data.audio

import adnsson.musicplayer.model.Song
import android.content.Context
import android.media.AudioFormat
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

enum class AudioQualityTier(val label: String, val isHighTier: Boolean) {
    DSD("DSD", true),
    HI_RES("HI-RES", true),
    HD("HD", false),
    SD("SD", false)
}

/**
 * Perkiraan kualitas dari data yang sudah ada di [Song] (ekstensi, mime, bitrate). Tidak membuka berkas,
 * sehingga aman dipanggil dari komposisi untuk setiap baris.
 */
object AudioQualityHeuristics {
    private val LOSSLESS_EXTENSIONS = setOf("flac", "wav", "aiff", "aif", "ape", "alac", "wv", "tta")
    private val UNCOMPRESSED_EXTENSIONS = setOf("wav", "aiff", "aif")
    private val LOSSY_EXTENSIONS = setOf("mp3", "opus", "m4a", "aac", "ogg", "oga", "wma", "mp2", "amr", "3gp", "mka")

    private const val ALAC_MIN_BITRATE = 500_000
    private const val LOSSY_HD_MIN_BITRATE = 256_000
    private const val HI_RES_MIN_BITRATE = 1_500_000

    fun extensionOf(song: Song): String {
        val fromPath = song.filePath.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (fromPath.isNotEmpty() && fromPath.length <= 5) return fromPath
        return song.formatLabel.lowercase(Locale.ROOT)
    }

    fun isDsd(song: Song): Boolean {
        val ext = extensionOf(song)
        if (ext == "dsf" || ext == "dff") return true
        val mime = song.mimeType.lowercase(Locale.ROOT)
        val label = song.formatLabel.lowercase(Locale.ROOT)
        return mime.contains("dsd") || label.contains("dsd") || label == "dsf" || label == "dff"
    }

    fun isLossless(song: Song): Boolean {
        val ext = extensionOf(song)
        if (ext in LOSSLESS_EXTENSIONS) return true
        val mime = song.mimeType.lowercase(Locale.ROOT)
        if (mime.contains("flac") || mime.contains("alac") || mime.contains("aiff") || mime.contains("wav") || mime.contains("ape")) {
            return true
        }
        return (ext == "m4a" || ext == "mp4") && song.bitrate >= ALAC_MIN_BITRATE
    }

    private fun isUncompressed(song: Song): Boolean = extensionOf(song) in UNCOMPRESSED_EXTENSIONS

    fun estimate(song: Song): AudioQualityTier? {
        if (isDsd(song)) return AudioQualityTier.DSD
        if (isLossless(song)) {
            return if (song.bitrate >= HI_RES_MIN_BITRATE) AudioQualityTier.HI_RES else AudioQualityTier.HD
        }
        if (extensionOf(song) in LOSSY_EXTENSIONS || song.bitrate > 0) {
            return if (song.bitrate >= LOSSY_HD_MIN_BITRATE) AudioQualityTier.HD else AudioQualityTier.SD
        }
        return null
    }
    
    fun classify(song: Song, sampleRate: Int, highBitDepth: Boolean, bitrate: Int): AudioQualityTier {
        if (sampleRate >= 2_822_400 || isDsd(song)) return AudioQualityTier.DSD
        return if (isLossless(song)) {
            if (sampleRate > 48_000 || highBitDepth || bitrate >= HI_RES_MIN_BITRATE) {
                AudioQualityTier.HI_RES
            } else {
                AudioQualityTier.HD
            }
        } else {
            if (bitrate >= LOSSY_HD_MIN_BITRATE || sampleRate > 48_000) AudioQualityTier.HD else AudioQualityTier.SD
        }
    }

    fun needsProbe(song: Song): Boolean {
        if (isDsd(song)) return false
        if (isLossless(song)) return !isUncompressed(song) || song.bitrate <= 0
        return song.bitrate <= 0 && estimate(song) == null
    }
}

/**
 * Indeks kualitas lagu. Kartu lagu hanya membaca [tierFor] (murni dari memori); hasil presisi dihitung satu per
 * satu di latar belakang dengan satu `MediaExtractor` pada satu waktu, lalu disimpan ke berkas supaya tidak
 * pernah dihitung ulang.
 */
object AudioQualityIndex {
    private const val CACHE_FILE = "audio_quality_cache_v1.txt"
    private const val PUBLISH_BATCH = 150

    private class Entry(val sizeBytes: Long, val tier: AudioQualityTier)

    var refined: Map<Long, AudioQualityTier> by mutableStateOf(emptyMap())
        private set

    private val persisted = HashMap<Long, Entry>()

    private val refineMutex = Mutex()
    private var cacheLoaded = false

    fun tierFor(song: Song): AudioQualityTier? = refined[song.id] ?: AudioQualityHeuristics.estimate(song)

    suspend fun refine(context: Context, songs: List<Song>) = withContext(Dispatchers.IO) {
        refineMutex.withLock {
            val appContext = context.applicationContext
            val cacheFile = File(appContext.filesDir, CACHE_FILE)
            if (!cacheLoaded) {
                readCache(cacheFile)
                cacheLoaded = true
            }

            val known = HashMap<Long, AudioQualityTier>()
            val pending = ArrayList<Song>()
            for (song in songs) {
                val entry = persisted[song.id]
                if (entry != null && entry.sizeBytes == song.sizeBytes) {
                    known[song.id] = entry.tier
                } else if (AudioQualityHeuristics.needsProbe(song)) {
                    pending.add(song)
                }
            }

            val initialSnapshot = HashMap(known)
            withContext(Dispatchers.Main.immediate) {
                refined = initialSnapshot
            }
            if (pending.isEmpty()) return@withLock

            var sincePublish = 0
            for (song in pending) {
                ensureActive()
                val tier = probe(appContext, song) ?: AudioQualityHeuristics.estimate(song) ?: continue
                persisted[song.id] = Entry(song.sizeBytes, tier)
                known[song.id] = tier
                if (++sincePublish >= PUBLISH_BATCH) {
                    val batchSnapshot = HashMap(known)
                    withContext(Dispatchers.Main.immediate) {
                        refined = batchSnapshot
                    }
                    writeCache(cacheFile)
                    sincePublish = 0
                }
                yield()
            }

            val finalSnapshot = HashMap(known)
            withContext(Dispatchers.Main.immediate) {
                refined = finalSnapshot
            }
            writeCache(cacheFile)
        }
    }

    private fun probe(context: Context, song: Song): AudioQualityTier? {
        val extractor = MediaExtractor()
        return try {
            val path = song.filePath
            if (path.isNotBlank() && File(path).canRead()) {
                extractor.setDataSource(path)
            } else {
                extractor.setDataSource(context, song.uri, null)
            }
            var sampleRate = 0
            var bitrate = song.bitrate
            var highBitDepth = false
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME)?.lowercase(Locale.ROOT).orEmpty()
                if (!mime.startsWith("audio/")) continue
                if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                }
                if (bitrate <= 0 && format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                    bitrate = format.getInteger(MediaFormat.KEY_BIT_RATE)
                }
                if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                    val encoding = format.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    highBitDepth = encoding == AudioFormat.ENCODING_PCM_FLOAT ||
                        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            (encoding == AudioFormat.ENCODING_PCM_24BIT_PACKED ||
                                encoding == AudioFormat.ENCODING_PCM_32BIT))
                }
                break
            }
            if (sampleRate <= 0) null else AudioQualityHeuristics.classify(song, sampleRate, highBitDepth, bitrate)
        } catch (_: Exception) {
            null
        } finally {
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun readCache(file: File) {
        try {
            if (!file.exists()) return
            file.forEachLine { line ->
                val parts = line.split(',')
                if (parts.size != 3) return@forEachLine
                val id = parts[0].toLongOrNull() ?: return@forEachLine
                val size = parts[1].toLongOrNull() ?: return@forEachLine
                val tier = runCatching { AudioQualityTier.valueOf(parts[2]) }.getOrNull()
                    ?: AudioQualityTier.entries.getOrNull(parts[2].toIntOrNull() ?: -1)
                    ?: return@forEachLine
                persisted[id] = Entry(size, tier)
            }
        } catch (_: Exception) {
        }
    }

    private fun writeCache(file: File) {
        try {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.bufferedWriter().use { out ->
                for ((id, entry) in persisted) {
                    out.append(id.toString()).append(',')
                        .append(entry.sizeBytes.toString()).append(',')
                        .append(entry.tier.name).append('\n')
                }
            }
            if (!tmp.renameTo(file)) {
                file.delete()
                if (!tmp.renameTo(file)) tmp.delete()
            }
        } catch (_: Exception) {
        }
    }
}
