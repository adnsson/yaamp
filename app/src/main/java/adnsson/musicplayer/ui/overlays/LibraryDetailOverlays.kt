package adnsson.musicplayer.ui.overlays

import adnsson.musicplayer.ui.screens.detail.CategoryDetailScreen
import adnsson.musicplayer.model.HomePinKey
import adnsson.musicplayer.state.AppController
import adnsson.musicplayer.state.AppData
import adnsson.musicplayer.state.artistGroupByName
import adnsson.musicplayer.ui.components.animation.SlideInOverlay
import adnsson.musicplayer.ui.screens.detail.AlbumDetailScreen
import adnsson.musicplayer.ui.screens.detail.ArtistDetailScreen
import adnsson.musicplayer.ui.screens.detail.FolderDetailScreen
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay

private const val ARTIST_OVERLAY_CLOSE_DELAY_MS = 380L
@Composable
internal fun ArtistOverlay(app: AppController, data: AppData) {
    val nav = app.nav
    val actions = app.actions
    val settings = app.settings

    LaunchedEffect(nav.selectedArtist) {
        if (nav.selectedArtist == null) {
            delay(ARTIST_OVERLAY_CLOSE_DELAY_MS)
            nav.artistOnTopOfAlbum = false
        }
    }

    val artist = rememberLastNonNull(nav.selectedArtist)
    val isArtistTopMost = nav.selectedSongDetail == null &&
        (nav.selectedAlbum == null || nav.artistOnTopOfAlbum) &&
        !nav.showSettingsModal && !nav.showStandaloneEqualizer && !nav.showNowPlaying

    SlideInOverlay(
        visible = nav.selectedArtist != null,
        modifier = Modifier.fillMaxSize().zIndex(if (nav.artistOnTopOfAlbum) 2f else 0f),
        isTopMost = isArtistTopMost,
        onDismiss = { nav.selectedArtist = null }
    ) {
        if (artist != null) {
            ArtistDetailScreen(
                artist = artist,
                playlists = data.playlists,
                allSongsMap = data.songsById,
                currentSongId = data.currentSong?.id,
                isPlaying = data.isPlaying,
                hasMiniPlayer = data.hasMiniPlayer,
                isPinnedToHome = HomePinKey.artist(artist.name) in settings.pinnedHomeKeys,
                onTogglePinArtistToHome = { settings.togglePinnedKeys(listOf(HomePinKey.artist(artist.name))) },
                pinnedAlbumIds = settings.pinnedAlbumIds,
                onTogglePinAlbumToHome = { album ->
                    settings.togglePinnedKeys(listOf(HomePinKey.album(album.id)))
                },
                favoriteSongIds = settings.favoriteSongIds,
                onToggleFavoriteSongs = { list -> settings.toggleFavoriteSongs(list.map { it.id }) },
                onTogglePlayPause = { app.player.togglePlayPause() },
                onBack = { nav.selectedArtist = null },
                onSelectAlbum = { album ->
                    if (nav.artistOnTopOfAlbum && nav.selectedAlbum?.id == album.id) {
                        nav.selectedArtist = null
                    } else {
                        nav.artistOnTopOfAlbum = false
                        nav.selectedAlbum = album
                    }
                },
                onPlaySongs = { list, idx -> actions.play(list, idx) },
                onShuffleSongs = { list -> actions.shuffle(list) },
                onPlayNext = { list -> actions.playNext(list) },
                onAddToQueue = { list -> actions.addToQueue(list) },
                onAddToPlaylist = { playlistId, list -> actions.addToPlaylist(playlistId, list) },
                onCreatePlaylistAndAdd = { name, list -> actions.createPlaylistAndAdd(name, list) },
                onDeleteSongsFromDevice = actions.deleteSongsFromDevice
            )
        }
    }
}

@Composable
internal fun AlbumOverlay(app: AppController, data: AppData) {
    val nav = app.nav
    val actions = app.actions
    val settings = app.settings

    val selectedAlbum = rememberLastNonNull(nav.selectedAlbum)
    val albumGroups = data.lists.albums
    val album = remember(selectedAlbum, albumGroups) {
        selectedAlbum?.let { sel ->
            val ids = sel.songs.mapTo(HashSet()) { it.id }
            albumGroups.firstOrNull { g -> g.songs.any { it.id in ids } } ?: sel
        }
    }
    val isAlbumTopMost = nav.selectedSongDetail == null &&
        (nav.selectedArtist == null || !nav.artistOnTopOfAlbum) &&
        !nav.showSettingsModal && !nav.showStandaloneEqualizer && !nav.showNowPlaying

    SlideInOverlay(
        visible = nav.selectedAlbum != null,
        modifier = Modifier.fillMaxSize().zIndex(1f),
        isTopMost = isAlbumTopMost,
        onDismiss = { nav.selectedAlbum = null }
    ) {
        if (album != null) {
            AlbumDetailScreen(
                onTogglePlayPause = { app.player.togglePlayPause() },
                album = album,
                playlists = data.playlists,
                allSongsMap = data.songsById,
                currentSongId = data.currentSong?.id,
                isPlaying = data.isPlaying,
                hasMiniPlayer = data.hasMiniPlayer,
                isPinnedToHome = HomePinKey.album(album.id) in settings.pinnedHomeKeys,
                onTogglePinAlbumToHome = { settings.togglePinnedKeys(listOf(HomePinKey.album(album.id))) },
                favoriteSongIds = settings.favoriteSongIds,
                onToggleFavoriteSongs = { list -> settings.toggleFavoriteSongs(list.map { it.id }) },
                onBack = { nav.selectedAlbum = null },
                onOpenArtist = { artistName ->
                    if (nav.selectedArtist?.name == artistName) {
                        nav.selectedAlbum = null
                    } else {
                        artistGroupByName(data.allSongs, artistName)?.let {
                            nav.artistOnTopOfAlbum = true
                            nav.selectedArtist = it
                        }
                    }
                },
                onPlaySongs = { list, idx -> actions.play(list, idx) },
                onShuffleSongs = { list -> actions.shuffle(list) },
                onPlayNext = { list -> actions.playNext(list) },
                onAddToQueue = { list -> actions.addToQueue(list) },
                onAddToPlaylist = { playlistId, list -> actions.addToPlaylist(playlistId, list) },
                onCreatePlaylistAndAdd = { name, list -> actions.createPlaylistAndAdd(name, list) },
                onDeleteSongsFromDevice = actions.deleteSongsFromDevice,
                repository = app.repository,
                onTagsSaved = actions.onTagsSaved
            )
        }
    }
}

@Composable
internal fun FolderOverlay(app: AppController, data: AppData) {
    val nav = app.nav
    val actions = app.actions
    val settings = app.settings
    val folder = rememberLastNonNull(nav.selectedFolder)
    SlideInOverlay(
        visible = nav.selectedFolder != null,
        isTopMost = nav.selectedSongDetail == null && !nav.showSettingsModal && !nav.showStandaloneEqualizer && !nav.showNowPlaying,
        onDismiss = { nav.selectedFolder = null }
    ) {
        if (folder != null) {
            FolderDetailScreen(
                onTogglePlayPause = { app.player.togglePlayPause() },
                folder = folder,
                playlists = data.playlists,
                allSongsMap = data.songsById,
                currentSongId = data.currentSong?.id,
                isPlaying = data.isPlaying,
                hasMiniPlayer = data.hasMiniPlayer,
                favoriteSongIds = settings.favoriteSongIds,
                onToggleFavoriteSongs = { list -> settings.toggleFavoriteSongs(list.map { it.id }) },
                onBack = { nav.selectedFolder = null },
                onPlaySongs = { list, idx -> actions.play(list, idx) },
                onShuffleSongs = { list -> actions.shuffle(list) },
                onPlayNext = { list -> actions.playNext(list) },
                onAddToQueue = { list -> actions.addToQueue(list) },
                onAddToPlaylist = { playlistId, list -> actions.addToPlaylist(playlistId, list) },
                onCreatePlaylistAndAdd = { name, list -> actions.createPlaylistAndAdd(name, list) },
                onDeleteSongsFromDevice = actions.deleteSongsFromDevice
            )
        }
    }
}

@Composable
internal fun CategoryOverlay(app: AppController, data: AppData) {
    val nav = app.nav
    val actions = app.actions
    val settings = app.settings
    val category = rememberLastNonNull(nav.selectedCategory)
    SlideInOverlay(
        visible = nav.selectedCategory != null,
        isTopMost = nav.selectedSongDetail == null && !nav.showSettingsModal && !nav.showStandaloneEqualizer && !nav.showNowPlaying,
        onDismiss = { nav.selectedCategory = null }
    ) {
        if (category != null) {
            // Ambil data lagu terbaru supaya hasil edit tag langsung terlihat.
            val songs = remember(category, data.songsById) {
                category.songs.mapNotNull { data.songsById[it.id] }
            }
            CategoryDetailScreen(
                category = category,
                songs = songs,
                playlists = data.playlists,
                allSongsMap = data.songsById,
                currentSongId = data.currentSong?.id,
                isPlaying = data.isPlaying,
                hasMiniPlayer = data.hasMiniPlayer,
                favoriteSongIds = settings.favoriteSongIds,
                onToggleFavoriteSongs = { list -> settings.toggleFavoriteSongs(list.map { it.id }) },
                onTogglePlayPause = { app.player.togglePlayPause() },
                onBack = { nav.selectedCategory = null },
                onPlaySongs = { list, idx -> actions.play(list, idx) },
                onShuffleSongs = { list -> actions.shuffle(list) },
                onPlayNext = { list -> actions.playNext(list) },
                onAddToQueue = { list -> actions.addToQueue(list) },
                onAddToPlaylist = { playlistId, list -> actions.addToPlaylist(playlistId, list) },
                onCreatePlaylistAndAdd = { name, list -> actions.createPlaylistAndAdd(name, list) },
                onDeleteSongsFromDevice = actions.deleteSongsFromDevice
            )
        }
    }
}
