package adnsson.musicplayer.ui.overlays

import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import adnsson.musicplayer.ui.components.player.MiniPlayerBar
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
            Box(modifier = Modifier.fillMaxSize()) {
                SongDetailScreen(
                    song = song,
                    repository = app.repository,
                    isFavorite = song.id in settings.favoriteSongIds,
                    hasMiniPlayer = data.hasMiniPlayer,
                    onBack = {
                        songForPlaylistPicker = null
                        nav.selectedSongDetail = null
                    },
                    onPlay = {
                        actions.play(listOf(song), 0)
                        // Tutup detail agar satu kali back dari Now Playing kembali ke layar sebelumnya.
                        songForPlaylistPicker = null
                        nav.selectedSongDetail = null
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
                if (data.hasMiniPlayer) {
                    SongDetailMiniPlayer(
                        app = app,
                        data = data,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            // Di atas tag editor (SlideInOverlay memakai zIndex 20), sama seperti dari album.
                            .zIndex(21f)
                            .navigationBarsPadding()
                    )
                }
            }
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

@Composable
private fun SongDetailMiniPlayer(app: AppController, data: AppData, modifier: Modifier) {
    val nav = app.nav
    val player = app.player
    val playback = data.playback
    val currentSong = playback.currentSong ?: return

    val queue = playback.queue
    val index = queue.indexOfFirst { it.id == currentSong.id }
    val wrap = playback.repeatMode == Player.REPEAT_MODE_ALL && queue.size > 1
    val previousSong = if (index < 0) null else queue.getOrNull(index - 1) ?: queue.lastOrNull().takeIf { wrap }
    val nextSong = if (index < 0) null else queue.getOrNull(index + 1) ?: queue.firstOrNull().takeIf { wrap }

    Box(modifier = modifier) {
        MiniPlayerBar(
            song = currentSong,
            isDismissed = nav.isMiniPlayerDismissed,
            isPlaying = playback.isPlaying,
            onPrev = { player.previous() },
            onPlayPause = { player.togglePlayPause() },
            onNext = { player.next() },
            onExpandNowPlaying = {
                nav.isMiniPlayerDismissed = false
                nav.selectedSongDetail = null
                nav.showNowPlaying = true
            },
            onDismiss = { nav.isMiniPlayerDismissed = true },
            isFullRounded = true,
            swipeTrackChangeEnabled = app.settings.miniPlayerSwipeEnabled,
            previousSong = previousSong,
            nextSong = nextSong
        )
    }
}
