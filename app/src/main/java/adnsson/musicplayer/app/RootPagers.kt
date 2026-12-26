package adnsson.musicplayer.app

import adnsson.musicplayer.model.LibraryTab
import adnsson.musicplayer.model.RootTab
import android.content.Context
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "ui_prefs")
private val KEY_ACTIVE_ROOT_TAB = stringPreferencesKey("active_root_tab")
private val KEY_ACTIVE_LIBRARY_TAB = stringPreferencesKey("active_library_tab")

@Stable
class RootPagers(
    val rootTabs: List<RootTab>,
    val libraryTabs: List<LibraryTab>,
    val root: PagerState,
    val library: PagerState
) {
    val activeRootTab: RootTab
        get() = rootTabs[root.currentPage.coerceIn(0, rootTabs.lastIndex)]

    val activeLibraryTab: LibraryTab
        get() = libraryTabs[library.currentPage.coerceIn(0, libraryTabs.lastIndex)]

    val isSearchActive: Boolean
        get() = activeRootTab == RootTab.LIBRARY && activeLibraryTab == LibraryTab.SEARCH
}

/** State scroll tiap tab Library; dipertahankan di level root agar posisi tidak hilang saat pindah tab. */
@Stable
class LibraryScrollStates(
    val songs: LazyListState,
    val artists: LazyListState,
    val albums: LazyGridState,
    val folders: LazyListState,
    val playlists: LazyGridState
)

@Composable
fun rememberLibraryScrollStates() = LibraryScrollStates(
    songs = rememberLazyListState(),
    artists = rememberLazyListState(),
    albums = rememberLazyGridState(),
    folders = rememberLazyListState(),
    playlists = rememberLazyGridState()
)

@Composable
fun rememberRootPagers(): RootPagers {
    val context = LocalContext.current
    val rootTabs = remember { RootTab.entries.toList() }
    val libraryTabs = remember { LibraryTab.entries.toList() }
    val rootPagerState = rememberPagerState(initialPage = 0, pageCount = { rootTabs.size })
    val libraryPagerState = rememberPagerState(initialPage = 0, pageCount = { libraryTabs.size })

    LaunchedEffect(libraryTabs.size) {
        if (libraryPagerState.currentPage >= libraryTabs.size) {
            libraryPagerState.scrollToPage((libraryTabs.size - 1).coerceAtLeast(0))
        }
    }

    LaunchedEffect(Unit) {
        val savedRoot = context.dataStore.data.map { it[KEY_ACTIVE_ROOT_TAB] }.first()
        val effectiveRootName = if (savedRoot == "SEARCH" || savedRoot == RootTab.SETTINGS.name) {
            RootTab.LIBRARY.name
        } else {
            savedRoot
        }
        val rootIdx = rootTabs.indexOfFirst { it.name == effectiveRootName }.takeIf { it >= 0 } ?: 0
        rootPagerState.scrollToPage(rootIdx)

        val savedLib = context.dataStore.data.map { it[KEY_ACTIVE_LIBRARY_TAB] }.first()
        val libIdx = libraryTabs.indexOfFirst { it.name == savedLib && it != LibraryTab.SEARCH }.takeIf { it >= 0 } ?: 0
        libraryPagerState.scrollToPage(libIdx)
    }

    LaunchedEffect(rootPagerState.currentPage) {
        val tab = rootTabs[rootPagerState.currentPage.coerceIn(0, rootTabs.lastIndex)]
        context.dataStore.edit { it[KEY_ACTIVE_ROOT_TAB] = tab.name }
    }

    LaunchedEffect(libraryPagerState.currentPage, libraryTabs) {
        val safeIdx = libraryPagerState.currentPage.coerceIn(0, libraryTabs.lastIndex)
        val tab = libraryTabs[safeIdx]
        context.dataStore.edit { it[KEY_ACTIVE_LIBRARY_TAB] = tab.name }
    }

    return remember(rootTabs, libraryTabs, rootPagerState, libraryPagerState) {
        RootPagers(rootTabs, libraryTabs, rootPagerState, libraryPagerState)
    }
}
