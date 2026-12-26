package adnsson.musicplayer.ui.components.artwork

import adnsson.musicplayer.ui.components.feedback.ExpressiveLoadingIndicator
import adnsson.musicplayer.R
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

@Composable
fun ArtistPhotoViewer(
    artistName: String,
    previewModel: Any?,
    fullModel: Any?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            val backdropModel = previewModel ?: fullModel
            if (backdropModel != null) {
                // Background blur dari foto artis
                AsyncImage(
                    model = backdropModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(36.dp)
                )

                // Scrim gradien agar foto utama & tombol tetap kontras
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.55f),
                                    Color.Black.copy(alpha = 0.35f),
                                    Color.Black.copy(alpha = 0.55f)
                                )
                            )
                        )
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = {
                            scale = 1f
                            offset = Offset.Zero
                        })
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 4f)
                            val maxX = size.width * (scale - 1f) / 2f
                            val maxY = size.height * (scale - 1f) / 2f
                            offset = Offset(
                                (offset.x + pan.x).coerceIn(-maxX, maxX),
                                (offset.y + pan.y).coerceIn(-maxY, maxY)
                            )
                        }
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            ) {
                if (previewModel != null) {
                    AsyncImage(
                        model = previewModel,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (fullModel != null && fullModel != previewModel) {
                    AsyncImage(
                        model = remember(fullModel) {
                            ImageRequest.Builder(context)
                                .data(fullModel)
                                .crossfade(true)
                                .build()
                        },
                        contentDescription = artistName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                val buttonColors = IconButtonDefaults.iconButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.45f),
                    contentColor = Color.White
                )
                IconButton(onClick = onDismiss, colors = buttonColors) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.artist_photo_close)
                    )
                }
                IconButton(
                    enabled = !saving && fullModel != null,
                    colors = buttonColors,
                    onClick = {
                        val model = fullModel ?: return@IconButton
                        scope.launch {
                            saving = true
                            val ok = withContext(Dispatchers.IO) {
                                runCatching { saveArtistPhoto(context, artistName, model) }
                                    .getOrDefault(false)
                            }
                            saving = false
                            Toast.makeText(
                                context.applicationContext,
                                if (ok) R.string.artist_photo_saved else R.string.artist_photo_save_failed,
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                ) {
                    if (saving) {
                        ExpressiveLoadingIndicator(size = 24.dp, color = Color.White)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = stringResource(R.string.artist_photo_save)
                        )
                    }
                }
            }
        }
    }
}

/** Saves the original bytes (no re-encoding) to Pictures/MusicPlayer. Call off the main thread. */
private fun saveArtistPhoto(context: Context, artistName: String, model: Any): Boolean {
    val bytes: ByteArray = when (model) {
        is String -> downloadBytes(model)
        is Uri -> context.contentResolver.openInputStream(model)?.use { it.readBytes() }
            ?: return false
        else -> return false
    }
    if (bytes.isEmpty()) return false

    val (mime, extension) = detectImageType(bytes)
    val baseName = artistName.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "artist" }
    val fileName = "$baseName.$extension"

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MusicPlayer")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return false
        return try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("No output stream")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            false
        }
    }

    // Android 9 and below: app-specific folder, no storage permission needed.
    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "MusicPlayer")
    if (!dir.exists() && !dir.mkdirs()) return false
    File(dir, fileName).writeBytes(bytes)
    return true
}

private fun downloadBytes(url: String): ByteArray {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 8_000
        readTimeout = 15_000
        setRequestProperty("User-Agent", "AdnssonMusicPlayer/1.0 (Android music player)")
    }
    return try {
        if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
        connection.inputStream.use { it.readBytes() }
    } finally {
        connection.disconnect()
    }
}

private fun detectImageType(bytes: ByteArray): Pair<String, String> = when {
    bytes.size > 4 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() ->
        "image/png" to "png"
    bytes.size > 12 &&
        String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
        String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP" ->
        "image/webp" to "webp"
    else -> "image/jpeg" to "jpg"
}
