package adnsson.musicplayer.state

import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.HomeTopLists
import adnsson.musicplayer.model.LocalMix
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.model.TopAlbumItem
import adnsson.musicplayer.model.TopArtistItem
import adnsson.musicplayer.R
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun buildLocalMixes(
    context: Context,
    allSongs: List<Song>,
    mostPlayedSongs: List<Song>,
    lastAddedSongs: List<Song>
): List<LocalMix> {
    if (allSongs.isEmpty()) return emptyList()
    val mixes = mutableListOf<LocalMix>()

    fun distinctCovers(list: List<Song>): List<Uri> {
        val seen = HashSet<Long>(4)
        val distinct = ArrayList<Uri>(4)
        for (song in list) {
            if (seen.add(song.albumId)) {
                distinct.add(song.albumArtUri)
                if (distinct.size == 4) return distinct
            }
        }
        for (song in list) {
            distinct.add(song.albumArtUri)
            if (distinct.size == 4) break
        }
        return distinct
    }

    val discover = allSongs.shuffled().take(25)
    if (discover.size >= 4) {
        mixes.add(
            LocalMix(
                id = "discover",
                title = "Discover Mix",
                subtitle = discover.asSequence().map { it.artist }.distinct().take(3).joinToString(", "),
                songs = discover,
                coverUris = distinctCovers(discover)
            )
        )
    }

    if (mostPlayedSongs.size >= 4) {
        val topTracks = mostPlayedSongs.take(25)
        mixes.add(
            LocalMix(
                id = "replay",
                title = "Replay Mix",
                subtitle = topTracks.asSequence().map { it.artist }.distinct().take(3).joinToString(", "),
                songs = topTracks,
                coverUris = distinctCovers(topTracks)
            )
        )
    }

    if (lastAddedSongs.size >= 4) {
        val fresh = lastAddedSongs.take(25)
        mixes.add(
            LocalMix(
                id = "fresh",
                title = "Fresh Additions",
                subtitle = fresh.asSequence().map { it.artist }.distinct().take(3).joinToString(", "),
                songs = fresh,
                coverUris = distinctCovers(fresh)
            )
        )
    }

    val topGenres = allSongs
        .filter { it.genre.isNotBlank() && !it.genre.equals("unknown", ignoreCase = true) }
        .groupBy { it.genre.trim() }
        .filter { it.value.size >= 4 }
        .entries
        .sortedByDescending { it.value.size }
        .take(4)

    topGenres.forEach { (genreName, genreSongs) ->
        val mixTracks = genreSongs.shuffled().take(25)
        mixes.add(
            LocalMix(
                id = "genre_$genreName",
                title = "$genreName Mix",
                subtitle = mixTracks.asSequence().map { it.artist }.distinct().take(3).joinToString(", "),
                songs = mixTracks,
                coverUris = distinctCovers(mixTracks)
            )
        )
    }

    val decades = listOf(
        "2020s Mix" to (2020..2029),
        "2010s Mix" to (2010..2019),
        "2000s Mix" to (2000..2009),
        "Classics Mix" to (1950..1999)
    )
    decades.forEach { (title, range) ->
        val eraSongs = allSongs.filter { it.year in range }.shuffled().take(25)
        if (eraSongs.size >= 4) {
            mixes.add(
                LocalMix(
                    id = "era_${range.first}",
                    title = title,
                    subtitle = eraSongs.asSequence().map { it.artist }.distinct().take(3).joinToString(", "),
                    songs = eraSongs,
                    coverUris = distinctCovers(eraSongs)
                )
            )
        }
    }

    val topArtistGroups = allSongs
        .flatMap { song -> song.artistNames.map { it to song } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, tracks) -> tracks.distinctBy { it.id } }
        .filter { it.value.size >= 4 }
        .entries
        .sortedByDescending { it.value.size }
        .take(3)

    topArtistGroups.forEach { (artistName, artistSongs) ->
        val mixTracks = artistSongs.shuffled().take(25)
        val albumCount = artistSongs.asSequence().map { it.album }.distinct().count()
        mixes.add(
            LocalMix(
                id = "artist_$artistName",
                title = "$artistName Mix",
                subtitle = context.getString(R.string.mix_artist_subtitle, artistSongs.size, albumCount),
                songs = mixTracks,
                coverUris = distinctCovers(mixTracks)
            )
        )
    }

    return mixes
}

suspend fun computeHomeTopLists(songs: List<Song>, playCounts: Map<Long, Int>): HomeTopLists =
    withContext(Dispatchers.Default) {
        if (songs.isEmpty()) return@withContext HomeTopLists.Empty
        val artists = songs
            .flatMap { song -> song.artistNames.map { it to song } }
            .groupBy({ it.first }, { it.second })
            .map { (name, rawTracks) ->
                val tracks = rawTracks.distinctBy { it.id }
                TopArtistItem(name = name, songs = tracks, totalPlays = tracks.sumOf { playCounts[it.id] ?: 0 })
            }
            .sortedWith(
                compareByDescending<TopArtistItem> { it.totalPlays }
                    .thenByDescending { it.songs.size }
                    .thenBy { it.name.lowercase() }
            )
            .take(10)
        val albums = songs.groupBy { it.albumId }
            .map { (albumId, tracks) ->
                val first = tracks.first()
                TopAlbumItem(
                    album = AlbumGroup(
                        id = albumId,
                        title = first.album,
                        artist = first.artist,
                        year = tracks.maxOf { it.year },
                        coverUri = first.albumArtUri,
                        songs = tracks
                    ),
                    totalPlays = tracks.sumOf { playCounts[it.id] ?: 0 }
                )
            }
            .sortedWith(
                compareByDescending<TopAlbumItem> { it.totalPlays }
                    .thenByDescending { it.album.songs.size }
                    .thenBy { it.album.title.lowercase() }
            )
            .take(10)
        HomeTopLists(artists, albums)
    }

suspend fun computeHomeMixes(
    context: Context,
    songs: List<Song>,
    mostPlayedSongs: List<Song>,
    lastAddedSongs: List<Song>
): List<LocalMix> = withContext(Dispatchers.Default) {
    if (songs.isEmpty()) emptyList() else buildLocalMixes(context, songs, mostPlayedSongs, lastAddedSongs)
}

@Composable
fun localizedMixTitle(mix: LocalMix): String {
    val id = mix.id
    return when {
        id == "discover" -> stringResource(R.string.mix_discover)
        id == "replay" -> stringResource(R.string.mix_replay)
        id == "fresh" -> stringResource(R.string.mix_fresh)
        id == "era_2020" -> stringResource(R.string.mix_era_2020)
        id == "era_2010" -> stringResource(R.string.mix_era_2010)
        id == "era_2000" -> stringResource(R.string.mix_era_2000)
        id == "era_1950" -> stringResource(R.string.mix_classics)
        id.startsWith("genre_") -> stringResource(R.string.mix_name_format, id.removePrefix("genre_"))
        id.startsWith("artist_") -> stringResource(R.string.mix_name_format, id.removePrefix("artist_"))
        else -> mix.title
    }
}
