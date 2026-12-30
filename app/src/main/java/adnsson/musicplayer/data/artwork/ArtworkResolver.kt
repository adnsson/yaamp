package adnsson.musicplayer.data.artwork

import adnsson.musicplayer.data.audio.SongTagReader
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.model.hasOwnArtwork
import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object ArtworkResolver {

    private class Source(val mediaUri: Uri, val filePath: String)

    private val index = ConcurrentHashMap<Long, List<Source>>()
    private val noArtAlbums: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    private val freshAlbums: MutableSet<Long> = ConcurrentHashMap.newKeySet()

    private const val MAX_SOURCES_PER_ALBUM = 4
    private const val MAX_EMBEDDED_BYTES = 4 * 1024 * 1024

    private val COVER_NAMES = listOf("cover", "folder", "front", "albumart", "album", "artwork")
    private val COVER_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

    fun updateIndex(songs: List<Song>) {
        val next = HashMap<Long, MutableList<Source>>()
        for (song in songs) {
            if (hasOwnArtwork(song.filePath)) continue
            val list = next.getOrPut(song.albumId) { ArrayList(MAX_SOURCES_PER_ALBUM) }
            if (list.size < MAX_SOURCES_PER_ALBUM) {
                list.add(Source(song.uri, song.filePath))
            }
        }
        index.clear()
        index.putAll(next)
        noArtAlbums.clear()
    }

    fun invalidateAlbum(albumId: Long) {
        noArtAlbums.remove(albumId)
        freshAlbums.add(albumId)
    }

    fun markEdited(albumIds: Collection<Long>) {
        albumIds.forEach { invalidateAlbum(it) }
    }

    fun legacyAlbumId(uri: Uri): Long? {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || uri.authority != "media") return null
        val segments = uri.pathSegments
        val at = segments.indexOf("albumart")
        if (at < 0 || at + 1 >= segments.size) return null
        return segments[at + 1].toLongOrNull()
    }

    fun loadBitmap(context: Context, uri: Uri, maxPx: Int): Bitmap? {
        if (uri == Uri.EMPTY || maxPx <= 0) return null
        val safeMaxPx = maxPx.coerceAtLeast(1)
        val appContext = context.applicationContext
        val cleanUri = if (uri.fragment != null) uri.buildUpon().fragment(null).build() else uri
        val albumId = legacyAlbumId(cleanUri)

        val ownFile = if (albumId != null) cleanUri.getQueryParameter("file") else null
        if (ownFile != null) return loadOwnArtwork(Source(cleanUri, ownFile), safeMaxPx)

        if (albumId != null && albumId in freshAlbums) {
            for (source in index[albumId].orEmpty()) {
                loadEmbeddedFromFile(source, safeMaxPx)?.let { return it }
            }
        }

        decodeSampled(safeMaxPx) {
            try {
                appContext.contentResolver.openInputStream(cleanUri)
            } catch (_: Exception) {
                null
            }
        }?.let { return it }

        if (albumId == null) return null
        if (albumId in noArtAlbums) return null
        val sources = index[albumId].orEmpty()
        for (source in sources) {
            loadFromSource(appContext, source, safeMaxPx)?.let { return it }
        }
        if (sources.isNotEmpty()) noArtAlbums.add(albumId)
        return null
    }

    /** Hanya cover milik file itu sendiri atau cover folder, tidak pernah dari lagu lain. */
    private fun loadOwnArtwork(source: Source, maxPx: Int): Bitmap? {
        loadEmbeddedFromFile(source, maxPx)?.let { return it }
        val cover = findFolderCoverFile(File(source.filePath).parentFile) ?: return null
        return decodeSampled(maxPx) { runCatching { cover.inputStream() }.getOrNull() }
    }

    private fun loadEmbeddedFromFile(source: Source, maxPx: Int): Bitmap? {
        val file = source.filePath.takeIf { it.isNotBlank() }?.let { File(it) } ?: return null
        if (!file.canRead()) return null
        val bytes = SongTagReader.readArtworkBytes(file) ?: return null
        if (bytes.isEmpty() || bytes.size > MAX_EMBEDDED_BYTES) return null
        return decodeSampled(maxPx) { ByteArrayInputStream(bytes) }
    }

    private fun loadFromSource(context: Context, source: Source, maxPx: Int): Bitmap? {
        val file = source.filePath.takeIf { it.isNotBlank() }?.let { File(it) }
        val ext = file?.extension?.lowercase(Locale.ROOT).orEmpty()
        val isChunkedWavOrAiff = ext in setOf("aiff", "aif", "wav")
        val isOggOrOpus = ext in setOf("ogg", "opus", "ape", "wv", "wma")

        if (isChunkedWavOrAiff && file != null && file.canRead()) {
            SongTagReader.readArtworkBytes(file)?.let { bytes ->
                if (bytes.isNotEmpty() && bytes.size <= MAX_EMBEDDED_BYTES) {
                    decodeSampled(maxPx) { ByteArrayInputStream(bytes) }?.let { return it }
                }
            }
        }

        if (isOggOrOpus && file != null && file.canRead()) {
            SongTagReader.readArtworkBytes(file)?.let { bytes ->
                if (bytes.isNotEmpty() && bytes.size <= MAX_EMBEDDED_BYTES) {
                    decodeSampled(maxPx) { ByteArrayInputStream(bytes) }?.let { return it }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && source.mediaUri.scheme == ContentResolver.SCHEME_CONTENT) {
            try {
                val thumb = context.contentResolver.loadThumbnail(source.mediaUri, Size(maxPx, maxPx), null)
                return clampBitmapSize(thumb.toSoftware(), maxPx)
            } catch (e: Exception) {
                android.util.Log.w("MusicPlayer.ArtworkResolver", "Handled exception", e)
            }
        }

        if (!isChunkedWavOrAiff && !isOggOrOpus && file != null && file.canRead()) {
            SongTagReader.readArtworkBytes(file)?.let { bytes ->
                if (bytes.isNotEmpty() && bytes.size <= MAX_EMBEDDED_BYTES) {
                    decodeSampled(maxPx) { ByteArrayInputStream(bytes) }?.let { return it }
                }
            }
        }

        val parent = file?.parentFile
        findFolderCoverFile(parent)?.let { cover ->
            decodeSampled(maxPx) {
                try {
                    cover.inputStream()
                } catch (_: Exception) {
                    null
                }
            }?.let { return it }
        }

        try {
            val retriever = MediaMetadataRetriever()
            try {
                if (file != null && file.canRead()) {
                    retriever.setDataSource(file.absolutePath)
                } else {
                    retriever.setDataSource(context, source.mediaUri)
                }
                val bytes = retriever.embeddedPicture
                if (bytes != null && bytes.isNotEmpty() && bytes.size <= MAX_EMBEDDED_BYTES) {
                    decodeSampled(maxPx) { ByteArrayInputStream(bytes) }?.let { return it }
                }
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.ArtworkResolver", "Handled exception", e)
        }
        return null
    }

    fun findFolderCoverFile(folder: File?): File? {
        if (folder == null || !folder.isDirectory) return null
        val files = folder.listFiles() ?: return null
        var best: File? = null
        var bestRank = Int.MAX_VALUE
        for (file in files) {
            if (!file.isFile || file.length() <= 0L) continue
            val name = file.nameWithoutExtension.lowercase(Locale.ROOT)
            val ext = file.extension.lowercase(Locale.ROOT)
            if (ext !in COVER_EXTENSIONS) continue
            val rank = COVER_NAMES.indexOf(name)
            if (rank in 0 until bestRank) {
                best = file
                bestRank = rank
            }
        }
        return best
    }

    private fun Bitmap.toSoftware(): Bitmap =
        if (!isRecycled && config == Bitmap.Config.HARDWARE) {
            copy(Bitmap.Config.ARGB_8888, false) ?: this
        } else {
            this
        }

    private fun clampBitmapSize(bitmap: Bitmap, maxPx: Int): Bitmap {
        if (bitmap.isRecycled) return bitmap
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxPx || maxPx <= 0) return bitmap
        val ratio = maxPx.toFloat() / largest.toFloat()
        val dstW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val dstH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return try {
            Bitmap.createScaledBitmap(bitmap, dstW, dstH, true)
        } catch (_: Exception) {
            bitmap
        }
    }

    private fun decodeSampled(maxPx: Int, open: () -> InputStream?): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            (open() ?: return null).use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxPx && bounds.outHeight / (sample * 2) >= maxPx) {
                sample *= 2
            }

            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = if (bounds.outMimeType == "image/png" || bounds.outMimeType == "image/webp") {
                    Bitmap.Config.ARGB_8888
                } else {
                    Bitmap.Config.RGB_565
                }
            }
            val decoded = open()?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
            clampBitmapSize(decoded, maxPx)
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.ArtworkResolver", "Handled exception", e)
            null
        }
    }
}
