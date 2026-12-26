package adnsson.musicplayer.data.search

import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.ArtistGroup
import adnsson.musicplayer.model.FolderGroup
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.SearchHistoryEntry
import adnsson.musicplayer.model.SearchHistoryItemType
import adnsson.musicplayer.model.Song
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

internal fun openSearchHistoryEntry(
    entry: SearchHistoryEntry,
    candidateSongs: List<Song>,
    artists: List<ArtistGroup>,
    albums: List<AlbumGroup>,
    folders: List<FolderGroup>,
    playlists: List<PlaylistEntity>,
    onSelected: (SearchHistoryEntry) -> Unit,
    onFallback: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onOpenArtist: (ArtistGroup) -> Unit,
    onOpenAlbum: (AlbumGroup) -> Unit,
    onOpenFolder: (FolderGroup) -> Unit,
    onOpenPlaylist: (PlaylistEntity) -> Unit
) {
    val targetTitle = entry.title.trim()
    val targetSubtitle = entry.subtitle.trim()
    fun findSongIndex(title: String, artist: String): Int {
        if (title.isEmpty()) return -1
        if (artist.isNotEmpty()) {
            val exactBoth = candidateSongs.indexOfFirst {
                it.title.trim().equals(title, ignoreCase = true) &&
                    it.artist.trim().equals(artist, ignoreCase = true)
            }
            if (exactBoth >= 0) return exactBoth
        }
        return candidateSongs.indexOfFirst {
            it.title.trim().equals(title, ignoreCase = true)
        }
    }

    when (entry.type) {
        SearchHistoryItemType.SONG -> {
            val matchedIdx = findSongIndex(targetTitle, targetSubtitle)
            if (matchedIdx >= 0) {
                onSelected(entry)
                onPlaySongs(candidateSongs, matchedIdx)
            } else {
                onFallback()
            }
        }

        SearchHistoryItemType.ARTIST -> {
            val matchedArtist = artists.firstOrNull {
                it.name.trim().equals(targetTitle, ignoreCase = true)
            }
            if (matchedArtist != null) {
                onSelected(entry)
                onOpenArtist(matchedArtist)
            } else {
                onFallback()
            }
        }

        SearchHistoryItemType.ALBUM -> {
            val matchedAlbum = albums.firstOrNull {
                it.title.trim().equals(targetTitle, ignoreCase = true) &&
                    (targetSubtitle.isBlank() || it.artist.trim().equals(targetSubtitle, ignoreCase = true))
            } ?: albums.firstOrNull {
                it.title.trim().equals(targetTitle, ignoreCase = true)
            }

            if (matchedAlbum != null) {
                onSelected(entry)
                onOpenAlbum(matchedAlbum)
            } else {
                onFallback()
            }
        }

        SearchHistoryItemType.FOLDER -> {
            val matchedFolder = folders.firstOrNull {
                it.name.trim().equals(targetTitle, ignoreCase = true) &&
                    (entry.coverUri == null || it.coverUri?.toString() == entry.coverUri)
            } ?: folders.firstOrNull {
                it.name.trim().equals(targetTitle, ignoreCase = true)
            }

            if (matchedFolder != null) {
                onSelected(entry)
                onOpenFolder(matchedFolder)
            } else {
                onFallback()
            }
        }

        SearchHistoryItemType.PLAYLIST -> {
            val matchedPlaylist = playlists.firstOrNull {
                it.name.trim().equals(targetTitle, ignoreCase = true)
            }
            if (matchedPlaylist != null) {
                onSelected(entry)
                onOpenPlaylist(matchedPlaylist)
            } else {
                onFallback()
            }
        }

        else -> {
            val matchedArtist = artists.firstOrNull { it.name.trim().equals(targetTitle, ignoreCase = true) }
            val matchedAlbum = albums.firstOrNull { it.title.trim().equals(targetTitle, ignoreCase = true) }
            val matchedSongIdx = findSongIndex(targetTitle, targetSubtitle)
            val matchedFolder = folders.firstOrNull { it.name.trim().equals(targetTitle, ignoreCase = true) }
            val matchedPlaylist = playlists.firstOrNull { it.name.trim().equals(targetTitle, ignoreCase = true) }

            when {
                matchedArtist != null -> {
                    onSelected(entry.copy(type = SearchHistoryItemType.ARTIST))
                    onOpenArtist(matchedArtist)
                }
                matchedAlbum != null -> {
                    onSelected(entry.copy(type = SearchHistoryItemType.ALBUM))
                    onOpenAlbum(matchedAlbum)
                }
                matchedSongIdx >= 0 -> {
                    onSelected(entry.copy(type = SearchHistoryItemType.SONG))
                    onPlaySongs(candidateSongs, matchedSongIdx)
                }
                matchedFolder != null -> {
                    onSelected(entry.copy(type = SearchHistoryItemType.FOLDER))
                    onOpenFolder(matchedFolder)
                }
                matchedPlaylist != null -> {
                    onSelected(entry.copy(type = SearchHistoryItemType.PLAYLIST))
                    onOpenPlaylist(matchedPlaylist)
                }
                else -> onFallback()
            }
        }
    }
}
