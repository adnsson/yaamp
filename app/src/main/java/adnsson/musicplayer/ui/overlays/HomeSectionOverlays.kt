package adnsson.musicplayer.ui.overlays

import adnsson.musicplayer.R
import adnsson.musicplayer.model.HomePinnedFavoriteItem
import adnsson.musicplayer.model.HomePinnedItemType
import adnsson.musicplayer.model.LibraryTab
import adnsson.musicplayer.model.RootTab
import adnsson.musicplayer.state.AppController
import adnsson.musicplayer.state.AppData
import adnsson.musicplayer.state.artistGroupByName
import adnsson.musicplayer.state.buildArtistGroup
import adnsson.musicplayer.ui.components.animation.SlideInOverlay
import adnsson.musicplayer.ui.screens.detail.HomeCollectionDetailScreen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch

private fun openPinnedFavoriteItem(app: AppController, item: HomePinnedFavoriteItem) {
    val nav = app.nav
    when (item.type) {
        HomePinnedItemType.SONG -> {
            if (item.songs.isNotEmpty()) app.actions.play(item.songs, 0)
        }
        HomePinnedItemType.ALBUM -> item.albumGroup?.let {
            nav.artistOnTopOfAlbum = false
            nav.selectedAlbum = it
        }
        HomePinnedItemType.ARTIST -> {
            if (item.songs.isNotEmpty()) {
                nav.artistOnTopOfAlbum = true
                nav.selectedArtist = buildArtistGroup(item.title, item.songs, item.coverUri)
            }
        }
        HomePinnedItemType.FOLDER -> item.folderGroup?.let { nav.selectedFolder = it }
        HomePinnedItemType.PLAYLIST -> item.playlistEntity?.let { nav.selectedPlaylistId = it.id }
    }
}

@Composable
internal fun PinnedAndFavoriteOverlays(app: AppController, data: AppData) {
    val nav = app.nav
    val actions = app.actions
    val hasOverlayAbove = nav.selectedSongDetail != null ||
        nav.selectedAlbum != null ||
        nav.selectedArtist != null ||
        nav.selectedFolder != null ||
        nav.selectedCategory != null ||
        nav.selectedPlaylistId != null ||
        nav.showSettingsModal ||
        nav.showStandaloneEqualizer ||
        nav.showNowPlaying

    val pinnedItems = remember(data.pinnedAndFavoriteItems) {
        data.pinnedAndFavoriteItems.filter { it.isPinned }
    }
    val favoriteItems = remember(data.pinnedAndFavoriteItems) {
        data.pinnedAndFavoriteItems.filter { it.isFavorite }
    }

    val pinnedTitle = stringResource(R.string.pinned_section_title)
    val pinnedEmpty = stringResource(R.string.pinned_empty_desc)
    SlideInOverlay(
        visible = nav.showPinnedOverlay,
        isTopMost = nav.showPinnedOverlay && !hasOverlayAbove,
        onDismiss = { nav.showPinnedOverlay = false }
    ) {
        PinnedOrFavoriteDetailOverlay(
            title = pinnedTitle,
            items = pinnedItems,
            emptyText = pinnedEmpty,
            currentSongId = data.currentSong?.id,
            isPlaying = data.isPlaying,
            onTogglePlayPause = { app.player.togglePlayPause() },
            onUnpinItems = { list -> app.settings.togglePinnedKeys(list.map { it.id }) },
            onSelectItem = { item -> openPinnedFavoriteItem(app, item) },
            onPlaySongs = { list, idx ->
                nav.showPinnedOverlay = false
                actions.playSafely(list, idx)
            },
            onClose = { nav.showPinnedOverlay = false }
        )
    }

    val favoriteTitle = stringResource(R.string.favorites_section_title)
    val favoriteEmpty = stringResource(R.string.favorites_empty_desc)
    SlideInOverlay(
        visible = nav.showFavoriteOverlay,
        isTopMost = nav.showFavoriteOverlay && !hasOverlayAbove,
        onDismiss = { nav.showFavoriteOverlay = false }
    ) {
        PinnedOrFavoriteDetailOverlay(
            title = favoriteTitle,
            items = favoriteItems,
            emptyText = favoriteEmpty,
            currentSongId = data.currentSong?.id,
            isPlaying = data.isPlaying,
            onTogglePlayPause = { app.player.togglePlayPause() },
            onUnfavoriteSongs = { list -> app.settings.toggleFavoriteSongs(list.map { it.id }) },
            onSelectItem = { item -> openPinnedFavoriteItem(app, item) },
            onPlaySongs = { list, idx -> actions.playSafely(list, idx) },
            onClose = { nav.showFavoriteOverlay = false }
        )
    }
}

@Composable
internal fun TopListsOverlayHost(app: AppController, data: AppData) {
    val nav = app.nav
    val hasOverlayAbove = nav.selectedSongDetail != null ||
        nav.selectedAlbum != null ||
        nav.selectedArtist != null ||
        nav.showSettingsModal ||
        nav.showStandaloneEqualizer ||
        nav.showNowPlaying

    SlideInOverlay(
        visible = nav.showAllTopArtistsOverlay,
        isTopMost = nav.showAllTopArtistsOverlay && !hasOverlayAbove,
        onDismiss = { nav.showAllTopArtistsOverlay = false }
    ) {
        TopArtistsFullscreenGridOverlay(
            artists = data.home.topLists.artists,
            onSelectArtist = { artistName ->
                artistGroupByName(data.allSongs, artistName)?.let {
                    nav.artistOnTopOfAlbum = true
                    nav.selectedArtist = it
                }
            },
            onClose = { nav.showAllTopArtistsOverlay = false }
        )
    }

    SlideInOverlay(
        visible = nav.showAllTopAlbumsOverlay,
        isTopMost = nav.showAllTopAlbumsOverlay && !hasOverlayAbove,
        onDismiss = { nav.showAllTopAlbumsOverlay = false }
    ) {
        TopAlbumsFullscreenGridOverlay(
            albums = data.home.topLists.albums,
            onSelectAlbum = { album ->
                nav.artistOnTopOfAlbum = false
                nav.selectedAlbum = album
            },
            onClose = { nav.showAllTopAlbumsOverlay = false }
        )
    }
}

@Composable
internal fun ListeningStatsOverlayHost(app: AppController, data: AppData) {
    val nav = app.nav
    val actions = app.actions
    val openLibraryTab: (LibraryTab) -> Unit = openTab@{ tab ->
        if (tab !in app.pagers.libraryTabs) return@openTab
        nav.returnToStatsOnBack = true
        nav.libraryPageBeforeStats = app.pagers.library.currentPage
        nav.showListeningStatsOverlay = false
        app.scope.launch {
            app.pagers.root.scrollToPage(RootTab.LIBRARY.ordinal)
            val idx = app.pagers.libraryTabs.indexOf(tab)
            if (idx >= 0) app.pagers.library.requestScrollToPage(idx)
        }
    }
    val isStatsTopMost = nav.showListeningStatsOverlay &&
        !nav.hasDetailOverlay &&
        !nav.showSettingsModal &&
        !nav.showStandaloneEqualizer &&
        !nav.showNowPlaying

    SlideInOverlay(
        visible = nav.showListeningStatsOverlay,
        isTopMost = isStatsTopMost,
        onDismiss = { nav.showListeningStatsOverlay = false }
    ) {
        ListeningStatsFullscreenOverlay(
            songs = data.allSongs,
            mostPlayedSongs = data.home.mostPlayedSongs,
            playCounts = data.stats.playCounts,
            topLists = data.home.topLists,
            isTopMost = isStatsTopMost,
            hasMiniPlayer = data.hasMiniPlayer,
            currentSongId = data.currentSong?.id,
            isPlaying = data.isPlaying,
            onTogglePlayPause = { app.player.togglePlayPause() },
            onOpenSong = { nav.selectedSongDetail = it },
            onPlaySongs = { list, idx ->
                nav.showListeningStatsOverlay = false
                actions.playSafely(list, idx)
            },
            onOpenArtist = { artistName ->
                artistGroupByName(data.allSongs, artistName)?.let {
                    nav.artistOnTopOfAlbum = true
                    nav.selectedArtist = it
                }
            },
            onOpenAlbum = { album ->
                nav.artistOnTopOfAlbum = false
                nav.selectedAlbum = album
            },
            onOpenSongsTab = { openLibraryTab(LibraryTab.SONGS) },
            onOpenArtistsTab = { openLibraryTab(LibraryTab.ARTISTS) },
            onOpenAlbumsTab = { openLibraryTab(LibraryTab.ALBUMS) },
            onClose = { nav.showListeningStatsOverlay = false }
        )
    }
}

@Composable
internal fun HomeCollectionOverlay(app: AppController, data: AppData) {
    val nav = app.nav
    val actions = app.actions
    val collection = rememberLastNonNull(nav.activeHomeCollection)
    val historyTitle = stringResource(R.string.home_qs_history)
    SlideInOverlay(
        visible = nav.activeHomeCollection != null,
        isTopMost = nav.selectedSongDetail == null && !nav.showSettingsModal && !nav.showStandaloneEqualizer && !nav.showNowPlaying,
        onDismiss = { nav.activeHomeCollection = null }
    ) {
        if (collection != null) {
            HomeCollectionDetailScreen(
                collection = collection,
                currentSongId = data.currentSong?.id,
                playlists = data.playlists,
                allSongsMap = data.songsById,
                isPlaying = data.isPlaying,
                hasMiniPlayer = data.hasMiniPlayer,
                favoriteSongIds = app.settings.favoriteSongIds,
                onToggleFavoriteSong = { song -> app.settings.toggleFavoriteSong(song.id) },
                onTogglePlayPause = { app.player.togglePlayPause() },
                onBack = { nav.activeHomeCollection = null },
                onClearHistory = if (collection.title == historyTitle) {
                    {
                        data.stats.clearHistory()
                        nav.activeHomeCollection = collection.copy(songs = emptyList(), coverUris = emptyList())
                    }
                } else {
                    null
                },
                onPlaySongs = { list, idx -> actions.playSafely(list, idx) },
                onPlayNext = { list -> actions.playNext(list) },
                onAddToQueue = { list -> actions.addToQueue(list) },
                onAddToPlaylist = { playlistId, list -> actions.addToPlaylist(playlistId, list) },
                onCreatePlaylistAndAdd = { name, list -> actions.createPlaylistAndAdd(name, list) },
                onDeleteSongsFromDevice = actions.deleteSongsFromDevice
            )
        }
    }
}
