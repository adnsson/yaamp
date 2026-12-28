package adnsson.musicplayer.data.lyrics

import adnsson.musicplayer.data.audio.SongTagWriter
import adnsson.musicplayer.data.audio.TagWriteOutcome
import adnsson.musicplayer.model.Song
import android.content.Context
import android.media.MediaScannerConnection
import java.io.File

/** Menulis lirik ke tag file. Panggil dari Dispatchers.IO. */
fun saveLyricsToTag(context: Context, song: Song, raw: String): Boolean {
    val file = song.filePath.takeIf { it.isNotBlank() }?.let(::File) ?: return false
    if (!file.exists() || !file.canWrite()) return false
    val saved = SongTagWriter.write(
        file = file,
        changes = mapOf("LYRICS" to raw),
        backupDir = File(context.cacheDir, "tag_backup"),
        artwork = null
    ) == TagWriteOutcome.OK
    if (saved) {
        LyricsRevision.bump()
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
    }
    return saved
}
