package adnsson.musicplayer.ui.tabs

import adnsson.musicplayer.ui.components.sheet.CategoryJumpSheet
import adnsson.musicplayer.ui.components.sheet.CategoryJumpTarget
import adnsson.musicplayer.data.audio.AudioQualityIndex
import adnsson.musicplayer.model.SongFilter
import adnsson.musicplayer.ui.components.buttons.LibrarySortControlPill
import adnsson.musicplayer.ui.components.buttons.PillIconAction
import adnsson.musicplayer.ui.components.sheet.SongFilterSheet
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.foundation.layout.Column
import adnsson.musicplayer.R
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.SearchFilter
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.model.SongSortOption
import adnsson.musicplayer.ui.components.buttons.LibraryCoupledActionButtons
import adnsson.musicplayer.ui.components.detail.SongActionDialogs
import adnsson.musicplayer.ui.components.feedback.ScallopEmptyStateBadge
import adnsson.musicplayer.ui.components.library.InlineLibrarySearchBar
import adnsson.musicplayer.ui.components.library.SearchReveal
import adnsson.musicplayer.ui.components.library.SelectionActionPillBar
import adnsson.musicplayer.ui.components.library.SelectionReveal
import adnsson.musicplayer.ui.components.library.SongPreferenceCard
import adnsson.musicplayer.ui.components.library.rememberFabBottomPadding
import adnsson.musicplayer.ui.components.library.rememberHeaderEntrance
import adnsson.musicplayer.ui.components.scroll.PillScrollbar
import adnsson.musicplayer.ui.components.scroll.SongsFloatingActionPill
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.CategorizedRow
import adnsson.musicplayer.util.LocalizedCategoryHeader
import adnsson.musicplayer.util.buildCategorizedRows
import adnsson.musicplayer.util.buildDateAddedRows
import adnsson.musicplayer.util.buildDurationRows
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SongsTabContent(
    songs: List<Song>,
    playlists: List<PlaylistEntity>,
    allSongsMap: Map<Long, Song> = emptyMap(),
    currentSongId: Long?,
    sortOption: SongSortOption,
    isSortAscending: Boolean,
    onChangeSort: (SongSortOption) -> Unit,
    onPlayAll: (List<Song>) -> Unit,
    onShuffleAll: (List<Song>) -> Unit,
    onPlaySong: (List<Song>, Int) -> Unit,
    onTogglePlayPause: (() -> Unit)? = null,
    onPlayNext: (List<Song>) -> Unit,
    onAddToQueue: (List<Song>) -> Unit,
    onAddToPlaylist: (Long, List<Song>) -> Unit,
    onCreatePlaylistAndAdd: (String, List<Song>) -> Unit = { _, _ -> },
    onDeleteSongsFromDevice: (List<Song>) -> Unit,
    favoriteSongIds: Set<Long> = emptySet(),
    onToggleFavoriteSong: ((Song) -> Unit)? = null,
    onToggleFavoriteSongs: ((List<Song>) -> Unit)? = null,
    listState: LazyListState,
    songFilter: SongFilter = SongFilter(),
    onSongFilterChange: (SongFilter) -> Unit = {},
    isFilterOpen: Boolean = false,
    onCloseFilter: () -> Unit = {},
    isSearchOpen: Boolean = false,
    searchQuery: String = "",
    selectedFilter: SearchFilter = SearchFilter.ALL,
    onSearchQueryChange: (String) -> Unit = {},
    onSelectFilter: (SearchFilter) -> Unit = {},
    isPlaying: Boolean = true,
    hasMiniPlayer: Boolean = false,
    isTabSelected: Boolean = true
) {
    val header = rememberHeaderEntrance(isTabSelected)
    val headerOffsetDp = header.offsetDp
    val headerAlpha = header.alpha

    var localFilterQuery by rememberSaveable("songs_local_filter") { mutableStateOf("") }

    LaunchedEffect(isFilterOpen) {
        if (!isFilterOpen && localFilterQuery.isNotEmpty()) {
            localFilterQuery = ""
        }
    }

    var showFilterSheet by remember { mutableStateOf(false) }
    val refinedQualities = AudioQualityIndex.refined
    val filteredSongs = remember(songs, localFilterQuery, songFilter, refinedQualities) {
        val q = localFilterQuery.trim()
        val matching = if (songFilter.isActive) songs.filter(songFilter::matches) else songs
        if (q.isEmpty()) {
            matching
        } else {
            matching.filter { song ->
                song.title.contains(q, ignoreCase = true) ||
                    song.artist.contains(q, ignoreCase = true) ||
                    song.album.contains(q, ignoreCase = true)
            }
        }
    }

    val (rows, scrollLabels) = remember(filteredSongs, sortOption, isSortAscending) {
        when (sortOption) {
            SongSortOption.DURATION -> buildDurationRows(filteredSongs, ascending = isSortAscending)
            SongSortOption.DATE_ADDED -> buildDateAddedRows(filteredSongs, ascending = isSortAscending) { it.dateAddedSeconds }
            SongSortOption.TITLE, SongSortOption.ALBUM -> buildCategorizedRows(filteredSongs, sortAscending = isSortAscending) {
                if (sortOption == SongSortOption.TITLE) it.title else it.album
            }
        }
    }
    val orderedSongs = remember(rows) {
        rows.filterIsInstance<CategorizedRow.Item<Song>>().map { it.data }
    }

    val selectedSongIds = remember { mutableStateListOf<Long>() }
    val isSelectionMode = selectedSongIds.isNotEmpty()

    BackHandler(enabled = isFilterOpen && !isSelectionMode) {
        localFilterQuery = ""
        onCloseFilter()
    }
    BackHandler(enabled = isSelectionMode) {
        selectedSongIds.clear()
    }

    LaunchedEffect(sortOption, isSortAscending, songFilter) {
        listState.scrollToItem(0)
    }

    var songsForPlaylist by remember { mutableStateOf<List<Song>?>(null) }
    var songsToDelete by remember { mutableStateOf<List<Song>?>(null) }

    val locateScope = rememberCoroutineScope()
    var categoryJumpFrom by remember { mutableStateOf<Int?>(null) }
    var highlightedSongId by remember { mutableStateOf<Long?>(null) }
    val leadingItemCount = 2
    val currentIndexInList = remember(rows, currentSongId, leadingItemCount) {
        val rowIdx = if (currentSongId == null) -1 else rows.indexOfFirst {
            it is CategorizedRow.Item && it.data.id == currentSongId
        }
        if (rowIdx >= 0) rowIdx + leadingItemCount else -1
    }

    val fabBottomPadding by rememberFabBottomPadding(hasMiniPlayer)

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPadding = navBottom + if (hasMiniPlayer) 172.dp else 96.dp

    Column(modifier = Modifier.fillMaxSize()) {
        SearchReveal(isFilterOpen) {
            InlineLibrarySearchBar(
                searchQuery = localFilterQuery,
                selectedFilter = selectedFilter,
                onSearchQueryChange = { localFilterQuery = it },
                onSelectFilter = onSelectFilter
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = listBottomPadding),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "songs_inline_search") {
                }

                item(key = "songs_toolbar_header") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    translationY = headerOffsetDp.value.dp.toPx()
                                    alpha = headerAlpha.value
                                }
                                .padding(horizontal = Dimens.Space16, vertical = Dimens.Space6)
                        ) {
                            if (!isSelectionMode) {
                                LibraryCoupledActionButtons(
                                    primaryLabel = stringResource(R.string.play_action),
                                    primaryIcon = Icons.Rounded.PlayArrow,
                                    onPrimaryClick = {
                                        if (orderedSongs.isNotEmpty()) onPlayAll(orderedSongs)
                                    },
                                    secondaryLabel = stringResource(R.string.shuffle_action),
                                    secondaryIcon = Icons.Rounded.Shuffle,
                                    onSecondaryClick = {
                                        if (orderedSongs.isNotEmpty()) onShuffleAll(orderedSongs)
                                    },
                                    enabled = orderedSongs.isNotEmpty()
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                LibrarySortControlPill(
                                    leadingActions = listOf(
                                        PillIconAction(
                                            icon = Icons.Rounded.FilterList,
                                            contentDescription = stringResource(R.string.filter_action),
                                            tint = if (songFilter.isActive) MaterialTheme.colorScheme.primary else null,
                                            onClick = { showFilterSheet = true }
                                        )
                                    ),
                                    sortOptions = listOf(
                                        SongSortOption.TITLE to stringResource(R.string.sort_title),
                                        SongSortOption.ALBUM to stringResource(R.string.sort_album),
                                        SongSortOption.DURATION to stringResource(R.string.sort_duration),
                                        SongSortOption.DATE_ADDED to stringResource(R.string.sort_date_added)
                                    ),
                                    selectedSort = sortOption,
                                    isSortAscending = isSortAscending,
                                    onSelectSort = onChangeSort
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.songs_count_format, filteredSongs.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                if (filteredSongs.isEmpty()) {
                    item(key = "songs_empty") {
                        val trimmedQuery = localFilterQuery.trim()
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillParentMaxHeight(0.75f)
                                .fillMaxWidth()
                        ) {
                            ScallopEmptyStateBadge(
                                message = if (trimmedQuery.isNotEmpty()) {
                                    stringResource(R.string.home_search_no_results, trimmedQuery)
                                } else if (songFilter.isActive) {
                                    stringResource(R.string.empty_filtered_songs)
                                } else {
                                    stringResource(R.string.empty_songs_library)
                                },
                                icon = if (trimmedQuery.isNotEmpty()) Icons.Rounded.Search else Icons.Rounded.MusicNote
                            )
                        }
                    }
                }

                itemsIndexed(
                    items = rows,
                    key = { idx, row ->
                        when (row) {
                            is CategorizedRow.Header -> "hdr_${sortOption.name}_${isSortAscending}_${row.letter}_$idx"
                            is CategorizedRow.Item -> "song_${sortOption.name}_${isSortAscending}_${row.data.id}"
                        }
                    }
                ) { rowIndex, row ->
                    when (row) {
                        is CategorizedRow.Header -> LocalizedCategoryHeader(row.letter) {
                            categoryJumpFrom = rowIndex
                        }
                        is CategorizedRow.Item -> {
                            val song = row.data
                            val isSelected = selectedSongIds.contains(song.id)
                            SongPreferenceCard(
                                song = song,
                                position = row.position,
                                isCurrent = song.id == currentSongId,
                                isPlaying = isPlaying,
                                isHighlightedPulse = highlightedSongId == song.id,
                                isSelectionMode = isSelectionMode,
                                isSelected = isSelected,
                                isFavorite = favoriteSongIds.contains(song.id),
                                onToggleFavorite = onToggleFavoriteSong?.let { toggle -> { toggle(song) } },
                                onPlayNext = { onPlayNext(listOf(song)) },
                                onAddToQueue = { onAddToQueue(listOf(song)) },
                                onAddToPlaylist = { songsForPlaylist = listOf(song) },
                                onDeleteFromDevice = { songsToDelete = listOf(song) },
                                detailOnClick = true,
                                onTogglePlayPause = onTogglePlayPause,
                                onSelect = { selectedSongIds.add(song.id) },
                                onClick = {
                                    if (isSelectionMode) {
                                        if (isSelected) selectedSongIds.remove(song.id)
                                        else selectedSongIds.add(song.id)
                                    } else {
                                        onPlaySong(orderedSongs, row.indexInFlatList)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            categoryJumpFrom?.let { from ->
                CategoryJumpSheet(
                    targets = rows.mapIndexedNotNull { index, row ->
                        (row as? CategorizedRow.Header)?.let { CategoryJumpTarget(it.letter, index) }
                    },
                    selectedRowIndex = from,
                    onPick = { target ->
                        categoryJumpFrom = null
                        locateScope.launch { listState.scrollToItem(target.rowIndex + leadingItemCount) }
                    },
                    onDismiss = { categoryJumpFrom = null }
                )
            }

            PillScrollbar(
                listState = listState,
                itemLabels = scrollLabels,
                hasMiniPlayer = hasMiniPlayer,
                modifier = Modifier.align(Alignment.CenterEnd)
            )

            SongsFloatingActionPill(
                listState = listState,
                currentSongIndexInList = if (isSelectionMode) -1 else currentIndexInList,
                visible = !isSelectionMode,
                onScrollToTop = {
                    locateScope.launch {
                        listState.animateScrollToItem(0)
                    }
                },
                onScrollToCurrentSong = {
                    if (currentIndexInList >= 0) {
                        locateScope.launch {
                            listState.animateScrollToItem(currentIndexInList)
                            highlightedSongId = currentSongId
                            delay(1400L)
                            highlightedSongId = null
                        }
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = Dimens.Space20, bottom = fabBottomPadding)
            )

            SelectionReveal(
                visible = isSelectionMode,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = if (hasMiniPlayer) 160.dp else 86.dp)
            ) {
                val selectedSongs = orderedSongs.filter { selectedSongIds.contains(it.id) }
                val allSelectedFavorite = selectedSongs.isNotEmpty() && selectedSongs.all { favoriteSongIds.contains(it.id) }
                SelectionActionPillBar(
                    selectedCount = selectedSongs.size,
                    totalCount = orderedSongs.size,
                    onSelectAll = {
                        selectedSongIds.clear()
                        selectedSongIds.addAll(orderedSongs.map { it.id })
                    },
                    onClearSelection = { selectedSongIds.clear() },
                    onPlayNext = {
                        onPlayNext(selectedSongs)
                        selectedSongIds.clear()
                    },
                    onAddToQueue = {
                        onAddToQueue(selectedSongs)
                        selectedSongIds.clear()
                    },
                    onAddToPlaylist = { songsForPlaylist = selectedSongs },
                    onFavorite = (onToggleFavoriteSongs ?: onToggleFavoriteSong?.let { singleToggle ->
                        { list: List<Song> -> list.forEach(singleToggle) }
                    })?.let { toggleBatch ->
                        {
                            toggleBatch(selectedSongs)
                            selectedSongIds.clear()
                        }
                    },
                    favoriteLabel = if (allSelectedFavorite) {
                        stringResource(R.string.remove_from_favorites_action)
                    } else {
                        stringResource(R.string.add_to_favorites_action)
                    },
                    onDelete = { songsToDelete = selectedSongs }
                )
            }
        }
    }

    if (showFilterSheet) {
        SongFilterSheet(
            songs = songs,
            applied = songFilter,
            onApply = {
                onSongFilterChange(it)
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false }
        )
    }

    SongActionDialogs(
        songsForPlaylist = songsForPlaylist,
        songsToDelete = songsToDelete,
        playlists = playlists,
        allSongsMap = allSongsMap,
        onDismissPlaylist = { songsForPlaylist = null },
        onDismissDelete = { songsToDelete = null },
        onAddToPlaylist = onAddToPlaylist,
        onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
        onFinished = {
            selectedSongIds.clear()
        },
        onDeleteSongsFromDevice = onDeleteSongsFromDevice
    )
}
