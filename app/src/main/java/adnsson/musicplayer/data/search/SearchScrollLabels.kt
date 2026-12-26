package adnsson.musicplayer.data.search

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

internal fun buildSearchScrollLabels(
    isSearchOpen: Boolean,
    hasTopSearchBar: Boolean,
    showHistoryState: Boolean,
    historySections: List<HistoryCategorySection>,
    ranked: HomeSearchBuckets,
    isAllFilter: Boolean
): List<String> {
    val rankedSongs = ranked.songs
    val rankedArtists = ranked.artists
    val rankedAlbums = ranked.albums
    val rankedFolders = ranked.folders
    val rankedPlaylists = ranked.playlists
    return buildList {
        if (!isSearchOpen || hasTopSearchBar) {
            add("#")
        }
        if (showHistoryState) {
            add("#")
            if (historySections.isNotEmpty()) {
                for (section in historySections) {
                    add(section.entries.first().title)
                    for (entry in section.entries) {
                        add(entry.title)
                    }
                }
            } else {
                add("#")
            }
        } else if (ranked.isEmpty) {
            add("#")
        } else {
            if (rankedSongs.isNotEmpty()) {
                val shown = if (isAllFilter) rankedSongs.take(HOME_SEARCH_SECTION_LIMIT) else rankedSongs
                add(shown.first().title)
                shown.forEach { add(it.title) }
            }
            if (rankedArtists.isNotEmpty()) {
                val shown = if (isAllFilter) rankedArtists.take(HOME_SEARCH_SECTION_LIMIT) else rankedArtists
                add(shown.first().name)
                shown.forEach { add(it.name) }
            }
            if (rankedAlbums.isNotEmpty()) {
                val shown = if (isAllFilter) rankedAlbums.take(HOME_SEARCH_SECTION_LIMIT) else rankedAlbums
                add(shown.first().title)
                shown.forEach { add(it.title) }
            }
            if (rankedFolders.isNotEmpty()) {
                val shown = if (isAllFilter) rankedFolders.take(HOME_SEARCH_SECTION_LIMIT) else rankedFolders
                add(shown.first().name)
                shown.forEach { add(it.name) }
            }
            if (rankedPlaylists.isNotEmpty()) {
                val shown = if (isAllFilter) rankedPlaylists.take(HOME_SEARCH_SECTION_LIMIT) else rankedPlaylists
                add(shown.first().name)
                shown.forEach { add(it.name) }
            }
        }
    }
}
