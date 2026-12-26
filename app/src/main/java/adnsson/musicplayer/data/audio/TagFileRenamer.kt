package adnsson.musicplayer.data.audio

import adnsson.musicplayer.model.Song
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.provider.MediaStore
import java.io.File
import java.util.Locale

private fun safeFileNamePart(value: String): String = value.trim()
    .replace(Regex("[\\\\/:*?\"<>|]"), "_")
    .replace(Regex("\\s+"), " ")
    .trim()
    .trim('.')

private fun String?.takeIfValidTag(): String? {
    val trimmed = this?.trim() ?: return null
    if (trimmed.isEmpty()) return null
    return when (trimmed.lowercase(Locale.ROOT)) {
        "<unknown>", "unknown", "unknown artist", "unknown title", "unknown album" -> null
        else -> trimmed
    }
}

/** Mengganti nama file lagu sesuai pola (0 = artis-judul, 1 = judul-artis). */
internal fun renameSongFile(context: Context, song: Song, changes: Map<String, String>, pattern: Int): Boolean {
    val current = song.filePath.takeIf { it.isNotBlank() }?.let(::File)
    val fileEntries by lazy {
        if (current != null && current.canRead()) {
            SongTagReader.read(current)?.entries.orEmpty()
        } else {
            emptyList()
        }
    }
    fun tagFromFile(key: String): String? =
        fileEntries.firstOrNull { it.key == key }?.value.takeIfValidTag()

    val title = changes[TagKeys.TITLE].takeIfValidTag()
        ?: tagFromFile(TagKeys.TITLE)
        ?: song.title.takeIfValidTag()
        .orEmpty()

    val artist = changes[TagKeys.ARTIST].takeIfValidTag()
        ?: tagFromFile(TagKeys.ARTIST)
        ?: song.artist.takeIfValidTag()
        .orEmpty()

    val first = if (pattern == 0) artist else title
    val second = if (pattern == 0) title else artist
    val base = listOf(first, second)
        .map(::safeFileNamePart)
        .filter { it.isNotBlank() }
        .joinToString(" - ")
    if (base.isBlank()) return false

    val extension = current?.extension?.takeIf { it.isNotBlank() }?.let { ".$it" }
        ?: song.filePath.substringAfterLast('.', "").takeIf { it.isNotBlank() }?.let { ".$it" }.orEmpty()
    val targetName = base + extension
    if (current?.name?.equals(targetName, ignoreCase = true) == true) return true

    val mediaUri = song.uri.takeIf { it.scheme == "content" && it.authority == "media" }
    if (mediaUri != null) {
        val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, targetName) }
        val updated = runCatching {
            context.contentResolver.update(mediaUri, values, null, null) > 0
        }.getOrDefault(false)
        if (updated) return true
    }

    if (current == null || !current.exists()) return false
    val target = File(current.parentFile, targetName)
    if (target.exists()) return false
    val renamed = runCatching { current.renameTo(target) }.getOrDefault(false)
    if (renamed) {
        MediaScannerConnection.scanFile(
            context,
            arrayOf(current.absolutePath, target.absolutePath),
            null,
            null
        )
    }
    return renamed
}
