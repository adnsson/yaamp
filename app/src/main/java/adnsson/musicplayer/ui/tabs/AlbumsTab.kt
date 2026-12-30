package adnsson.musicplayer.ui.tabs

import adnsson.musicplayer.ui.components.sheet.CategoryJumpSheet
import adnsson.musicplayer.ui.components.sheet.CategoryJumpTarget
import adnsson.musicplayer.ui.components.sheet.LibraryItemOptionsSheet
import adnsson.musicplayer.R
import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.AlbumSortOption
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.SearchFilter
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.detail.SongActionDialogs
import adnsson.musicplayer.ui.components.feedback.ScallopEmptyStateBadge
import adnsson.musicplayer.ui.components.library.AlbumGridCard
import adnsson.musicplayer.ui.components.library.AlbumListCard
import adnsson.musicplayer.ui.components.library.AlbumsToolbarHeader
import adnsson.musicplayer.ui.components.library.InlineLibrarySearchBar
import adnsson.musicplayer.ui.components.library.SearchReveal
import adnsson.musicplayer.ui.components.library.SelectionActionPillBar
import adnsson.musicplayer.ui.components.library.SelectionReveal
import adnsson.musicplayer.ui.components.library.rememberFabBottomPadding
import adnsson.musicplayer.ui.components.library.rememberHeaderEntrance
import adnsson.musicplayer.ui.components.scroll.GridPillScrollbar
import adnsson.musicplayer.ui.components.scroll.PillScrollbar
import adnsson.musicplayer.ui.components.scroll.SongsFloatingActionPill
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import adnsson.musicplayer.util.LocalizedCategoryHeader
import adnsson.musicplayer.util.PreferenceCategoryHeader
import adnsson.musicplayer.util.dateAddedBucketLabel
import adnsson.musicplayer.util.titleSectionLetter
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as lazyGridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed as lazyListItemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface AlbumGridRow {
    data class SectionHeader(val label: String, val isLocalizedKey: Boolean) : AlbumGridRow
    data class AlbumCell(val album: AlbumGroup, val position: GroupPosition) : AlbumGridRow
}

private fun groupPositionForIndex(index: Int, size: Int): GroupPosition = when {
    size <= 1 -> GroupPosition.SINGLE
    index == 0 -> GroupPosition.TOP
    index == size - 1 -> GroupPosition.BOTTOM
    else -> GroupPosition.MIDDLE
}

private fun albumCategoryOf(album: AlbumGroup, sortOption: AlbumSortOption): Pair<String, Boolean> {
    return when (sortOption) {
        AlbumSortOption.TITLE -> titleSectionLetter(album.title) to true
        AlbumSortOption.ARTIST -> titleSectionLetter(album.artist) to true
        AlbumSortOption.YEAR -> (if (album.year > 0) "${album.year}" else "#") to false
        AlbumSortOption.DATE_ADDED -> dateAddedBucketLabel(
            album.songs.maxOfOrNull { it.dateAddedSeconds } ?: 0L
        ) to true
    }
}

private fun buildCategorizedAlbumRows(
    albums: List<AlbumGroup>,
    sortOption: AlbumSortOption
): List<AlbumGridRow> {
    if (albums.isEmpty()) return emptyList()
    val rows = ArrayList<AlbumGridRow>(albums.size + 16)
    var index = 0
    while (index < albums.size) {
        val (category, isLocalized) = albumCategoryOf(albums[index], sortOption)
        rows.add(AlbumGridRow.SectionHeader(label = category, isLocalizedKey = isLocalized))
        var end = index + 1
        while (end < albums.size && albumCategoryOf(albums[end], sortOption).first == category) {
            end++
        }
        val groupSize = end - index
        for (i in index until end) {
            rows.add(
                AlbumGridRow.AlbumCell(
                    album = albums[i],
                    position = groupPositionForIndex(i - index, groupSize)
                )
            )
        }
        index = end
    }
    return rows
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumsTabContent(
    albums: List<AlbumGroup>,
    playlists: List<PlaylistEntity>,
    allSongsMap: Map<Long, Song> = emptyMap(),
    currentSongId: Long? = null,
    sortOption: AlbumSortOption,
    isSortAscending: Boolean,
    onChangeSort: (AlbumSortOption) -> Unit,
    onPlayAll: (List<Song>) -> Unit,
    onShuffleAll: (List<Song>) -> Unit,
    onPlayNext: (List<Song>) -> Unit,
    onAddToQueue: (List<Song>) -> Unit,
    onAddToPlaylist: (Long, List<Song>) -> Unit,
    onCreatePlaylistAndAdd: (String, List<Song>) -> Unit = { _, _ -> },
    onDeleteSongsFromDevice: (List<Song>) -> Unit,
    pinnedAlbumIds: Set<Long> = emptySet(),
    onPinAlbumsToHome: ((List<AlbumGroup>) -> Unit)? = null,
    onSelectAlbum: (AlbumGroup) -> Unit,
    gridState: LazyGridState,
    isFilterOpen: Boolean = false,
    onCloseFilter: () -> Unit = {},
    isSearchOpen: Boolean = false,
    searchQuery: String = "",
    selectedFilter: SearchFilter = SearchFilter.ALL,
    onSearchQueryChange: (String) -> Unit = {},
    onSelectFilter: (SearchFilter) -> Unit = {},
    hasMiniPlayer: Boolean = false,
    isTabSelected: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewPrefs = remember(context) {
        context.getSharedPreferences("library_view_prefs", Context.MODE_PRIVATE)
    }
    var isGridView by rememberSaveable("albums_is_grid_view") {
        mutableStateOf(viewPrefs.getBoolean("albums_is_grid_view", true))
    }

    val toggleBtnScale = remember { Animatable(1f) }
    val header = rememberHeaderEntrance(isTabSelected)
    val headerOffsetDp = header.offsetDp
    val headerAlpha = header.alpha

    var localFilterQuery by rememberSaveable("albums_local_filter") { mutableStateOf("") }
    var isFirstSortEffect by rememberSaveable("albums_sort_init") { mutableStateOf(true) }

    LaunchedEffect(isFilterOpen) {
        if (!isFilterOpen && localFilterQuery.isNotEmpty()) {
            localFilterQuery = ""
        }
    }

    val filteredAlbums = remember(albums, localFilterQuery) {
        val q = localFilterQuery.trim()
        if (q.isEmpty()) {
            albums
        } else {
            albums.filter { album ->
                album.title.contains(q, ignoreCase = true) ||
                    album.artist.contains(q, ignoreCase = true)
            }
        }
    }

    val categorizedRows = remember(filteredAlbums, sortOption) {
        buildCategorizedAlbumRows(filteredAlbums, sortOption)
    }

    val allAlbumSongs = remember(filteredAlbums) {
        filteredAlbums.flatMap { it.songs }
    }

    val albumLabels = remember(categorizedRows, sortOption) {
        categorizedRows.map { row ->
            when (row) {
                is AlbumGridRow.SectionHeader -> row.label
                is AlbumGridRow.AlbumCell -> when (sortOption) {
                    AlbumSortOption.TITLE -> row.album.title
                    AlbumSortOption.ARTIST -> row.album.artist
                    AlbumSortOption.YEAR -> if (row.album.year > 0) "${row.album.year}" else "#"
                    AlbumSortOption.DATE_ADDED -> dateAddedBucketLabel(
                        row.album.songs.maxOfOrNull { it.dateAddedSeconds } ?: 0L
                    )
                }
            }
        }
    }

    val selectedAlbumIds = remember { mutableStateListOf<Long>() }
    val isSelectionMode = selectedAlbumIds.isNotEmpty()

    BackHandler(enabled = isFilterOpen && !isSelectionMode) {
        localFilterQuery = ""
        onCloseFilter()
    }
    BackHandler(enabled = isSelectionMode) {
        selectedAlbumIds.clear()
    }

    var songsForPlaylist by remember { mutableStateOf<List<Song>?>(null) }
    var songsToDelete by remember { mutableStateOf<List<Song>?>(null) }
    var optionsAlbum by remember { mutableStateOf<AlbumGroup?>(null) }

    LaunchedEffect(sortOption, isSortAscending) {
        if (isFirstSortEffect) {
            isFirstSortEffect = false
        } else {
            gridState.scrollToItem(0)
        }
    }

    var categoryJumpFrom by remember { mutableStateOf<Int?>(null) }
    var highlightedAlbumId by remember { mutableStateOf<Long?>(null) }
    val leadingItemCount = 1
    val currentAlbumRowIndex = remember(categorizedRows, currentSongId, allSongsMap) {
        if (currentSongId == null) {
            -1
        } else {
            val bySongId = categorizedRows.indexOfFirst { row ->
                row is AlbumGridRow.AlbumCell && row.album.songs.any { it.id == currentSongId }
            }
            if (bySongId >= 0) {
                bySongId
            } else {
                val songAlbum = allSongsMap[currentSongId]?.album
                if (songAlbum.isNullOrBlank()) {
                    -1
                } else {
                    categorizedRows.indexOfFirst { row ->
                        row is AlbumGridRow.AlbumCell && row.album.title.equals(songAlbum, ignoreCase = true)
                    }
                }
            }
        }
    }
    val currentAlbumId = remember(categorizedRows, currentAlbumRowIndex) {
        (categorizedRows.getOrNull(currentAlbumRowIndex) as? AlbumGridRow.AlbumCell)?.album?.id
    }
    val currentIndexInList = remember(currentAlbumRowIndex, leadingItemCount) {
        if (currentAlbumRowIndex >= 0) currentAlbumRowIndex + leadingItemCount else -1
    }

    val fabBottomPadding by rememberFabBottomPadding(hasMiniPlayer)

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPadding = navBottom + if (hasMiniPlayer) 172.dp else 96.dp

    val onToggleViewMode: () -> Unit = {
        val next = !isGridView
        isGridView = next
        viewPrefs.edit().putBoolean("albums_is_grid_view", next).apply()
        scope.launch {
            toggleBtnScale.animateTo(0.8f, tween(90, easing = FastOutSlowInEasing))
            toggleBtnScale.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 500f))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SearchReveal(isFilterOpen) {
            Column {
                InlineLibrarySearchBar(
                    searchQuery = localFilterQuery,
                    selectedFilter = selectedFilter,
                    onSearchQueryChange = { localFilterQuery = it },
                    onSelectFilter = onSelectFilter
                )
                Spacer(modifier = Modifier.height(Dimens.Space12))
            }
        }
        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            // Grid tidak punya fillParentMaxHeight; samakan dengan tab Songs/Artists (75% area tampil).
            val emptyStateHeight = ((maxHeight - Dimens.Space4 - listBottomPadding) * 0.75f)
                .coerceAtLeast(280.dp)
                            LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(if (isGridView) 2 else 1),
                    contentPadding = PaddingValues(
                        start = if (isGridView) Dimens.Space16 else 0.dp,
                        end = if (isGridView) Dimens.Space16 else 0.dp,
                        top = Dimens.Space4,
                        bottom = listBottomPadding
                    ),
                    horizontalArrangement = Arrangement.spacedBy(if (isGridView) Dimens.Space12 else 0.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isGridView) Dimens.Space14 else 0.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Search dan header digabung: item kosong di grid tetap kena jarak antar item.
                    item(
                        key = "albums_grid_header",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        Column {

                            AlbumsToolbarHeader(
                                isSelectionMode = isSelectionMode,
                                filteredCount = filteredAlbums.size,
                                allAlbumSongs = allAlbumSongs,
                                isGridView = isGridView,
                                toggleBtnScale = toggleBtnScale.value,
                                headerOffsetDp = headerOffsetDp.value,
                                headerAlpha = headerAlpha.value,
                                sortOption = sortOption,
                                isSortAscending = isSortAscending,
                                horizontalPadding = if (isGridView) 0.dp else Dimens.Space16,
                                onPlayAll = onPlayAll,
                                onShuffleAll = onShuffleAll,
                                onToggleViewMode = onToggleViewMode,
                                onChangeSort = onChangeSort
                            )
                        }
                    }

                    if (filteredAlbums.isEmpty()) {
                        item(
                            key = "albums_grid_empty",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            val trimmedQuery = localFilterQuery.trim()
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    // Grid menambah jarak 14dp di bawah header; samakan dengan tab Songs/Artists.
                                    // Saat search terbuka, kompensasi jarak tambahan di bawah kolom search.
                                .offset(y = (if (isGridView) (-8).dp else 6.dp) - (if (isFilterOpen) 8.dp else 0.dp))
                                    .height(emptyStateHeight)
                            ) {
                                ScallopEmptyStateBadge(
                                    message = if (trimmedQuery.isNotEmpty()) {
                                        stringResource(R.string.home_search_no_results, trimmedQuery)
                                    } else {
                                        stringResource(R.string.empty_albums_library)
                                    },
                                    icon = if (trimmedQuery.isNotEmpty()) Icons.Rounded.Search else Icons.Rounded.Album
                                )
                            }
                        }
                    }

                    lazyGridItemsIndexed(
                        items = categorizedRows,
                        key = { idx, row ->
                            when (row) {
                                is AlbumGridRow.SectionHeader -> "grid_hdr_${idx}_${row.label}"
                                is AlbumGridRow.AlbumCell -> "grid_alb_${row.album.id}_$idx"
                            }
                        },
                        span = { _, row ->
                            when (row) {
                                is AlbumGridRow.SectionHeader -> GridItemSpan(maxLineSpan)
                                is AlbumGridRow.AlbumCell -> GridItemSpan(1)
                            }
                        },
                        contentType = { _, row ->
                            when (row) {
                                is AlbumGridRow.SectionHeader -> "header"
                                is AlbumGridRow.AlbumCell -> "album_grid"
                            }
                        }
                    ) { rowIndex, row ->
                        when (row) {
                            is AlbumGridRow.SectionHeader -> {
                                Box(modifier = Modifier.padding(horizontal = if (isGridView) 0.dp else Dimens.Space16)) {
                                    if (row.isLocalizedKey) {
                                        LocalizedCategoryHeader(label = row.label) { categoryJumpFrom = rowIndex }
                                    } else {
                                        PreferenceCategoryHeader(letter = row.label) { categoryJumpFrom = rowIndex }
                                    }
                                }
                            }

                            is AlbumGridRow.AlbumCell -> {
                                val album = row.album
                                val isSelected = selectedAlbumIds.contains(album.id)
                                val isPinned = pinnedAlbumIds.contains(album.id)
                                val isCurrentAlbum = currentAlbumId != null && album.id == currentAlbumId
                                val isHighlightedPulse = highlightedAlbumId != null && album.id == highlightedAlbumId
                                Box(modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)) {
                                    if (isGridView) {
                                        AlbumGridCard(
                                    album = album,
                                    isSelected = isSelected,
                                    isCurrentAlbum = isCurrentAlbum,
                                    isHighlightedPulse = isHighlightedPulse,
                                    isPinned = isPinned,
                                    isSelectionMode = isSelectionMode,
                                    onClick = {
                                        if (isSelectionMode) {
                                            if (isSelected) selectedAlbumIds.remove(album.id)
                                            else selectedAlbumIds.add(album.id)
                                        } else {
                                            onSelectAlbum(album)
                                        }
                                    },
                                    onLongClick = {
                                        if (!isSelectionMode) optionsAlbum = album
                                        else if (!isSelected) selectedAlbumIds.add(album.id)
                                    }
                                )
                                    } else {
                                        AlbumListCard(
                                    album = album,
                                    position = row.position,
                                    isSelected = isSelected,
                                    isCurrentAlbum = isCurrentAlbum,
                                    isHighlightedPulse = isHighlightedPulse,
                                    isPinned = isPinned,
                                    isSelectionMode = isSelectionMode,
                                    onClick = {
                                        if (isSelectionMode) {
                                            if (isSelected) selectedAlbumIds.remove(album.id)
                                            else selectedAlbumIds.add(album.id)
                                        } else {
                                            onSelectAlbum(album)
                                        }
                                    },
                                    onLongClick = {
                                        if (!isSelectionMode) optionsAlbum = album
                                        else if (!isSelected) selectedAlbumIds.add(album.id)
                                    }
                                )
                                    }
                                }
                            }
                        }
                    }
                }

                categoryJumpFrom?.let { from ->
                    CategoryJumpSheet(
                        targets = categorizedRows.mapIndexedNotNull { index, row ->
                            (row as? AlbumGridRow.SectionHeader)?.let {
                                CategoryJumpTarget(it.label, index, localized = it.isLocalizedKey)
                            }
                        },
                        selectedRowIndex = from,
                        onPick = { target ->
                            categoryJumpFrom = null
                            scope.launch { gridState.scrollToItem(target.rowIndex + leadingItemCount) }
                        },
                        onDismiss = { categoryJumpFrom = null }
                    )
                }

                GridPillScrollbar(
                    gridState = gridState,
                    itemLabels = albumLabels,
                    hasMiniPlayer = hasMiniPlayer,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )

                SongsFloatingActionPill(
                    gridState = gridState,
                    currentSongIndexInList = if (isSelectionMode) -1 else currentIndexInList,
                    visible = !isSelectionMode,
                    onScrollToTop = {
                        scope.launch {
                            gridState.animateScrollToItem(0)
                        }
                    },
                    onScrollToCurrentSong = {
                        if (currentIndexInList >= 0) {
                            scope.launch {
                                gridState.animateScrollToItem(currentIndexInList)
                                highlightedAlbumId = currentAlbumId
                                delay(1400L)
                                highlightedAlbumId = null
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
                    .padding(bottom = if (hasMiniPlayer) 184.dp else 110.dp)
            ) {
                val selectedAlbums = filteredAlbums.filter { selectedAlbumIds.contains(it.id) }
                val selectedSongs = selectedAlbums.flatMap { it.songs }
                val allAlbumsPinned = selectedAlbums.isNotEmpty() && selectedAlbums.all { pinnedAlbumIds.contains(it.id) }
                SelectionActionPillBar(
                    selectedCount = selectedAlbums.size,
                    totalCount = filteredAlbums.size,
                    onSelectAll = {
                        selectedAlbumIds.clear()
                        selectedAlbumIds.addAll(filteredAlbums.map { it.id })
                    },
                    onClearSelection = { selectedAlbumIds.clear() },
                    onPlayNext = {
                        onPlayNext(selectedSongs)
                        selectedAlbumIds.clear()
                    },
                    onAddToQueue = {
                        onAddToQueue(selectedSongs)
                        selectedAlbumIds.clear()
                    },
                    onAddToPlaylist = {
                        songsForPlaylist = selectedSongs
                    },
                    onPinToHome = onPinAlbumsToHome?.let { pin ->
                        {
                            pin(selectedAlbums)
                            selectedAlbumIds.clear()
                        }
                    },
                    pinLabel = if (allAlbumsPinned) {
                        stringResource(R.string.unpin_from_home_action)
                    } else {
                        stringResource(R.string.pin_to_home_action)
                    },
                    onDelete = {
                        songsToDelete = selectedSongs
                    }
                )
            }
        }
    }

    optionsAlbum?.let { album ->
        LibraryItemOptionsSheet(
            title = album.title,
            onSelect = { selectedAlbumIds.add(album.id) },
            onPlayNext = { onPlayNext(album.songs) },
            onAddToQueue = { onAddToQueue(album.songs) },
            onAddToPlaylist = { songsForPlaylist = album.songs },
            onDelete = { songsToDelete = album.songs },
            onDismiss = { optionsAlbum = null },
            isPinnedToHome = album.id in pinnedAlbumIds,
            onTogglePin = onPinAlbumsToHome?.let { pin -> { pin(listOf(album)) } }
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
            selectedAlbumIds.clear()
        },
        onDeleteSongsFromDevice = onDeleteSongsFromDevice
    )
}
