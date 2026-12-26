package adnsson.musicplayer.ui.components.artwork

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.ImageRequest

private fun coverRequest(context: Context, uri: Uri, sizePx: Int): ImageRequest =
    ImageRequest.Builder(context)
        .data(uri)
        .size(sizePx)
        .memoryCacheKey("cover_${sizePx}_$uri")
        .build()

private fun Context.cachedCover(uri: Uri, sizePx: Int): Bitmap? =
    imageLoader.memoryCache?.get(MemoryCache.Key("cover_${sizePx}_$uri"))?.bitmap

/** Memuat cover ke cache lebih dulu agar siap saat lagu berganti. */
@Composable
fun PreloadCover(uri: Uri?, sizePx: Int) {
    val context = LocalContext.current
    val revised = uri?.withArtworkRevision(LocalArtworkRevision.current)
    LaunchedEffect(revised, sizePx) {
        if (revised != null) context.imageLoader.enqueue(coverRequest(context, revised, sizePx))
    }
}

/** Cover lama tetap tampil sampai cover baru selesai dimuat, sehingga tidak berkedip. */
@Composable
fun SmoothCoverImage(
    uri: Uri?,
    sizePx: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val revised = uri?.withArtworkRevision(LocalArtworkRevision.current)
    val cached = remember(revised, sizePx) { revised?.let { context.cachedCover(it, sizePx) } }
    var loaded by remember { mutableStateOf(cached) }

    LaunchedEffect(revised, sizePx) {
        loaded = cached ?: revised?.let {
            val result = context.imageLoader.execute(coverRequest(context, it, sizePx))
            (result.drawable as? BitmapDrawable)?.bitmap
        }
    }

    // Cache hit dipakai langsung pada frame yang sama.
    val bitmap = if (revised == null) null else cached ?: loaded
    if (bitmap != null) {
        Image(
            bitmap = remember(bitmap) { bitmap.asImageBitmap() },
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    }
}
