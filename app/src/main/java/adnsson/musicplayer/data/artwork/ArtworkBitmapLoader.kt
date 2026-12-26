package adnsson.musicplayer.data.artwork

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import java.util.concurrent.Executors

/**
 * Pemuat bitmap untuk notifikasi dan layar kunci. Memakai rantai cadangan yang sama dengan UI, sehingga cover
 * yang tampil di aplikasi juga tampil di notifikasi (termasuk berkas yang tidak punya thumbnail MediaStore).
 */
@UnstableApi
class ArtworkBitmapLoader(context: Context) : BitmapLoader {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "ArtworkBitmapLoader").apply { isDaemon = true }
    }

    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        submit { BitmapFactory.decodeByteArray(data, 0, data.size) }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        submit { ArtworkResolver.loadBitmap(appContext, uri, NOTIFICATION_ART_PX) }

    private fun submit(load: () -> Bitmap?): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        executor.execute {
            try {
                val bitmap = load()
                if (bitmap != null) future.set(bitmap) else future.setException(IllegalStateException("No artwork"))
            } catch (e: Exception) {
                future.setException(e)
            }
        }
        return future
    }

    private companion object {
        const val NOTIFICATION_ART_PX = 512
    }
}
