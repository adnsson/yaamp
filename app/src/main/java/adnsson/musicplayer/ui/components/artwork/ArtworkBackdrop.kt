package adnsson.musicplayer.ui.components.artwork

import adnsson.musicplayer.data.artwork.ArtworkResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ArtworkPaletteData(
    val dominant: Color,
    val lightAccent: Color,
    val darkAccent: Color,
    val topAverage: Color?,
    val blurredThumbnail: ImageBitmap
)

object ArtworkBackdropCache {
    private const val TAG = "MusicPlayer.ArtworkBackdrop"
    private val cache = LruCache<Uri, ArtworkPaletteData>(24)

    fun get(uri: Uri): ArtworkPaletteData? = synchronized(cache) { cache.get(uri) }

    suspend fun getOrLoad(
        context: Context,
        uri: Uri,
        sizePx: Int = 96,
        blurRadius: Int = 6,
        blurPasses: Int = 3
    ): ArtworkPaletteData? {
        get(uri)?.let { return it }
        val appContext = context.applicationContext
        return withContext(Dispatchers.IO) {
            get(uri)?.let { return@withContext it }
            try {
                val bmp = ArtworkResolver.loadBitmap(appContext, uri, sizePx) ?: return@withContext null
                val palette = Palette.from(bmp).maximumColorCount(16).generate()
                val domSwatch = palette.dominantSwatch
                val dominant = (
                    domSwatch ?: palette.vibrantSwatch ?: palette.mutedSwatch
                    )?.rgb?.let(::Color) ?: return@withContext null

                val domPop = domSwatch?.population ?: 0

                val darkVibrant = palette.lightVibrantSwatch ?: palette.vibrantSwatch
                val darkAtmospheric = palette.lightMutedSwatch ?: palette.mutedSwatch ?: domSwatch
                val darkChosen = if (
                    darkVibrant != null &&
                    (domPop == 0 || darkVibrant.population >= domPop * 0.06f)
                ) {
                    darkVibrant
                } else {
                    darkAtmospheric ?: darkVibrant
                }

                val lightVibrant = palette.vibrantSwatch ?: palette.darkVibrantSwatch
                val lightAtmospheric = palette.mutedSwatch ?: palette.darkMutedSwatch ?: domSwatch
                val lightChosen = if (
                    lightVibrant != null &&
                    (domPop == 0 || lightVibrant.population >= domPop * 0.06f)
                ) {
                    lightVibrant
                } else {
                    lightAtmospheric ?: lightVibrant
                }

                val blurredBitmap = createBlurredThumbnail(bmp, blurRadius, blurPasses)
                val data = ArtworkPaletteData(
                    dominant = dominant,
                    lightAccent = lightChosen?.rgb?.let(::Color) ?: dominant,
                    darkAccent = darkChosen?.rgb?.let(::Color) ?: dominant,
                    topAverage = computeTopArtColor(bmp),
                    blurredThumbnail = blurredBitmap.asImageBitmap()
                )
                synchronized(cache) { cache.put(uri, data) }
                data
            } catch (e: Exception) {
                Log.w(TAG, "Failed to extract artwork backdrop for $uri", e)
                null
            }
        }
    }

    private fun createBlurredThumbnail(source: Bitmap, radius: Int, passes: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= 1 || h <= 1 || radius <= 0) return source

        val src = IntArray(w * h)
        val tmp = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)

        repeat(passes) {
            for (y in 0 until h) {
                val rowOffset = y * w
                for (x in 0 until w) {
                    var r = 0
                    var g = 0
                    var b = 0
                    var count = 0
                    val start = (x - radius).coerceAtLeast(0)
                    val end = (x + radius).coerceAtMost(w - 1)
                    for (kx in start..end) {
                        val px = src[rowOffset + kx]
                        r += (px shr 16) and 0xFF
                        g += (px shr 8) and 0xFF
                        b += px and 0xFF
                        count++
                    }
                    tmp[rowOffset + x] = (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
                }
            }
            for (x in 0 until w) {
                for (y in 0 until h) {
                    var r = 0
                    var g = 0
                    var b = 0
                    var count = 0
                    val start = (y - radius).coerceAtLeast(0)
                    val end = (y + radius).coerceAtMost(h - 1)
                    for (ky in start..end) {
                        val px = tmp[ky * w + x]
                        r += (px shr 16) and 0xFF
                        g += (px shr 8) and 0xFF
                        b += px and 0xFF
                        count++
                    }
                    src[y * w + x] = (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
                }
            }
        }

        return Bitmap.createBitmap(src, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun computeTopArtColor(bmp: Bitmap): Color? {
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return null
        val xStart = (w * 0.15f).toInt()
        val xEnd = (w * 0.85f).toInt().coerceAtLeast(xStart + 1).coerceAtMost(w)
        val yEnd = (h * 0.18f).toInt().coerceIn(1, h)
        var r = 0L
        var g = 0L
        var b = 0L
        var count = 0
        for (y in 0 until yEnd) {
            for (x in xStart until xEnd) {
                val px = bmp.getPixel(x, y)
                r += (px shr 16) and 0xFF
                g += (px shr 8) and 0xFF
                b += px and 0xFF
                count++
            }
        }
        if (count == 0) return null
        return Color((r / count).toInt(), (g / count).toInt(), (b / count).toInt())
    }
}

@Composable
fun rememberArtworkBackdrop(coverUri: Uri?): ArtworkPaletteData? {
    val context = LocalContext.current
    var artworkData by remember(coverUri) {
        mutableStateOf(coverUri?.let { ArtworkBackdropCache.get(it) })
    }

    LaunchedEffect(coverUri) {
        if (coverUri == null) {
            artworkData = null
        } else {
            ArtworkBackdropCache.getOrLoad(context, coverUri)?.let {
                artworkData = it
            }
        }
    }

    return artworkData
}
@Composable
fun BlurredArtworkBackdrop(
    artworkData: ArtworkPaletteData?,
    topVeilColor: Color? = null,
    modifier: Modifier = Modifier,
    blurEnabled: Boolean = LocalBlurEnabled.current,
    surfaceColor: Color = MaterialTheme.colorScheme.surface
) {
    val isDarkSurface = surfaceColor.luminance() < 0.5f
    val fallbackTint = MaterialTheme.colorScheme.primaryContainer
    val rawTint = artworkData?.dominant ?: fallbackTint

    val resolvedTopTint = topVeilColor ?: rawTint.copy(
        alpha = if (blurEnabled) {
            if (isDarkSurface) 0.16f else 0.12f
        } else {
            if (isDarkSurface) 0.18f else 0.14f
        }
    )

    val topScrim = if (blurEnabled && artworkData != null) {
        resolvedTopTint.compositeOver(surfaceColor.copy(alpha = if (isDarkSurface) 0.58f else 0.72f))
    } else {
        resolvedTopTint.compositeOver(surfaceColor)
    }

    val upperMidScrim = if (blurEnabled && artworkData != null) {
        surfaceColor.copy(alpha = if (isDarkSurface) 0.68f else 0.82f)
    } else {
        resolvedTopTint.copy(alpha = resolvedTopTint.alpha * 0.45f).compositeOver(surfaceColor)
    }

    val lowerMidScrim = if (blurEnabled && artworkData != null) {
        surfaceColor.copy(alpha = if (isDarkSurface) 0.86f else 0.92f)
    } else {
        surfaceColor
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(surfaceColor)
    ) {
        if (blurEnabled && artworkData != null) {
            Image(
                bitmap = artworkData.blurredThumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = if (isDarkSurface) 0.58f else 0.42f
                    }
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to topScrim,
                        0.36f to upperMidScrim,
                        0.72f to lowerMidScrim,
                        1.0f to surfaceColor.copy(alpha = if (isDarkSurface) 0.96f else 0.98f)
                    )
                )
        )
    }
}
