package adnsson.musicplayer.model

import adnsson.musicplayer.data.storage.isInStorage
import java.io.File

/** Filter hasil scan: folder yang dikecualikan (beserta subfoldernya) dan durasi minimum. */
data class ScanFilter(
    val excludedFolders: Set<String> = emptySet(),
    val minDurationSec: Int = 0
) {
    fun allows(song: Song): Boolean {
        // Durasi 0 berarti belum diketahui, jadi tidak disaring.
        if (song.durationMs > 0 && song.durationMs < minDurationSec * 1000L) return false
        if (excludedFolders.isEmpty()) return true
        val folder = File(song.filePath).parent ?: return true
        return excludedFolders.none { folder.isInStorage(it) }
    }
}
