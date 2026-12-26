package adnsson.musicplayer.state

import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.HomePinKey
import adnsson.musicplayer.model.HomePinnedFavoriteItem
import adnsson.musicplayer.model.HomePinnedItemType
import adnsson.musicplayer.model.HomeTopLists
import adnsson.musicplayer.model.LocalMix
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.R
import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal const val PLAY_COUNT_PREFS = "song_play_counts"
private const val PLAY_COUNT_THRESHOLD_MS = 30_000L
private const val PLAY_COUNT_TICK_MS = 1_000L
internal const val KEY_RECENT_HISTORY = "recent_history_ids"
internal const val MAX_HISTORY = 50

@Immutable
class PlayStats(
    val playCounts: Map<Long, Int>,
    val recentHistoryIds: List<Long>,
    val clearHistory: () -> Unit
)

@Composable
fun rememberPlayStats(allSongs: List<Song>, currentSongId: Long?, isPlaying: Boolean): PlayStats {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PLAY_COUNT_PREFS, Context.MODE_PRIVATE) }
    var playCounts: Map<Long, Int> by remember { mutableStateOf(emptyMap()) }
    var recentHistoryIds by remember {
        mutableStateOf(
            prefs.getString(KEY_RECENT_HISTORY, "")
                .orEmpty().split(',').mapNotNull { it.toLongOrNull() }
        )
    }

    LaunchedEffect(allSongs) {
        if (allSongs.isNotEmpty()) {
            playCounts = withContext(Dispatchers.IO) {
                val allPrefs = prefs.all
                allSongs.associate { song ->
                    song.id to ((allPrefs[song.id.toString()] as? Int) ?: 0)
                }
            }
        }
    }

    val isPlayingNow by rememberUpdatedState(isPlaying)
    val songsNow by rememberUpdatedState(allSongs)

    LaunchedEffect(currentSongId) {
        val id = currentSongId ?: return@LaunchedEffect

        val updatedHistory = (listOf(id) + recentHistoryIds.filterNot { it == id }).take(MAX_HISTORY)
        recentHistoryIds = updatedHistory
        prefs.edit().putString(KEY_RECENT_HISTORY, updatedHistory.joinToString(",")).apply()

        // Jumlah putar: hanya bertambah setelah lagu benar-benar diputar sampai ambang (30 detik atau separuh
        // durasi, mana yang lebih kecil). Skip cepat dan lagu hasil restore sesi yang tidak diputar tidak dihitung.
        val durationMs = songsNow.firstOrNull { it.id == id }?.durationMs ?: 0L
        val thresholdMs = if (durationMs > 0L) minOf(PLAY_COUNT_THRESHOLD_MS, durationMs / 2) else PLAY_COUNT_THRESHOLD_MS
        var playedMs = 0L
        while (playedMs < thresholdMs) {
            delay(PLAY_COUNT_TICK_MS)
            if (isPlayingNow) playedMs += PLAY_COUNT_TICK_MS
        }
        val nextCount = (playCounts[id] ?: prefs.getInt(id.toString(), 0)) + 1
        prefs.edit().putInt(id.toString(), nextCount).apply()
        playCounts = playCounts + (id to nextCount)
    }

    return PlayStats(playCounts, recentHistoryIds) {
        recentHistoryIds = emptyList()
        prefs.edit().remove(KEY_RECENT_HISTORY).apply()
    }
}

@Immutable
class HomeData(
    val lastAddedSongs: List<Song>,
    val mostPlayedSongs: List<Song>,
    val historySongs: List<Song>,
    val topLists: HomeTopLists,
    val mixes: List<LocalMix>
)

@Composable
fun rememberHomeData(allSongs: List<Song>, songsById: Map<Long, Song>, stats: PlayStats): HomeData {
    val context = LocalContext.current
    val playCounts = stats.playCounts
    val lastAdded by produceState(initialValue = emptyList<Song>(), allSongs) {
        value = withContext(Dispatchers.Default) {
            allSongs.sortedByDescending { it.dateAddedSeconds }
        }
    }
    val mostPlayed by produceState(initialValue = emptyList<Song>(), allSongs, playCounts) {
        value = withContext(Dispatchers.Default) {
            allSongs.filter { (playCounts[it.id] ?: 0) > 0 }
                .sortedByDescending { playCounts[it.id] ?: 0 }
        }
    }
    val history = remember(stats.recentHistoryIds, songsById) {
        stats.recentHistoryIds.mapNotNull { songsById[it] }
    }
    val topLists by produceState(initialValue = HomeTopLists.Empty, allSongs, playCounts) {
        value = computeHomeTopLists(allSongs, playCounts)
    }
    val mixes by produceState(
        initialValue = emptyList<LocalMix>(),
        allSongs, mostPlayed.isNotEmpty(), lastAdded.isNotEmpty()
    ) {
        value = computeHomeMixes(context, allSongs, mostPlayed, lastAdded)
    }
    return HomeData(lastAdded, mostPlayed, history, topLists, mixes)
}

/** Progres putar tiap playlist: (jumlah lagu terlewati + 1) ke total durasi yang sudah diputar. */
@Composable
fun rememberPlaylistProgress(
    playlists: List<PlaylistEntity>,
    songsById: Map<Long, Song>,
    currentSongId: Long?
): Map<Long, Pair<Int, Long>> = remember(playlists, songsById, currentSongId) {
    playlists.associate { pl ->
        val order = pl.playbackOrderIds.ifEmpty { pl.trackIds }
        val currentId = pl.currentTrackId
        if (!pl.hasStarted || currentId == null || order.isEmpty()) {
            pl.id to (0 to 0L)
        } else {
            val idx = order.indexOf(currentId)
            if (idx < 0) {
                pl.id to (0 to 0L)
            } else {
                val completedDuration = order.take(idx).sumOf { songsById[it]?.durationMs ?: 0L }
                val playedDuration = completedDuration + pl.lastPositionMs.coerceAtLeast(0L)
                pl.id to ((idx + 1) to playedDuration)
            }
        }
    }
}

fun buildPinnedAndFavoriteItems(
    context: Context,
    pinnedKeys: Set<String>,
    favoriteSongIds: Set<Long>,
    allSongs: List<Song>,
    songsById: Map<Long, Song>,
    playlists: List<PlaylistEntity>
): List<HomePinnedFavoriteItem> {
    val result = mutableListOf<HomePinnedFavoriteItem>()

    pinnedKeys.forEach { key ->
        when {
            key.startsWith(HomePinKey.SONG) -> {
                val id = key.removePrefix(HomePinKey.SONG).toLongOrNull() ?: return@forEach
                val song = songsById[id] ?: return@forEach
                result.add(
                    HomePinnedFavoriteItem(
                        id = key,
                        title = song.title,
                        subtitle = song.artist,
                        coverUri = song.albumArtUri,
                        type = HomePinnedItemType.SONG,
                        isPinned = true,
                        isFavorite = id in favoriteSongIds,
                        songs = listOf(song)
                    )
                )
            }
            key.startsWith(HomePinKey.ALBUM) -> {
                val id = key.removePrefix(HomePinKey.ALBUM).toLongOrNull() ?: return@forEach
                val songs = allSongs.filter { it.albumId == id }
                val first = songs.firstOrNull() ?: return@forEach
                val album = AlbumGroup(
                    id = id,
                    title = first.album,
                    artist = first.artist,
                    year = songs.maxOf { it.year },
                    coverUri = first.albumArtUri,
                    songs = songs
                )
                result.add(
                    HomePinnedFavoriteItem(
                        id = key,
                        title = album.title,
                        subtitle = album.artist,
                        coverUri = album.coverUri,
                        type = HomePinnedItemType.ALBUM,
                        isPinned = true,
                        songs = songs,
                        albumGroup = album
                    )
                )
            }
            key.startsWith(HomePinKey.ARTIST) -> {
                val name = key.removePrefix(HomePinKey.ARTIST)
                val songs = allSongs.filter { song -> song.artistNames.any { it.equals(name, ignoreCase = true) } }
                val first = songs.firstOrNull() ?: return@forEach
                result.add(
                    HomePinnedFavoriteItem(
                        id = key,
                        title = name,
                        subtitle = context.getString(R.string.songs_count_format, songs.size),
                        coverUri = first.albumArtUri,
                        type = HomePinnedItemType.ARTIST,
                        isPinned = true,
                        songs = songs
                    )
                )
            }
            key.startsWith(HomePinKey.PLAYLIST) -> {
                val id = key.removePrefix(HomePinKey.PLAYLIST).toLongOrNull() ?: return@forEach
                val pl = playlists.find { it.id == id } ?: return@forEach
                val firstCover = pl.trackIds.firstOrNull()?.let { songsById[it]?.albumArtUri }
                result.add(
                    HomePinnedFavoriteItem(
                        id = key,
                        title = pl.name,
                        subtitle = context.getString(R.string.songs_count_format, pl.trackIds.size),
                        coverUri = firstCover,
                        type = HomePinnedItemType.PLAYLIST,
                        isPinned = true,
                        playlistEntity = pl
                    )
                )
            }
        }
    }

    favoriteSongIds.forEach { favId ->
        val song = songsById[favId] ?: return@forEach
        result.add(
            HomePinnedFavoriteItem(
                id = "FAV:$favId",
                title = song.title,
                subtitle = song.artist,
                coverUri = song.albumArtUri,
                type = HomePinnedItemType.SONG,
                isPinned = false,
                isFavorite = true,
                songs = listOf(song)
            )
        )
    }
    return result
}

@Composable
fun rememberPinnedAndFavoriteItems(
    pinnedKeys: Set<String>,
    favoriteIds: Set<Long>,
    allSongs: List<Song>,
    songsById: Map<Long, Song>,
    playlists: List<PlaylistEntity>
): List<HomePinnedFavoriteItem> {
    val context = LocalContext.current
    val items by produceState(
        initialValue = emptyList<HomePinnedFavoriteItem>(),
        pinnedKeys, favoriteIds, allSongs, songsById, playlists
    ) {
        value = withContext(Dispatchers.Default) {
            buildPinnedAndFavoriteItems(context, pinnedKeys, favoriteIds, allSongs, songsById, playlists)
        }
    }
    return items
}
