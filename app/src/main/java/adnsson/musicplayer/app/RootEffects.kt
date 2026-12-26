package adnsson.musicplayer.app

import adnsson.musicplayer.model.LibraryTab
import adnsson.musicplayer.model.RootTab
import adnsson.musicplayer.state.AppController
import adnsson.musicplayer.ui.components.animation.AppSlideTokens
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SEARCH_FOCUS_DELAY_MS = 80L
private const val STATS_RETURN_SETTLE_MS = AppSlideTokens.OVERLAY_ENTER_DURATION_MS + 40L

@Composable
fun AppBackHandler(app: AppController) {
    val nav = app.nav
    val pagers = app.pagers
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val onSearchTab = pagers.isSearchActive && !nav.hasOverlayOnTop

    val canHandleBack by remember {
        derivedStateOf {
            nav.showStandaloneEqualizer ||
                nav.showNowPlaying ||
                nav.showSettingsModal ||
                nav.hasDetailOverlay ||
                nav.isHomeEditMode ||
                (pagers.root.currentPage == RootTab.LIBRARY.ordinal && pagers.library.currentPage > 0) ||
                pagers.root.currentPage != RootTab.HOME.ordinal
        }
    }
    
    val restoreLibraryPage: () -> Unit = {
        nav.libraryPageBeforeStats?.let { page ->
            app.scope.launch { pagers.library.scrollToPage(page) }
        }
        nav.libraryPageBeforeStats = null
    }
    LaunchedEffect(pagers.root.currentPage) {
        if (pagers.root.currentPage != RootTab.LIBRARY.ordinal && nav.returnToStatsOnBack) {
            nav.returnToStatsOnBack = false
            restoreLibraryPage()
        }
    }

    BackHandler(enabled = canHandleBack) {
        if (onSearchTab) {
            focusManager.clearFocus()
            keyboardController?.hide()
            nav.search.reset()
            app.scope.launch { pagers.root.animateScrollToPage(RootTab.HOME.ordinal) }
            return@BackHandler
        }
        if (nav.dismissTopLayer()) return@BackHandler
        if (nav.returnToStatsOnBack && pagers.root.currentPage == RootTab.LIBRARY.ordinal) {
            nav.returnToStatsOnBack = false
            nav.showListeningStatsOverlay = true
            app.scope.launch {
                delay(STATS_RETURN_SETTLE_MS)
                restoreLibraryPage()
                pagers.root.scrollToPage(RootTab.HOME.ordinal)
            }
            return@BackHandler
        }
        when {
            pagers.root.currentPage == RootTab.LIBRARY.ordinal && pagers.library.currentPage > 0 -> {
                app.scope.launch { pagers.library.animateScrollToPage(0) }
            }
            pagers.root.currentPage != RootTab.HOME.ordinal -> {
                app.scope.launch { pagers.root.animateScrollToPage(RootTab.HOME.ordinal) }
            }
        }
    }
}

@Composable
fun SearchFocusEffects(app: AppController) {
    val nav = app.nav
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val hasOverlayOnTop = nav.hasOverlayOnTop
    val isSearchActive = app.pagers.isSearchActive &&
        app.pagers.library.settledPage == app.pagers.libraryTabs.indexOf(LibraryTab.SEARCH)

    LaunchedEffect(hasOverlayOnTop) {
        if (hasOverlayOnTop) {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    LaunchedEffect(isSearchActive, hasOverlayOnTop) {
        if (isSearchActive && !hasOverlayOnTop) {
            nav.search.isOpen = true
            delay(SEARCH_FOCUS_DELAY_MS)
            runCatching {
                app.searchFocusRequester.requestFocus()
                keyboardController?.show()
            }
        } else if (!isSearchActive) {
            nav.search.reset()
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }
}
