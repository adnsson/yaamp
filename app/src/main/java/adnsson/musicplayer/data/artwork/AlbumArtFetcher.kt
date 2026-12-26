package adnsson.musicplayer.data.artwork

import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.request.Options
import coil.size.pxOrElse

/**
 * Fetcher Coil untuk URI album art MediaStore. Bila pemuatan langsung gagal, rantai cadangan di
 * [ArtworkResolver] dipakai. Mengembalikan null bila tidak ada cover agar Coil lanjut ke fetcher berikutnya
 * dan menampilkan placeholder/error seperti biasa.
 */
class AlbumArtFetcher(
    private val uri: Uri,
    private val options: Options
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val rawTarget = maxOf(
            options.size.width.pxOrElse { DEFAULT_TARGET_PX },
            options.size.height.pxOrElse { DEFAULT_TARGET_PX }
        )
        val target = rawTarget.coerceIn(MIN_TARGET_PX, MAX_TARGET_PX)

        val bitmap = ArtworkResolver.loadBitmap(options.context, uri, target) ?: return null
        if (bitmap.isRecycled) return null

        return DrawableResult(
            drawable = BitmapDrawable(options.context.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK
        )
    }

    class Factory : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (ArtworkResolver.legacyAlbumId(data) == null) return null
            return AlbumArtFetcher(data, options)
        }
    }

    private companion object {
        const val DEFAULT_TARGET_PX = 384
        const val MIN_TARGET_PX = 64
        const val MAX_TARGET_PX = 768
    }
}
