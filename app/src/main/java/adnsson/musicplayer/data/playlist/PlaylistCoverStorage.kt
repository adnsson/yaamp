package adnsson.musicplayer.data.playlist

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun copyCoverToInternalStorage(
    context: Context,
    sourceUri: Uri,
    playlistId: Long
): String? = withContext(Dispatchers.IO) {
    runCatching {
        val dir = File(context.filesDir, "playlist_covers").apply { mkdirs() }
        val destFile = File(dir, "playlist_${playlistId}_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        } ?: return@withContext null
        Uri.fromFile(destFile).toString()
    }.getOrNull()
}

internal suspend fun deleteLocalPlaylistCover(coverUriString: String?) = withContext(Dispatchers.IO) {
    if (coverUriString.isNullOrBlank()) return@withContext
    runCatching {
        val uri = Uri.parse(coverUriString)
        if (uri.scheme == "file") {
            val file = uri.path?.let { File(it) }
            if (file != null && file.exists() && file.parentFile?.name == "playlist_covers") {
                file.delete()
            }
        }
    }
}
