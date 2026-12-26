package adnsson.musicplayer.data.artwork

import android.graphics.Bitmap
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width

class FullCover(
    val bitmap: Bitmap,
    val bytes: ByteArray,
    val mimeType: String,
    val width: Int,
    val height: Int
)
