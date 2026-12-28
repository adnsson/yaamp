package adnsson.musicplayer.data.artwork

import adnsson.musicplayer.data.audio.ArtworkPayload
import adnsson.musicplayer.data.audio.SongTagReader
import adnsson.musicplayer.model.Song
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import androidx.core.graphics.drawable.toBitmap
import coil.ImageLoader
import coil.request.ImageRequest
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun compressBitmapToJpeg(
    bitmap: Bitmap,
    maxSizePx: Int,
    jpegQuality: Int
): ArtworkPayload? {
    val largest = maxOf(bitmap.width, bitmap.height)
    val scaled = if (largest > maxSizePx && maxSizePx > 0) {
        val ratio = maxSizePx.toFloat() / largest.toFloat()
        Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    } else {
        bitmap
    }
    val out = ByteArrayOutputStream()
    val ok = scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)
    if (scaled !== bitmap) scaled.recycle()
    return if (!ok) null else ArtworkPayload(bytes = out.toByteArray(), mimeType = "image/jpeg")
}

suspend fun resolveArtworkPayload(
    context: Context,
    model: Any?,
    maxSizePx: Int = 1200,
    jpegQuality: Int = 88
): ArtworkPayload? = withContext(Dispatchers.IO) {
    if (model == null) return@withContext null
    if (model is Uri) {
        runCatching {
            context.contentResolver.openInputStream(model)?.use { stream ->
                val raw = stream.readBytes()
                if (raw.isNotEmpty()) {
                    val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size)
                    if (decoded != null) {
                        val payload = compressBitmapToJpeg(decoded, maxSizePx, jpegQuality)
                        decoded.recycle()
                        if (payload != null) return@withContext payload
                    }
                }
            }
        }
    }
    val request = ImageRequest.Builder(context)
        .data(model)
        .size(maxSizePx)
        .allowHardware(false)
        .build()
    val drawable = ImageLoader(context).execute(request).drawable ?: return@withContext null
    val bitmap = drawable.toBitmap()
    val payload = compressBitmapToJpeg(bitmap, maxSizePx, jpegQuality)
    if (!bitmap.isRecycled) bitmap.recycle()
    payload
}

private fun decodeFullCover(bytes: ByteArray): FullCover? {
    if (bytes.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 4096) sample *= 2
    val bitmap = BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample }
    ) ?: return null
    return FullCover(
        bitmap = bitmap,
        bytes = bytes,
        mimeType = bounds.outMimeType?.takeIf { it.startsWith("image/") } ?: "image/jpeg",
        width = bounds.outWidth,
        height = bounds.outHeight
    )
}

private fun httpGetBytes(url: String, maxBytes: Int = 40 * 1024 * 1024): ByteArray? {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 8_000
        readTimeout = 20_000
        setRequestProperty("User-Agent", "AdnssonMusicPlayer/1.0")
    }
    return try {
        if (conn.responseCode !in 200..299) null
        else conn.inputStream.use { it.readBytes() }.takeIf { it.size <= maxBytes }
    } catch (_: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}

suspend fun loadFullCover(
    context: Context,
    model: Any?,
    song: Song,
    fromEmbedded: Boolean
): FullCover? = withContext(Dispatchers.IO) {
    runCatching {
        if (!fromEmbedded) {
            when (model) {
                is String -> {
                    val big = if (model.contains("600x600bb")) {
                        httpGetBytes(model.replace("600x600bb", "3000x3000bb"))
                    } else {
                        null
                    }
                    (big ?: httpGetBytes(model))
                        ?.let { decodeFullCover(it) }
                        ?.let { return@runCatching it }
                }
                is Uri -> {
                    context.contentResolver.openInputStream(model)?.use { it.readBytes() }
                        ?.let { decodeFullCover(it) }
                        ?.let { return@runCatching it }
                }
            }
        }
        val file = song.filePath.takeIf { it.isNotBlank() }?.let { File(it) }
        if (file != null && file.canRead()) {
            SongTagReader.readArtworkBytes(file)
                ?.let { decodeFullCover(it) }
                ?.let { return@runCatching it }
            ArtworkResolver.findFolderCoverFile(file.parentFile)?.readBytes()
                ?.let { decodeFullCover(it) }
                ?.let { return@runCatching it }
        }
        context.contentResolver.openInputStream(song.albumArtUri)?.use { it.readBytes() }
            ?.let { decodeFullCover(it) }
    }.getOrNull()
}

fun saveCoverToGallery(context: Context, cover: FullCover, baseName: String): Boolean {
    val ext = when {
        cover.mimeType.contains("png") -> "png"
        cover.mimeType.contains("webp") -> "webp"
        else -> "jpg"
    }
    val safe = baseName.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "cover" }.take(80)
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "$safe.$ext")
        put(MediaStore.Images.Media.MIME_TYPE, cover.mimeType)
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MusicPlayer")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
        values
    ) ?: return false
    return try {
        val out = resolver.openOutputStream(uri) ?: throw IOException("Tidak bisa membuka output")
        out.use { it.write(cover.bytes) }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        true
    } catch (_: Exception) {
        runCatching { resolver.delete(uri, null, null) }
        false
    }
}
