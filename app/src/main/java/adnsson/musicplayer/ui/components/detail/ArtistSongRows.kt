package adnsson.musicplayer.ui.components.detail

import adnsson.musicplayer.ui.components.feedback.TapLock
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.model.SongSortOption
import adnsson.musicplayer.ui.components.library.SongPreferenceCard
import adnsson.musicplayer.util.LocalizedCategoryHeader
import adnsson.musicplayer.util.PreferenceCategoryHeader
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.snapshots.SnapshotStateList

internal fun LazyListScope.artistSongRows(
    rows: List<ArtistSongRow>,
    artistSongs: List<Song>,
    songSort: SongSortOption,
    songSortAscending: Boolean,
    currentSongId: Long?,
    isPlaying: Boolean,
    isSelectionMode: Boolean,
    isLocked: Boolean,
    selectedSongIds: SnapshotStateList<Long>,
    favoriteSongIds: Set<Long>,
    onStartSelection: (Long) -> Unit,
    onTogglePlayPause: (() -> Unit)?,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onPlayNext: (List<Song>) -> Unit,
    onAddToQueue: (List<Song>) -> Unit,
    onToggleFavoriteSongs: ((List<Song>) -> Unit)?,
    onRequestPlaylist: (List<Song>) -> Unit,
    onRequestDelete: (List<Song>) -> Unit
) {
    itemsIndexed(
        items = rows,
        key = { idx, row ->
            when (row) {
                is ArtistSongRow.AlbumHeader -> "alb_hdr_${row.albumId}_$idx"
                is ArtistSongRow.LetterHeader -> "ltr_hdr_${row.letter}_$idx"
                is ArtistSongRow.TrackItem -> "${songSort.name}_${songSortAscending}_${row.song.id}"
            }
        },
        contentType = { _, row ->
            when (row) {
                is ArtistSongRow.TrackItem -> "track"
                else -> "header"
            }
        }
    ) { _, row ->
        when (row) {
            is ArtistSongRow.AlbumHeader -> PreferenceCategoryHeader(row.albumTitle)
            is ArtistSongRow.LetterHeader -> LocalizedCategoryHeader(row.letter)
            is ArtistSongRow.TrackItem -> {
                val song = row.song
                val isSelected = selectedSongIds.contains(song.id)
                TapLock(locked = isLocked) {
                    SongPreferenceCard(
                        song = song,
                        position = row.positionInAlbum,
                        trackNumber = row.trackNumber,
                        isCurrent = song.id == currentSongId,
                        isPlaying = isPlaying,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected,
                        isFavorite = favoriteSongIds.contains(song.id),
                        onTogglePlayPause = onTogglePlayPause,
                        onPlayNext = { onPlayNext(listOf(song)) },
                        onAddToQueue = { onAddToQueue(listOf(song)) },
                        onAddToPlaylist = { onRequestPlaylist(listOf(song)) },
                        onToggleFavorite = onToggleFavoriteSongs?.let { toggle -> { toggle(listOf(song)) } },
                        onDeleteFromDevice = { onRequestDelete(listOf(song)) },
                        detailOnClick = true,
                        onSelect = { onStartSelection(song.id) },
                        onClick = {
                            if (isSelectionMode) {
                                if (isSelected) selectedSongIds.remove(song.id)
                                else selectedSongIds.add(song.id)
                            } else {
                                onPlaySongs(artistSongs, row.flatIndex)
                            }
                        }
                    )
                }
            }
        }
    }
}
