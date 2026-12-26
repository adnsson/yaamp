package adnsson.musicplayer.ui.overlays

import adnsson.musicplayer.model.Song
import adnsson.musicplayer.state.AppController
import adnsson.musicplayer.state.AppData
import adnsson.musicplayer.state.artistGroupByName
import adnsson.musicplayer.ui.components.animation.SlideInOverlay
import adnsson.musicplayer.ui.dialogs.AddToPlaylistDialog
import adnsson.musicplayer.ui.screens.detail.SongDetailScreen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

@Composable
internal fun SongDetailOverlay(app: AppController, data: AppData) {
    val nav = app.nav
    val actions = app.actions
    val settings = app.settings
    val selectedSong = rememberLastNonNull(nav.selectedSongDetail)
    // Pakai data terbaru dari library agar hasil edit tag langsung terlihat di layar detail.
    val song = selectedSong?.let { data.songsById[it.id] } ?: selectedSong
    var songForPlaylistPicker by remember { mutableStateOf<Song?>(null) }

    val isTopMost = nav.selectedSongDetail != null &&
        !nav.showSettingsModal &&
        !nav.showStandaloneEqualizer

    SlideInOverlay(
        visible = nav.selectedSongDetail != null,
        isTopMost = isTopMost,
        onDismiss = {
            songForPlaylistPicker = null
            nav.selectedSongDetail = null
        }
    ) {
        if (song != null) {
            SongDetailScreen(
                song = song,
                repository = app.repository,
                isFavorite = song.id in settings.favoriteSongIds,
                hasMiniPlayer = data.hasMiniPlayer && !nav.showNowPlaying,
                onBack = {
                    songForPlaylistPicker = null
                    nav.selectedSongDetail = null
                },
                onPlay = {
                    actions.play(listOf(song), 0)
                },
                onToggleFavorite = {
                    settings.toggleFavoriteSong(song.id)
                },
                onOpenArtist = { artistName ->
                    artistGroupByName(data.allSongs, artistName)?.let {
                        nav.showNowPlaying = false
                        nav.selectedAlbum = null
                        nav.selectedArtist = it
                        nav.selectedSongDetail = null
                    }
                },
                onPlayNext = {
                    actions.playNext(listOf(song))
                },
                onAddToQueue = {
                    actions.addToQueue(listOf(song))
                },
                onAddToPlaylist = {
                    songForPlaylistPicker = song
                },
                onDeleteSong = {
                    actions.deleteSongsFromDevice(listOf(song))
                    songForPlaylistPicker = null
                    nav.selectedSongDetail = null
                },
                onTagsSaved = actions.onTagsSaved
            )
        }
    }

    songForPlaylistPicker?.let { targetSong ->
        AddToPlaylistDialog(
            playlists = data.playlists,
            songs = listOf(targetSong),
            allSongsMap = data.songsById,
            onDismiss = { songForPlaylistPicker = null },
            onSelectPlaylist = { playlistId ->
                actions.addToPlaylist(playlistId, listOf(targetSong))
                songForPlaylistPicker = null
            },
            onCreatePlaylistAndAdd = { name ->
    actions.createPlaylistAndAdd(name, listOf(targetSong))
    songForPlaylistPicker = null
}
        )
    }
}
