package adnsson.musicplayer.data.repository

import android.content.Context
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/** Foto artis yang dipilih pengguna dari galeri, disimpan di penyimpanan privat app. */
object ArtistPhotoRepository {
    private const val CUSTOM_PHOTO_PREFS_NAME = "artist_custom_photo_cache"
    private const val CUSTOM_PHOTO_DIR = "artist_custom_photos"
    private const val CUSTOM_PHOTO_KEY_PREFIX = "custom_"

    private val _customArtistPhotos = MutableStateFlow<Map<String, Uri>>(emptyMap())
    val customArtistPhotos: StateFlow<Map<String, Uri>> = _customArtistPhotos.asStateFlow()

    fun customPhotoFor(photos: Map<String, Uri>, artistName: String): Uri? =
        photos[normalize(artistName.trim())]

    suspend fun loadCustomArtistPhotos(context: Context) {
        withContext(Dispatchers.IO) {
            val prefs = context.applicationContext
                .getSharedPreferences(CUSTOM_PHOTO_PREFS_NAME, Context.MODE_PRIVATE)
            val loaded = HashMap<String, Uri>()
            for ((key, value) in prefs.all) {
                if (!key.startsWith(CUSTOM_PHOTO_KEY_PREFIX) || value !is String) continue
                val file = File(value)
                if (file.isFile && file.length() > 0L) {
                    loaded[key.removePrefix(CUSTOM_PHOTO_KEY_PREFIX)] = Uri.fromFile(file)
                } else {
                    prefs.edit().remove(key).apply()
                }
            }
            // Preserve any photo selected during a concurrent load; in-memory values win.
            _customArtistPhotos.update { loaded + it }
        }
    }

    suspend fun setCustomArtistPhoto(context: Context, artistName: String, source: Uri): Uri? =
        withContext(Dispatchers.IO) {
            val normalizedName = normalize(artistName.trim())
            if (normalizedName.isBlank()) return@withContext null

            val appContext = context.applicationContext
            val directory = File(appContext.filesDir, CUSTOM_PHOTO_DIR).apply { mkdirs() }
            val fileKey = Base64.encodeToString(
                normalizedName.toByteArray(Charsets.UTF_8),
                Base64.NO_WRAP or Base64.URL_SAFE
            )
            val destination = File(directory, "$fileKey.img")
            val temporary = File(directory, "$fileKey.tmp")
            val copied = runCatching {
                val input = appContext.contentResolver.openInputStream(source)
                    ?: error("Unable to open selected image")
                input.use { stream ->
                    FileOutputStream(temporary).use { output -> stream.copyTo(output) }
                }
                temporary.isFile && temporary.length() > 0L &&
                    (destination.delete() || !destination.exists()) && temporary.renameTo(destination)
            }.getOrDefault(false)
            if (!copied) {
                temporary.delete()
                return@withContext null
            }

            val uri = Uri.fromFile(destination)
            appContext.getSharedPreferences(CUSTOM_PHOTO_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(CUSTOM_PHOTO_KEY_PREFIX + normalizedName, destination.absolutePath)
                .apply()
            _customArtistPhotos.update { it + (normalizedName to uri) }
            uri
        }

    fun customPhotoFiles(context: Context): Map<String, File> =
        context.applicationContext
            .getSharedPreferences(CUSTOM_PHOTO_PREFS_NAME, Context.MODE_PRIVATE).all
            .mapNotNull { (key, value) ->
                if (!key.startsWith(CUSTOM_PHOTO_KEY_PREFIX) || value !is String) return@mapNotNull null
                val file = File(value)
                if (file.isFile && file.length() > 0L) key.removePrefix(CUSTOM_PHOTO_KEY_PREFIX) to file else null
            }
            .toMap()

    suspend fun restoreCustomPhotos(context: Context, customPhotos: Map<String, File>) {
        for ((name, file) in customPhotos) {
            setCustomArtistPhoto(context, name, Uri.fromFile(file))
        }
    }

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT)
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
}
