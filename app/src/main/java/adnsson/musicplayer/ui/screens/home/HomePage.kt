package adnsson.musicplayer.ui.screens.home

import adnsson.musicplayer.ui.screens.settings.SettingsCategory
import adnsson.musicplayer.state.AppController
import adnsson.musicplayer.state.AppData
import adnsson.musicplayer.state.artistGroupByName
import adnsson.musicplayer.ui.screens.settings.HomeSectionType
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun HomePage(app: AppController, data: AppData, innerPadding: PaddingValues) {
    val settings = app.settings
    val nav = app.nav
    val actions = app.actions
    val sections = settings.visibleHomeSections
    val eqState = data.playback.eqState

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = innerPadding.calculateTopPadding())
    ) {
        HomeScreen(
            songs = data.allSongs,
            lastAddedSongs = data.home.lastAddedSongs,
            mostPlayedSongs = data.home.mostPlayedSongs,
            historySongs = data.home.historySongs,
            playCounts = data.stats.playCounts,
            topLists = data.home.topLists,
            localMixes = data.home.mixes,
            pinnedAndFavoriteItems = data.pinnedAndFavoriteItems,
            currentSong = data.currentSong,
            isPlaying = data.isPlaying,
            hasMiniPlayer = data.hasMiniPlayer,
            bottomPadding = innerPadding.calculateBottomPadding(),
            onTogglePlayPause = { app.player.togglePlayPause() },
            showGreeting = HomeSectionType.GREETING in sections,
            showShortcuts = HomeSectionType.SHORTCUTS in sections,
            showPinnedFavorites = HomeSectionType.PINNED_FAVORITES in sections,
            showSuggestions = HomeSectionType.SUGGESTIONS in sections,
            showTopArtists = HomeSectionType.TOP_ARTISTS in sections,
            showTopAlbums = HomeSectionType.TOP_ALBUMS in sections,
            showMixes = HomeSectionType.MIXES in sections,
            isEditMode = nav.isHomeEditMode,
            editSaveSignal = nav.homeEditSaveSignal,
            onApplyHomeSections = { updatedSections ->
                settings.applyHomeSections(updatedSections)
                nav.isHomeEditMode = false
            },
            userName = settings.userName,
            userAvatarUri = settings.userAvatarUri,
            userBannerUri = settings.userBannerUri,
            onOpenCollection = { collection -> nav.activeHomeCollection = collection },
            onOpenPinnedOverlay = { nav.showPinnedOverlay = true },
            onOpenFavoriteOverlay = { nav.showFavoriteOverlay = true },
            onOpenAllTopArtists = { nav.showAllTopArtistsOverlay = true },
            onOpenAllTopAlbums = { nav.showAllTopAlbumsOverlay = true },
            onPlaySongs = { list, idx -> actions.playSafely(list, idx) },
            onShuffleAll = {
                if (data.allSongs.isNotEmpty()) actions.shuffle(data.allSongs)
            },
            onOpenArtist = { artistName ->
                artistGroupByName(data.allSongs, artistName)?.let { nav.selectedArtist = it }
            },
            onOpenAlbum = { album -> nav.selectedAlbum = album },
            onOpenEqualizer = { nav.showStandaloneEqualizer = true },
            onToggleEqualizer = { enabled -> app.player.equalizerManager.setEnabled(enabled) },
            isBitPerfectEnabled = app.settings.usbBitPerfectEnabled,
            onToggleBitPerfect = {
                val enabled = !app.settings.usbBitPerfectEnabled
                app.settings.updateUsbBitPerfect(enabled)
                app.player.setBitPerfectMode(enabled)
            },
            onOpenBitPerfectSettings = {
                nav.openSettings(SettingsCategory.PLAYBACK, returnToLyrics = false)
            },
            canOpenLyrics = data.currentSong != null,
            onOpenLyrics = {
                nav.openNowPlayingOnLyrics = true
                nav.lyricsOpenedFromHome = true
                nav.openNowPlaying()
            },
            isEqEnabled = eqState.isEnabled,
            activeEqPreset = eqState.activePresetName,
            onOpenListeningStats = { nav.showListeningStatsOverlay = true },
            onCollapseProgressChanged = { nav.homeCollapseProgress = it },
            onOpenEditProfile = { nav.showEditProfileOverlay = true }
        )
    }
}
