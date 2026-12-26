package adnsson.musicplayer

import adnsson.musicplayer.data.artwork.AlbumArtFetcher
import android.app.ActivityManager
import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import java.io.File

class MusicApp : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader {
        val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val maxMemoryBytes = activityManager.memoryClass.toLong() * 1024L * 1024L
        val memoryCacheBytes = (maxMemoryBytes * 0.16)
            .toLong()
            .coerceIn(16L * 1024L * 1024L, 48L * 1024L * 1024L)

        return ImageLoader.Builder(this)
            .components {
                add(AlbumArtFetcher.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizeBytes(memoryCacheBytes.toInt())
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "album_art_cache"))
                    .maxSizeBytes(96L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .build()
    }
}
