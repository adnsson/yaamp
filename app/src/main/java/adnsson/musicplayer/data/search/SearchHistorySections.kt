package adnsson.musicplayer.data.search

import adnsson.musicplayer.R
import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.ArtistGroup
import adnsson.musicplayer.model.FolderGroup
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.SearchHistoryEntry
import adnsson.musicplayer.model.SearchHistoryItemType
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

internal fun buildHistorySections(
    entries: List<SearchHistoryEntry>,
    artists: List<ArtistGroup>,
    albums: List<AlbumGroup>,
    playlists: List<PlaylistEntity>,
    folders: List<FolderGroup>
): List<HistoryCategorySection> {
    if (entries.isEmpty()) return emptyList()
    val grouped = LinkedHashMap<SearchHistoryItemType, MutableList<SearchHistoryEntry>>().apply {
        put(SearchHistoryItemType.SONG, ArrayList())
        put(SearchHistoryItemType.ARTIST, ArrayList())
        put(SearchHistoryItemType.ALBUM, ArrayList())
        put(SearchHistoryItemType.PLAYLIST, ArrayList())
        put(SearchHistoryItemType.FOLDER, ArrayList())
    }

    for (entry in entries) {
        val resolvedType = when (entry.type) {
            SearchHistoryItemType.SONG,
            SearchHistoryItemType.ARTIST,
            SearchHistoryItemType.ALBUM,
            SearchHistoryItemType.PLAYLIST,
            SearchHistoryItemType.FOLDER -> entry.type
            else -> {
                val target = entry.title.trim()
                when {
                    artists.any { it.name.trim().equals(target, ignoreCase = true) } ->
                    SearchHistoryItemType.ARTIST
                    albums.any { it.title.trim().equals(target, ignoreCase = true) } ->
                    SearchHistoryItemType.ALBUM
                    playlists.any { it.name.trim().equals(target, ignoreCase = true) } ->
                    SearchHistoryItemType.PLAYLIST
                    folders.any { it.name.trim().equals(target, ignoreCase = true) } ->
                    SearchHistoryItemType.FOLDER
                    else -> SearchHistoryItemType.SONG
                }
            }
        }
        grouped.getValue(resolvedType).add(entry)
    }

    return listOf(
        HistoryCategorySection(
            type = SearchHistoryItemType.SONG,
            titleRes = R.string.home_search_section_songs,
            entries = grouped.getValue(SearchHistoryItemType.SONG)
        ),
        HistoryCategorySection(
            type = SearchHistoryItemType.ARTIST,
            titleRes = R.string.home_search_section_artists,
            entries = grouped.getValue(SearchHistoryItemType.ARTIST)
        ),
        HistoryCategorySection(
            type = SearchHistoryItemType.ALBUM,
            titleRes = R.string.home_search_section_albums,
            entries = grouped.getValue(SearchHistoryItemType.ALBUM)
        ),
        HistoryCategorySection(
            type = SearchHistoryItemType.PLAYLIST,
            titleRes = R.string.home_search_section_playlists,
            entries = grouped.getValue(SearchHistoryItemType.PLAYLIST)
        ),
        HistoryCategorySection(
            type = SearchHistoryItemType.FOLDER,
            titleRes = R.string.home_search_section_folders,
            entries = grouped.getValue(SearchHistoryItemType.FOLDER)
        )
    ).filter { it.entries.isNotEmpty() }
}
