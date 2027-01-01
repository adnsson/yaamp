package adnsson.musicplayer.app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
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
import org.json.JSONObject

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
    /** Jumlah folder yang sedang tampil di tab Folders (mengikuti posisi path); null sebelum tab dibuka. */
    var shownFolderCount by mutableStateOf<Int?>(null)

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

/** Tab aktif untuk cadangan. */
internal suspend fun readActiveTabs(context: Context): JSONObject {
    val prefs = context.dataStore.data.first()
    return JSONObject()
        .put("root", prefs[KEY_ACTIVE_ROOT_TAB].orEmpty())
        .put("library", prefs[KEY_ACTIVE_LIBRARY_TAB].orEmpty())
}

internal suspend fun restoreActiveTabs(context: Context, tabs: JSONObject) {
    context.dataStore.edit { prefs ->
        tabs.optString("root").takeIf { it.isNotEmpty() }?.let { prefs[KEY_ACTIVE_ROOT_TAB] = it }
        tabs.optString("library").takeIf { it.isNotEmpty() }?.let { prefs[KEY_ACTIVE_LIBRARY_TAB] = it }
    }
}

internal object LastLibraryTab {
    var library = LibraryTab.SONGS
}

@Composable
fun rememberRootPagers(hiddenTabs: Set<LibraryTab>): RootPagers {
    val context = LocalContext.current
    val rootTabs = remember { RootTab.entries.toList() }
    val libraryTabs = remember(hiddenTabs) {
        LibraryTab.entries.filter { it == LibraryTab.SEARCH || it !in hiddenTabs }
    }
    val rootPagerState = rememberPagerState(initialPage = 0, pageCount = { rootTabs.size })
    val libraryPagerState = rememberPagerState(initialPage = 0, pageCount = { libraryTabs.size })

    var appliedTabs by remember { mutableStateOf(libraryTabs) }
    LaunchedEffect(libraryTabs) {
        if (appliedTabs != libraryTabs) {
            appliedTabs = libraryTabs
            libraryPagerState.requestScrollToPage(libraryTabs.indexOf(LastLibraryTab.library).coerceAtLeast(0))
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
        // requestScrollToPage tidak menunggu pager Library dirender (belum ada saat baru install).
        libraryPagerState.requestScrollToPage(libIdx)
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

    val pagers = remember(rootTabs, libraryTabs, rootPagerState, libraryPagerState) {
        RootPagers(rootTabs, libraryTabs, rootPagerState, libraryPagerState)
    }

    // Catat tab aktif agar tetap di sana saat daftar tab berubah.
    LaunchedEffect(pagers) {
        snapshotFlow { libraryPagerState.settledPage }.collect { lib ->
            val libTab = libraryTabs.getOrNull(lib) ?: return@collect
            if (libTab != LibraryTab.SEARCH) LastLibraryTab.library = libTab
        }
    }
    return pagers
}
