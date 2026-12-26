package adnsson.musicplayer.data.playlist

import adnsson.musicplayer.model.Song
import android.content.Context
import android.net.Uri
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.Locale

internal class M3uPlaylistIo(private val context: Context) {

    fun exportM3u8(outputUri: Uri, songs: List<Song>) {
        context.contentResolver.openOutputStream(outputUri)?.use { out ->
            OutputStreamWriter(out, Charsets.UTF_8).use { writer ->
                writer.write("#EXTM3U\n")
                songs.forEach { song ->
                    val durationSec = song.durationMs / 1000
                    writer.write("#EXTINF:$durationSec,${song.artist} - ${song.title}\n")
                    writer.write("${song.filePath}\n")
                }
            }
        }
    }

    fun importM3u(inputUri: Uri, librarySongs: List<Song>): Pair<String, List<Long>> {
        val matchedIds = mutableListOf<Long>()
        val seenIds = HashSet<Long>()
        val byPath = librarySongs.associateBy { it.filePath.lowercase(Locale.ROOT) }
        val byFileName = librarySongs.associateBy {
            it.filePath.substringAfterLast('/').substringAfterLast('\\').lowercase(Locale.ROOT)
        }

        context.contentResolver.openInputStream(inputUri)?.use { input ->
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).useLines { lines ->
                lines.forEach { rawLine ->
                    val line = rawLine.trim()
                    if (line.isNotEmpty() && !line.startsWith("#")) {
                        val normalized = line.replace("\\", "/").lowercase(Locale.ROOT)
                        val fileName = normalized.substringAfterLast('/')
                        val song = byPath[normalized] ?: byFileName[fileName]
                        if (song != null && seenIds.add(song.id)) {
                            matchedIds.add(song.id)
                        }
                    }
                }
            }
        }
        val playlistName = inputUri.lastPathSegment
            ?.substringAfterLast('/')
            ?.substringBeforeLast('.')
            ?.ifBlank { "Imported Playlist" } ?: "Imported Playlist"

        return playlistName to matchedIds
    }
}
