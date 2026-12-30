package adnsson.musicplayer.ui.screens.search

import adnsson.musicplayer.R
import adnsson.musicplayer.data.search.HomeSearchBuckets
import adnsson.musicplayer.data.search.buildHistorySections
import adnsson.musicplayer.data.search.buildSearchScrollLabels
import adnsson.musicplayer.data.search.openSearchHistoryEntry
import adnsson.musicplayer.data.search.searchAlbums
import adnsson.musicplayer.data.search.searchArtists
import adnsson.musicplayer.data.search.searchFolders
import adnsson.musicplayer.data.search.searchPlaylists
import adnsson.musicplayer.data.search.searchSongs
import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.ArtistGroup
import adnsson.musicplayer.model.FolderGroup
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.SearchFilter
import adnsson.musicplayer.model.SearchHistoryEntry
import adnsson.musicplayer.model.SearchHistoryItemType
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.feedback.ScallopEmptyStateBadge
import adnsson.musicplayer.ui.components.library.InlineLibrarySearchBar
import adnsson.musicplayer.ui.components.scroll.PillScrollbar
import adnsson.musicplayer.ui.components.search.searchHistoryList
import adnsson.musicplayer.ui.components.search.searchResultSections
import adnsson.musicplayer.ui.dialogs.ExpressiveConfirmDeleteSheet
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HomeSearchResults(
    isSearchOpen: Boolean,
    searchQuery: String,
    selectedFilter: SearchFilter,
    currentSongId: Long?,
    songs: List<Song>,
    librarySongs: List<Song> = songs,
    artists: List<ArtistGroup>,
    albums: List<AlbumGroup>,
    folders: List<FolderGroup>,
    playlists: List<PlaylistEntity>,
    onSearchQueryChange: (String) -> Unit,
    onSelectFilter: (SearchFilter) -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onOpenArtist: (ArtistGroup) -> Unit,
    onOpenAlbum: (AlbumGroup) -> Unit,
    onOpenFolder: (FolderGroup) -> Unit,
    onOpenPlaylist: (PlaylistEntity) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    topSearchBar: (@Composable () -> Unit)? = null,
    hasMiniPlayer: Boolean = true,
    isResolvingHistory: Boolean = false,
    searchHistory: List<String> = emptyList(),
    searchHistoryEntries: List<SearchHistoryEntry> = emptyList(),
    onRecordSearchHistory: (String) -> Unit = {},
    onRecordClickedSearchHistory: (SearchHistoryEntry) -> Unit = {},
    onRemoveSearchHistory: (String) -> Unit = {},
    onRemoveSearchHistoryEntry: (SearchHistoryEntry) -> Unit = {},
    onClearSearchHistory: () -> Unit = {}
) {
    val trimmedQuery = searchQuery.trim()
    val showHistoryState = trimmedQuery.isEmpty() || isResolvingHistory
    val isAllFilter = selectedFilter == SearchFilter.ALL
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var showClearHistoryConfirm by remember { mutableStateOf(false) }

    val rankedState by produceState(
        initialValue = "" to HomeSearchBuckets(emptyList(), emptyList(), emptyList(), emptyList(), emptyList()),
        songs, artists, albums, folders, playlists, trimmedQuery, selectedFilter
    ) {
        if (trimmedQuery.isEmpty()) {
            value = "" to HomeSearchBuckets(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        } else {
            val computed = withContext(Dispatchers.Default) {
                HomeSearchBuckets(
                    songs = if (isAllFilter || selectedFilter == SearchFilter.SONGS) {
                        songs.searchSongs(trimmedQuery, dropNonMatching = true).distinctBy { it.id }
                    } else emptyList(),
                    artists = if (isAllFilter || selectedFilter == SearchFilter.ARTISTS) {
                        artists.searchArtists(trimmedQuery, dropNonMatching = true).distinctBy { it.name }
                    } else emptyList(),
                    albums = if (isAllFilter || selectedFilter == SearchFilter.ALBUMS) {
                        albums.searchAlbums(trimmedQuery, dropNonMatching = true).distinctBy { it.id }
                    } else emptyList(),
                    folders = if (isAllFilter || selectedFilter == SearchFilter.FOLDERS) {
                        folders.searchFolders(trimmedQuery, dropNonMatching = true).distinctBy { it.path }
                    } else emptyList(),
                    playlists = if (isAllFilter || selectedFilter == SearchFilter.PLAYLISTS) {
                        playlists.searchPlaylists(trimmedQuery, dropNonMatching = true).distinctBy { it.id }
                    } else emptyList()
                )
            }
            value = trimmedQuery to computed
        }
    }
    val isSearching = trimmedQuery.isNotEmpty() && rankedState.first != trimmedQuery
    val ranked = rankedState.second

    val historySections = remember(searchHistoryEntries, artists, albums, playlists, folders) {
        buildHistorySections(searchHistoryEntries, artists, albums, playlists, folders)
    }
    val scrollbarLabels = remember(
        isSearchOpen, topSearchBar, showHistoryState, historySections, ranked, isAllFilter
    ) {
        buildSearchScrollLabels(
            isSearchOpen, topSearchBar != null, showHistoryState, historySections, ranked,
            isAllFilter
        )
    }

    fun dismissInput() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    fun openHistoryEntry(entry: SearchHistoryEntry) {
        openSearchHistoryEntry(
            entry = entry,
            candidateSongs = librarySongs.ifEmpty { songs },
            artists = artists,
            albums = albums,
            folders = folders,
            playlists = playlists,
            onSelected = { selected ->
                dismissInput()
                if (searchHistoryEntries.isNotEmpty()) onRecordClickedSearchHistory(selected)
            },
            onFallback = { onSearchQueryChange(entry.title.ifBlank { entry.query }) },
            // Antrean hanya berisi lagu di riwayat, bukan seluruh pustaka.
            onPlaySongs = { library, index ->
                val picked = library[index]
                val queue = historySections
                    .firstOrNull { it.type == SearchHistoryItemType.SONG }
                    ?.entries.orEmpty()
                    .mapNotNull { item ->
                        library.firstOrNull {
                            it.title.trim().equals(item.title.trim(), ignoreCase = true) &&
                                (item.subtitle.isBlank() ||
                                    it.artist.trim().equals(item.subtitle.trim(), ignoreCase = true))
                        }
                    }
                    .distinctBy { it.id }
                val position = queue.indexOfFirst { it.id == picked.id }
                if (position >= 0) onPlaySongs(queue, position) else onPlaySongs(listOf(picked), 0)
            },
            onOpenArtist = onOpenArtist,
            onOpenAlbum = onOpenAlbum,
            onOpenFolder = onOpenFolder,
            onOpenPlaylist = onOpenPlaylist
        )
    }

    LaunchedEffect(trimmedQuery, selectedFilter, ranked) {
        if (!isResolvingHistory) {
            listState.scrollToItem(0)
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPadding = navBottom + if (hasMiniPlayer) 172.dp else 96.dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = Dimens.Space12, bottom = listBottomPadding),
            modifier = Modifier.fillMaxSize()
        ) {
            if (topSearchBar != null) {
                item(key = "search_page_top_bar") {
                    topSearchBar()
                }
            } else if (!isSearchOpen) {
                item(key = "home_search_inline") {
                    InlineLibrarySearchBar(
                        searchQuery = searchQuery,
                        selectedFilter = selectedFilter,
                        onSearchQueryChange = onSearchQueryChange,
                        onSelectFilter = onSelectFilter
                    )
                }
            }

            if (showHistoryState) {
                searchHistoryList(
                    historySections = historySections,
                    hasStoredEntries = searchHistoryEntries.isNotEmpty(),
                    librarySongs = librarySongs.ifEmpty { songs },
                    onOpen = { openHistoryEntry(it) },
                    onRemoveEntry = onRemoveSearchHistoryEntry,
                    onRemoveQuery = onRemoveSearchHistory,
                    onClear = {
                        dismissInput()
                        showClearHistoryConfirm = true
                    }
                )
            } else if (!isSearching && ranked.isEmpty) {
                item(key = "home_search_empty") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillParentMaxHeight(0.55f)
                            .fillMaxWidth()
                    ) {
                        ScallopEmptyStateBadge(
                            message = stringResource(R.string.home_search_no_results, trimmedQuery),
                            icon = Icons.Rounded.SearchOff
                        )
                    }
                }
            } else {
                searchResultSections(
                    ranked = ranked,
                    isAllFilter = isAllFilter,
                    currentSongId = currentSongId,
                    onSelectFilter = onSelectFilter,
                    onRecord = { title, subtitle, coverUri, type ->
                        onRecordClickedSearchHistory(
                            SearchHistoryEntry(
                                query = title,
                                title = title,
                                subtitle = subtitle,
                                coverUri = coverUri?.toString(),
                                type = type
                            )
                        )
                    },
                    onPlaySongs = onPlaySongs,
                    onOpenArtist = onOpenArtist,
                    onOpenAlbum = onOpenAlbum,
                    onOpenFolder = onOpenFolder,
                    onOpenPlaylist = onOpenPlaylist
                )
            }
        }

        PillScrollbar(
            listState = listState,
            itemLabels = scrollbarLabels,
            hasMiniPlayer = hasMiniPlayer,
            modifier = Modifier.align(Alignment.CenterEnd)
        )
    }

    if (showClearHistoryConfirm) {
        ExpressiveConfirmDeleteSheet(
            title = stringResource(R.string.history_clear_title),
            message = stringResource(R.string.history_clear_message),
            confirmLabel = stringResource(R.string.search_history_clear),
            icon = Icons.Rounded.DeleteSweep,
            onDismiss = { showClearHistoryConfirm = false },
            onConfirm = {
                showClearHistoryConfirm = false
                onClearSearchHistory()
            }
        )
    }
}
