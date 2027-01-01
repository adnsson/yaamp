package adnsson.musicplayer.ui.overlays

import adnsson.musicplayer.model.HomePinKey
import adnsson.musicplayer.state.AppController
import adnsson.musicplayer.state.AppData
import adnsson.musicplayer.ui.components.animation.SlideInOverlay
import adnsson.musicplayer.ui.dialogs.AddSongsBrowserDialog
import adnsson.musicplayer.ui.screens.detail.PlaylistDetailScreen
import androidx.compose.runtime.Composable
import kotlinx.coroutines.launch

@Composable
internal fun NewPlaylistSongPicker(app: AppController, data: AppData) {
    app.nav.newPlaylistForSongs?.let { created ->
        AddSongsBrowserDialog(
            playlistName = created.name,
            existingTrackIds = emptySet(),
            allSongs = data.allSongs,
            isCreateMode = true,
            onDismiss = { app.nav.newPlaylistForSongs = null },
            onConfirmAdd = { chosenIds ->
                app.scope.launch {
                    app.playlistDao.updatePlaylist(created.copy(trackIds = chosenIds))
                }
                app.nav.newPlaylistForSongs = null
            }
        )
    }
}

@Composable
internal fun PlaylistOverlay(app: AppController, data: AppData) {
    val nav = app.nav
    val settings = app.settings
    val dao = app.playlistDao
    val scope = app.scope

    val playlistId = rememberLastNonNull(nav.selectedPlaylistId)
    val activePl = data.playlists.find { it.id == playlistId }

    SlideInOverlay(
        visible = nav.selectedPlaylistId != null,
        isTopMost = nav.selectedSongDetail == null && !nav.showSettingsModal && !nav.showStandaloneEqualizer && !nav.showNowPlaying,
        onDismiss = { nav.selectedPlaylistId = null }
    ) {
        if (activePl != null) {
            PlaylistDetailScreen(
                playlist = activePl,
                allSongs = data.allSongs,
                playlists = data.playlists,
                onPlayNext = { list -> app.actions.playNext(list) },
                onAddToQueue = { list -> app.actions.addToQueue(list) },
                onAddToPlaylist = { id, list -> app.actions.addToPlaylist(id, list) },
                onCreatePlaylistAndAdd = { name, list -> app.actions.createPlaylistAndAdd(name, list) },
                allSongsMap = data.songsById,
                currentSongId = data.currentSong?.id,
                isPlaying = data.isPlaying,
                hasMiniPlayer = data.hasMiniPlayer,
                isPinnedToHome = HomePinKey.playlist(activePl.id) in settings.pinnedHomeKeys,
                onTogglePinPlaylistToHome = {
                    settings.togglePinnedKeys(listOf(HomePinKey.playlist(activePl.id)))
                },
                onEditPlaylist = { newName, newCoverUri ->
                    scope.launch {
                        dao.updatePlaylist(
                            activePl.copy(
                                name = newName,
                                coverUri = newCoverUri
                            )
                        )
                    }
                },
                pinnedSongIds = settings.pinnedSongIds,
                onPinSongsToHome = { list -> settings.togglePinnedKeys(list.map { HomePinKey.song(it.id) }) },
                onTogglePlayPause = { app.player.togglePlayPause() },
                onPrev = { app.player.previous() },
                onNext = { app.player.next() },
                onExpandNowPlaying = {
                    app.nav.isMiniPlayerDismissed = false
                    app.nav.showNowPlaying = true
                },
                onDismissMiniPlayer = { app.nav.isMiniPlayerDismissed = true },
                swipeTrackChangeEnabled = app.settings.miniPlayerSwipeEnabled,
                onBack = { nav.selectedPlaylistId = null },
                onPlayFromStart = {
                    nav.isMiniPlayerDismissed = false
                    app.player.playPlaylistFromStart(activePl, data.songsById)
                    nav.showNowPlaying = true
                },
                onShufflePlay = {
                    nav.isMiniPlayerDismissed = false
                    app.player.shufflePlaylist(activePl, data.songsById)
                    nav.showNowPlaying = true
                },
                onResumePlaylist = {
                    nav.isMiniPlayerDismissed = false
                    app.player.resumePlaylist(activePl, data.songsById)
                    nav.showNowPlaying = true
                },
                onExportM3u8 = { app.files.export(listOf(activePl)) },
                onDeletePlaylist = {
                    scope.launch {
                        dao.deletePlaylist(activePl)
                        nav.selectedPlaylistId = null
                    }
                },
                onAddSongsToPlaylist = { addedIds ->
                    scope.launch {
                        val merged = (activePl.trackIds + addedIds).distinct()
                        dao.updatePlaylist(activePl.copy(trackIds = merged))
                    }
                },
                onShuffleUpcoming = {
                    val queueIds = app.player.shuffleUpcomingInPlaylist(activePl)
                    if (queueIds != null) {
                        val inPlaylist = activePl.trackIds.toSet()
                        val ordered = queueIds.filter { it in inPlaylist }
                        val rest = activePl.trackIds.filterNot { it in ordered.toSet() }
                        scope.launch { dao.updatePlaylist(activePl.copy(trackIds = ordered + rest)) }
                    }
                    queueIds != null
                },
                onReorderTracks = { reorderedIds ->
                    scope.launch { dao.updatePlaylist(activePl.copy(trackIds = reorderedIds)) }
                },
                onRemoveSongsFromPlaylist = { removedIds ->
                    scope.launch {
                        val remainingIds = activePl.trackIds.filterNot { it in removedIds }
                        dao.updatePlaylist(
                            activePl.copy(
                                trackIds = remainingIds,
                                playbackOrderIds = activePl.playbackOrderIds.filterNot { it in removedIds },
                                currentTrackId = activePl.currentTrackId?.takeUnless { it in removedIds }
                            )
                        )
                    }
                },
                onPlaySpecificSong = { list, idx ->
                    nav.isMiniPlayerDismissed = false
                    app.player.playPlaylistAtIndex(activePl, list, idx)
                }
            )
        }
    }
}
