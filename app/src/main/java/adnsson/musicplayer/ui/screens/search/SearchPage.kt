package adnsson.musicplayer.ui.screens.search

import androidx.compose.ui.focus.focusProperties
import adnsson.musicplayer.model.LibraryTab
import adnsson.musicplayer.R
import adnsson.musicplayer.model.RootTab
import adnsson.musicplayer.model.SearchFilter
import adnsson.musicplayer.model.SearchHistoryEntry
import adnsson.musicplayer.model.SearchHistoryItemType
import adnsson.musicplayer.state.AppController
import adnsson.musicplayer.state.AppData
import adnsson.musicplayer.ui.theme.Dimens
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchPage(app: AppController, data: AppData) {
    val search = app.nav.search
    val resources = LocalContext.current.resources
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val searchPageIndex = app.pagers.libraryTabs.indexOf(LibraryTab.SEARCH)
    val isSearchTabActive = app.pagers.isSearchActive &&
        app.pagers.library.settledPage == searchPageIndex
    val isImeVisible = WindowInsets.isImeVisible
    val listState = rememberLazyListState()
    var isSearchBarFocused by remember { mutableStateOf(false) }
    var pendingHistoryTitle by remember { mutableStateOf<String?>(null) }

    // Sudah true sejak pager mulai bergerak pergi, tidak menunggu sampai halaman baru diam.
    val isLeavingSearch by remember(app.pagers, searchPageIndex) {
        derivedStateOf {
            val library = app.pagers.library
            val root = app.pagers.root
            library.targetPage != searchPageIndex ||
                root.targetPage != RootTab.LIBRARY.ordinal ||
                abs(library.currentPageOffsetFraction) > 0.02f ||
                abs(root.currentPageOffsetFraction) > 0.02f
        }
    }

    val hasAnyOverlayOpen = app.nav.hasOverlayOnTop || app.nav.newPlaylistForSongs != null
    val pageTitle = stringResource(R.string.nav_search)
    val searchPlaceholder = stringResource(R.string.search_hint)

    val visibleQuery = if (pendingHistoryTitle != null) "" else search.query
    val hasActiveQueryOrFilter = visibleQuery.isNotEmpty() || search.filter != SearchFilter.ALL

    val isSearchBarScrolledOut by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 }
    }

    fun recordEntryAfterTransition(entry: SearchHistoryEntry) {
        app.scope.launch {
            delay(320L)
            app.settings.searchHistory.recordEntry(entry)
        }
    }

    fun dismissSearchFocus() {
        isSearchBarFocused = false
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    fun scrollToAndFocusSearchBar() {
        app.scope.launch {
            listState.animateScrollToItem(0)
            withFrameNanos { }
            runCatching { app.searchFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    LaunchedEffect(isLeavingSearch) {
        if (isLeavingSearch) dismissSearchFocus()
    }

    val initialFocusRequest = remember { search.focusRequest }
    LaunchedEffect(search.focusRequest) {
        if (search.focusRequest != initialFocusRequest) scrollToAndFocusSearchBar()
    }

    LaunchedEffect(isSearchTabActive) {
        if (isSearchTabActive && !isSearchBarScrolledOut && pendingHistoryTitle == null) {
            withFrameNanos { }
            runCatching { app.searchFocusRequester.requestFocus() }
            keyboardController?.show()
        } else if (!isSearchTabActive) {
            isSearchBarFocused = false
        }
    }

    LaunchedEffect(
        pendingHistoryTitle,
        data.search.artists,
        data.search.albums,
        data.search.folders,
        data.search.playlists,
        data.playlists,
        data.allSongs
    ) {
        val targetTitle = pendingHistoryTitle?.trim()?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect

        fun finishNavigation(
            title: String,
            subtitle: String,
            coverUri: Any?,
            type: SearchHistoryItemType
        ) {
            pendingHistoryTitle = null
            search.query = ""
            dismissSearchFocus()
            recordEntryAfterTransition(
                SearchHistoryEntry(
                    query = title,
                    title = title,
                    subtitle = subtitle,
                    coverUri = coverUri?.toString(),
                    type = type
                )
            )
        }

        val matchedArtist = data.search.artists.firstOrNull {
            it.name.trim().equals(targetTitle, ignoreCase = true)
        }
        if (matchedArtist != null) {
            finishNavigation(
                title = matchedArtist.name,
                subtitle = resources.getString(
                    R.string.home_search_artist_subtitle,
                    resources.getQuantityString(
                        R.plurals.home_search_albums_count,
                        matchedArtist.albumCount,
                        matchedArtist.albumCount
                    ),
                    resources.getQuantityString(
                        R.plurals.home_search_songs_count,
                        matchedArtist.songCount,
                        matchedArtist.songCount
                    )
                ),
                coverUri = matchedArtist.coverUri,
                type = SearchHistoryItemType.ARTIST
            )
            app.nav.selectedArtist = matchedArtist
            return@LaunchedEffect
        }

        val matchedAlbum = data.search.albums.firstOrNull {
            it.title.trim().equals(targetTitle, ignoreCase = true)
        }
        if (matchedAlbum != null) {
            finishNavigation(
                title = matchedAlbum.title,
                subtitle = matchedAlbum.artist,
                coverUri = matchedAlbum.coverUri,
                type = SearchHistoryItemType.ALBUM
            )
            app.nav.selectedAlbum = matchedAlbum
            return@LaunchedEffect
        }

        val matchedFolder = data.search.folders.firstOrNull {
            it.name.trim().equals(targetTitle, ignoreCase = true)
        }
        if (matchedFolder != null) {
            finishNavigation(
                title = matchedFolder.name,
                subtitle = resources.getQuantityString(
                    R.plurals.home_search_songs_count,
                    matchedFolder.songCount,
                    matchedFolder.songCount
                ),
                coverUri = matchedFolder.coverUri,
                type = SearchHistoryItemType.FOLDER
            )
            app.nav.selectedFolder = matchedFolder
            return@LaunchedEffect
        }

        val matchedPlaylist = data.playlists.firstOrNull {
            it.name.trim().equals(targetTitle, ignoreCase = true)
        } ?: data.search.playlists.firstOrNull {
            it.name.trim().equals(targetTitle, ignoreCase = true)
        }
        if (matchedPlaylist != null) {
            finishNavigation(
                title = matchedPlaylist.name,
                subtitle = resources.getQuantityString(
                    R.plurals.home_search_songs_count,
                    matchedPlaylist.trackIds.size,
                    matchedPlaylist.trackIds.size
                ),
                coverUri = null,
                type = SearchHistoryItemType.PLAYLIST
            )
            app.nav.selectedPlaylistId = matchedPlaylist.id
            return@LaunchedEffect
        }

        val candidateSongs = data.allSongs.ifEmpty { data.search.songs }
        val matchedSongIdx = candidateSongs.indexOfFirst {
            it.title.trim().equals(targetTitle, ignoreCase = true)
        }
        if (matchedSongIdx >= 0) {
            val song = candidateSongs[matchedSongIdx]
            finishNavigation(
                title = song.title,
                subtitle = song.artist,
                coverUri = song.albumArtUri,
                type = SearchHistoryItemType.SONG
            )
            app.actions.playSafely(candidateSongs, matchedSongIdx)
        }
    }

    LaunchedEffect(pendingHistoryTitle) {
        val current = pendingHistoryTitle ?: return@LaunchedEffect
        delay(350L)
        if (pendingHistoryTitle == current) {
            pendingHistoryTitle = null
        }
    }

    BackHandler(enabled = isSearchTabActive && !hasAnyOverlayOpen) {
        when {
            isImeVisible || isSearchBarFocused -> {
                dismissSearchFocus()
            }
            hasActiveQueryOrFilter -> {
                search.query = ""
                search.filter = SearchFilter.ALL
                dismissSearchFocus()
            }
            else -> {
                val targetPage = app.pagers.libraryTabs
                    .indexOf(LibraryTab.FOLDERS)
                    .takeIf { it >= 0 }
                    ?: (searchPageIndex - 1).coerceAtLeast(0)
                app.scope.launch {
                    app.pagers.library.animateScrollToPage(targetPage)
                }
            }
        }
    }

    val dismissKeyboardOnScroll = remember(focusManager, keyboardController) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && abs(available.y) > 4f) {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }
                return Offset.Zero
            }
        }
    }

    val sheetShape = remember {
        RoundedCornerShape(topStart = Dimens.Space28, topEnd = Dimens.Space28)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
    ) {
        Surface(
            shape = sheetShape,
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .nestedScroll(dismissKeyboardOnScroll)
        ) {
            HomeSearchResults(
                isSearchOpen = true,
                searchQuery = visibleQuery,
                selectedFilter = search.filter,
                currentSongId = data.currentSong?.id,
                librarySongs = data.allSongs,
                songs = data.search.songs,
                artists = data.search.artists,
                albums = data.search.albums,
                folders = data.search.folders,
                playlists = data.playlists,
                listState = listState,
                topSearchBar = {
                    val hasQuery = visibleQuery.isNotEmpty()
                    Surface(
                        shape = CircleShape,
                        color = if (hasQuery) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = Dimens.Space16,
                                end = Dimens.Space16,
                                top = Dimens.Space4,
                                bottom = Dimens.Space4
                            )
                            .height(50.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(42.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = pageTitle,
                                    tint = if (hasQuery) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(Dimens.Space20)
                                )
                            }

                            BasicTextField(
                                value = visibleQuery,
                                onValueChange = {
                                    pendingHistoryTitle = null
                                    search.query = it
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = { dismissSearchFocus() }
                                ),
                                decorationBox = { innerTextField ->
                                    Box(
                                        contentAlignment = Alignment.CenterStart,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        if (visibleQuery.isEmpty()) {
                                            Text(
                                                text = searchPlaceholder,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(app.searchFocusRequester)
                                    .focusProperties { canFocus = !isLeavingSearch }
                                    .onFocusChanged { focusState ->
                                        isSearchBarFocused = focusState.hasFocus
                                    }
                            )

                            AnimatedVisibility(
                                visible = visibleQuery.isNotEmpty() || search.filter != SearchFilter.ALL,
                                enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.8f),
                                exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.8f)
                            ) {
                                IconButton(
                                    onClick = {
                                        if (visibleQuery.isNotEmpty()) {
                                            search.query = ""
                                        } else {
                                            search.filter = SearchFilter.ALL
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(Dimens.Space18)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(Dimens.Space6))
                        }
                    }
                },
                onSearchQueryChange = { target ->
                    dismissSearchFocus()
                    pendingHistoryTitle = target.trim()
                    search.query = target
                },
                onSelectFilter = { search.filter = it },
                onPlaySongs = { list, idx ->
                    if (list.isNotEmpty()) {
                        dismissSearchFocus()
                        app.actions.playSafely(list, idx)
                    }
                },
                onOpenArtist = {
                    dismissSearchFocus()
                    app.nav.selectedArtist = it
                },
                onOpenAlbum = {
                    dismissSearchFocus()
                    app.nav.selectedAlbum = it
                },
                onOpenFolder = {
                    dismissSearchFocus()
                    app.nav.selectedFolder = it
                },
                onOpenPlaylist = {
                    dismissSearchFocus()
                    app.nav.selectedPlaylistId = it.id
                },
                searchHistory = emptyList(),
                searchHistoryEntries = app.settings.searchHistory.entries,
                onRecordSearchHistory = {},
                onRecordClickedSearchHistory = { recordEntryAfterTransition(it) },
                onRemoveSearchHistory = { app.settings.searchHistory.removeQuery(it) },
                onRemoveSearchHistoryEntry = { app.settings.searchHistory.removeEntry(it) },
                onClearSearchHistory = { app.settings.searchHistory.clear() }
            )
        }
    }
}
