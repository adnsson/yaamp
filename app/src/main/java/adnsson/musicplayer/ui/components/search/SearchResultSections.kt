package adnsson.musicplayer.ui.components.search

import adnsson.musicplayer.R
import adnsson.musicplayer.data.search.HOME_SEARCH_SECTION_LIMIT
import adnsson.musicplayer.data.search.HomeSearchBuckets
import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.ArtistGroup
import adnsson.musicplayer.model.FolderGroup
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.SearchFilter
import adnsson.musicplayer.model.SearchHistoryItemType
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.library.SongPreferenceCard
import adnsson.musicplayer.ui.components.search.HomeSearchCard
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import adnsson.musicplayer.util.PreferenceCategoryHeader
import adnsson.musicplayer.util.groupPositionFor
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

internal fun LazyListScope.searchResultSections(
    ranked: HomeSearchBuckets,
    isAllFilter: Boolean,
    currentSongId: Long?,
    onSelectFilter: (SearchFilter) -> Unit,
    onRecord: (title: String, subtitle: String, coverUri: Any?, type: SearchHistoryItemType) -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onOpenArtist: (ArtistGroup) -> Unit,
    onOpenAlbum: (AlbumGroup) -> Unit,
    onOpenFolder: (FolderGroup) -> Unit,
    onOpenPlaylist: (PlaylistEntity) -> Unit
) {
    resultSection(
        "songs", R.string.home_search_section_songs, ranked.songs, isAllFilter,
        onShowAll = { onSelectFilter(SearchFilter.SONGS) },
        itemKey = { "home_search_song_${it.id}" }
    ) { index, song, position ->
        SongPreferenceCard(
            song = song,
            position = position,
            isCurrent = song.id == currentSongId,
            onClick = {
                onRecord(song.title, song.artist, song.albumArtUri, SearchHistoryItemType.SONG)
                onPlaySongs(ranked.songs, index)
            }
        )
    }
    resultSection(
        "artists", R.string.home_search_section_artists, ranked.artists, isAllFilter,
        onShowAll = { onSelectFilter(SearchFilter.ARTISTS) },
        itemKey = { "home_search_artist_${it.name}" }
    ) { _, artist, position ->
        val subtitle = stringResource(
            R.string.home_search_artist_subtitle,
            quantityText(R.plurals.home_search_albums_count, artist.albumCount),
            quantityText(R.plurals.home_search_songs_count, artist.songCount)
        )
        HomeSearchCard(
            title = artist.name,
            subtitle = subtitle,
            coverUri = artist.coverUri,
            circleCover = true,
            position = position,
            onClick = {
                onRecord(artist.name, subtitle, artist.coverUri, SearchHistoryItemType.ARTIST)
                onOpenArtist(artist)
            }
        )
    }
    resultSection(
        "albums", R.string.home_search_section_albums, ranked.albums, isAllFilter,
        onShowAll = { onSelectFilter(SearchFilter.ALBUMS) },
        itemKey = { "home_search_album_${it.id}" }
    ) { _, album, position ->
        HomeSearchCard(
            title = album.title,
            subtitle = album.artist,
            coverUri = album.coverUri,
            circleCover = false,
            position = position,
            onClick = {
                onRecord(album.title, album.artist, album.coverUri, SearchHistoryItemType.ALBUM)
                onOpenAlbum(album)
            }
        )
    }
    resultSection(
        "folders", R.string.home_search_section_folders, ranked.folders, isAllFilter,
        onShowAll = { onSelectFilter(SearchFilter.FOLDERS) },
        itemKey = { "home_search_folder_${it.path}" }
    ) { _, folder, position ->
        val subtitle = quantityText(R.plurals.home_search_songs_count, folder.songCount)
        HomeSearchCard(
            title = folder.name,
            subtitle = subtitle,
            coverUri = folder.coverUri,
            circleCover = false,
            position = position,
            onClick = {
                onRecord(folder.name, subtitle, folder.coverUri, SearchHistoryItemType.FOLDER)
                onOpenFolder(folder)
            }
        )
    }
    resultSection(
        "playlists", R.string.home_search_section_playlists, ranked.playlists, isAllFilter,
        onShowAll = { onSelectFilter(SearchFilter.PLAYLISTS) },
        itemKey = { "home_search_playlist_${it.id}" }
    ) { _, playlist, position ->
        val subtitle = quantityText(R.plurals.home_search_songs_count, playlist.trackIds.size)
        HomeSearchCard(
            title = playlist.name,
            subtitle = subtitle,
            coverUri = null,
            circleCover = false,
            position = position,
            onClick = {
                onRecord(playlist.name, subtitle, null, SearchHistoryItemType.PLAYLIST)
                onOpenPlaylist(playlist)
            }
        )
    }
}

private fun <T> LazyListScope.resultSection(
    key: String,
    @StringRes titleRes: Int,
    items: List<T>,
    isAllFilter: Boolean,
    onShowAll: () -> Unit,
    itemKey: (T) -> Any,
    row: @Composable (index: Int, item: T, position: GroupPosition) -> Unit
) {
    if (items.isEmpty()) return
    val shown = if (isAllFilter) items.take(HOME_SEARCH_SECTION_LIMIT) else items
    item(key = "home_search_hdr_$key") {
        HomeSearchHeader(
            title = stringResource(titleRes),
            total = items.size,
            showAllButton = isAllFilter && items.size > HOME_SEARCH_SECTION_LIMIT,
            onShowAll = onShowAll
        )
    }
    itemsIndexed(shown, key = { _, item -> itemKey(item) }) { index, item ->
        row(index, item, groupPositionFor(index, shown.size))
    }
}

@Composable
private fun HomeSearchHeader(
    title: String,
    total: Int,
    showAllButton: Boolean,
    onShowAll: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.weight(1f)) { PreferenceCategoryHeader(title) }
        if (showAllButton) {
            TextButton(onClick = onShowAll, modifier = Modifier.padding(end = Dimens.Space8)) {
                Text(stringResource(R.string.home_search_show_all, total))
            }
        }
    }
}
