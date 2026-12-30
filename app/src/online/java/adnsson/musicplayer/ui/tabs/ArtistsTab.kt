package adnsson.musicplayer.ui.tabs

import adnsson.musicplayer.util.buildSongCountRows
import adnsson.musicplayer.ui.components.sheet.CategoryJumpSheet
import adnsson.musicplayer.ui.components.sheet.CategoryJumpTarget
import adnsson.musicplayer.ui.components.sheet.LibraryItemOptionsSheet
import adnsson.musicplayer.R
import adnsson.musicplayer.data.repository.ArtistBioRepository
import adnsson.musicplayer.model.ArtistGroup
import adnsson.musicplayer.model.ArtistSortOption
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.SearchFilter
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.buttons.LibraryCoupledActionButtons
import adnsson.musicplayer.ui.components.buttons.LibrarySortCircleButton
import adnsson.musicplayer.ui.components.detail.SongActionDialogs
import adnsson.musicplayer.ui.components.feedback.ScallopEmptyStateBadge
import adnsson.musicplayer.ui.components.library.InlineLibrarySearchBar
import adnsson.musicplayer.ui.components.library.SearchReveal
import adnsson.musicplayer.ui.components.library.SelectionActionPillBar
import adnsson.musicplayer.ui.components.library.SelectionReveal
import adnsson.musicplayer.ui.components.library.rememberFabBottomPadding
import adnsson.musicplayer.ui.components.library.rememberHeaderEntrance
import adnsson.musicplayer.ui.components.scroll.PillScrollbar
import adnsson.musicplayer.ui.components.scroll.SongsFloatingActionPill
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.CategorizedRow
import adnsson.musicplayer.util.LocalizedCategoryHeader
import adnsson.musicplayer.util.buildCategorizedRows
import adnsson.musicplayer.util.buildDateAddedRows
import adnsson.musicplayer.util.groupCardShape
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArtistsTabContent(
    artists: List<ArtistGroup>,
    playlists: List<PlaylistEntity> = emptyList(),
    allSongsMap: Map<Long, Song> = emptyMap(),
    currentSongId: Long? = null,
    sortOption: ArtistSortOption,
    isSortAscending: Boolean,
    onChangeSort: (ArtistSortOption) -> Unit,
    onPlayAll: (List<Song>) -> Unit,
    onShuffleAll: (List<Song>) -> Unit,
    onPlayNext: (List<Song>) -> Unit = {},
    onAddToQueue: (List<Song>) -> Unit = {},
    onAddToPlaylist: (Long, List<Song>) -> Unit = { _, _ -> },
    onCreatePlaylistAndAdd: (String, List<Song>) -> Unit = { _, _ -> },
    onDeleteSongsFromDevice: (List<Song>) -> Unit = {},
    pinnedArtistNames: Set<String> = emptySet(),
    onPinArtistsToHome: ((List<ArtistGroup>) -> Unit)? = null,
    onSelectArtist: (ArtistGroup) -> Unit,
    listState: LazyListState,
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
    val header = rememberHeaderEntrance(isTabSelected)
    val headerOffsetDp = header.offsetDp
    val headerAlpha = header.alpha

    val appContext = LocalContext.current.applicationContext
    val deezerPhotos by ArtistBioRepository.artistPhotoUrls.collectAsState()
    val customArtistPhotos by ArtistBioRepository.customArtistPhotos.collectAsState()
    LaunchedEffect(Unit) {
        ArtistBioRepository.loadCustomArtistPhotos(appContext)
        ArtistBioRepository.loadCachedArtistPhotos(appContext)
    }


    var localFilterQuery by rememberSaveable("artists_local_filter") { mutableStateOf("") }

    LaunchedEffect(isFilterOpen) {
        if (!isFilterOpen && localFilterQuery.isNotEmpty()) {
            localFilterQuery = ""
        }
    }

    val filteredArtists = remember(artists, localFilterQuery) {
        val q = localFilterQuery.trim()
        if (q.isEmpty()) {
            artists
        } else {
            artists.filter { artist ->
                artist.name.contains(q, ignoreCase = true)
            }
        }
    }

    val allArtistSongs = remember(filteredArtists) {
        filteredArtists.flatMap { it.songs }
    }

    val (rows, scrollLabels) = remember(filteredArtists, sortOption, isSortAscending) {
        when (sortOption) {
            ArtistSortOption.SONG_COUNT -> buildSongCountRows(filteredArtists) { it.songCount }
            ArtistSortOption.DATE_ADDED -> buildDateAddedRows(filteredArtists, ascending = isSortAscending) { group ->
                group.songs.maxOfOrNull { it.dateAddedSeconds } ?: 0L
            }
            ArtistSortOption.NAME -> buildCategorizedRows(filteredArtists, sortAscending = isSortAscending) { it.name }
        }
    }

    val selectedArtistNames = remember { mutableStateListOf<String>() }
    val isSelectionMode = selectedArtistNames.isNotEmpty()

    BackHandler(enabled = isFilterOpen && !isSelectionMode) {
        localFilterQuery = ""
        onCloseFilter()
    }
    BackHandler(enabled = isSelectionMode) {
        selectedArtistNames.clear()
    }

    var songsForPlaylist by remember { mutableStateOf<List<Song>?>(null) }
    var songsToDelete by remember { mutableStateOf<List<Song>?>(null) }
    var optionsArtist by remember { mutableStateOf<ArtistGroup?>(null) }

    LaunchedEffect(sortOption, isSortAscending) {
        listState.scrollToItem(0)
    }

    val locateScope = rememberCoroutineScope()
    var categoryJumpFrom by remember { mutableStateOf<Int?>(null) }
    var highlightedArtistName by remember { mutableStateOf<String?>(null) }
    val leadingItemCount = 2
    val currentArtistRowIndex = remember(rows, currentSongId, allSongsMap) {
        if (currentSongId == null) {
            -1
        } else {
            val bySongId = rows.indexOfFirst { row ->
                row is CategorizedRow.Item && row.data.songs.any { it.id == currentSongId }
            }
            if (bySongId >= 0) {
                bySongId
            } else {
                val songArtist = allSongsMap[currentSongId]?.artistNames?.firstOrNull()
                if (songArtist.isNullOrBlank()) {
                    -1
                } else {
                    rows.indexOfFirst { row ->
                        row is CategorizedRow.Item && row.data.name.equals(songArtist, ignoreCase = true)
                    }
                }
            }
        }
    }
    val currentArtistName = remember(rows, currentArtistRowIndex) {
        (rows.getOrNull(currentArtistRowIndex) as? CategorizedRow.Item)?.data?.name
    }
    val currentIndexInList = remember(currentArtistRowIndex, leadingItemCount) {
        if (currentArtistRowIndex >= 0) currentArtistRowIndex + leadingItemCount else -1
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
                item(key = "artists_inline_search") {
                }

                item(key = "artists_toolbar_header") {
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
                                        if (allArtistSongs.isNotEmpty()) onPlayAll(allArtistSongs)
                                    },
                                    secondaryLabel = stringResource(R.string.shuffle_action),
                                    secondaryIcon = Icons.Rounded.Shuffle,
                                    onSecondaryClick = {
                                        if (allArtistSongs.isNotEmpty()) onShuffleAll(allArtistSongs)
                                    },
                                    enabled = allArtistSongs.isNotEmpty()
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                LibrarySortCircleButton(
                                    sortOptions = listOf(
                                        ArtistSortOption.NAME to stringResource(R.string.sort_name),
                                        ArtistSortOption.SONG_COUNT to stringResource(R.string.sort_song_count),
                                        ArtistSortOption.DATE_ADDED to stringResource(R.string.sort_date_added)
                                    ),
                                    selectedSort = sortOption,
                                    isSortAscending = isSortAscending,
                                    onSelectSort = onChangeSort
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.artists_count_format, filteredArtists.size),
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

                if (filteredArtists.isEmpty()) {
                    item(key = "artists_empty") {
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
                                } else {
                                    stringResource(R.string.empty_artists_library)
                                },
                                icon = if (trimmedQuery.isNotEmpty()) Icons.Rounded.Search else Icons.Rounded.Person
                            )
                        }
                    }
                }

                itemsIndexed(
                    items = rows,
                    key = { idx, row ->
                        when (row) {
                            is CategorizedRow.Header -> "art_hdr_${sortOption.name}_${isSortAscending}_${row.letter}_$idx"
                            is CategorizedRow.Item -> "art_${sortOption.name}_${isSortAscending}_${row.data.name}"
                        }
                    }
                ) { rowIndex, row ->
                    when (row) {
                        is CategorizedRow.Header -> LocalizedCategoryHeader(row.letter) {
                            categoryJumpFrom = rowIndex
                        }
                        is CategorizedRow.Item -> {
                            val artist = row.data
                            val shape = groupCardShape(row.position)
                            val isSelected = selectedArtistNames.contains(artist.name)
                            val isPinned = pinnedArtistNames.contains(artist.name)
                            val isCurrentArtist = currentArtistName != null && artist.name == currentArtistName
                            val isHighlightedPulse = highlightedArtistName != null && artist.name == highlightedArtistName

                            Surface(
                                shape = shape,
                                color = when {
                                    isSelected -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                    isHighlightedPulse -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    isCurrentArtist -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f)
                                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Dimens.Space16, vertical = 1.dp)
                                    .clip(shape)
                                    .then(
                                        if (isSelected) Modifier.border(
                                            width = 1.5.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                            shape = shape
                                        ) else Modifier
                                    )
                                    .combinedClickable(
                                        onClick = {
                                            if (isSelectionMode) {
                                                if (isSelected) selectedArtistNames.remove(artist.name)
                                                else selectedArtistNames.add(artist.name)
                                            } else {
                                                onSelectArtist(artist)
                                            }
                                        },
                                        onLongClick = {
                                            if (!isSelectionMode) optionsArtist = artist
                                            else if (!isSelected) selectedArtistNames.add(artist.name)
                                        }
                                    )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(Dimens.Space12)
                                ) {
                                    // Small (~250px) thumbnail: the row only shows it at 50dp.
                                    val customPhoto = ArtistBioRepository.customPhotoFor(customArtistPhotos, artist.name)
                                    val deezerThumb = ArtistBioRepository.photoFor(deezerPhotos, artist.name)?.thumbUrl
                                    var deezerFailed by remember(deezerThumb) { mutableStateOf(false) }
                                    AsyncImage(
                                        model = when {
                                            customPhoto != null -> customPhoto
                                            deezerThumb != null && !deezerFailed -> deezerThumb
                                            else -> artist.coverUri
                                        },
                                        contentDescription = artist.name,
                                        contentScale = ContentScale.Crop,
                                        onError = { if (customPhoto == null && deezerThumb != null) deezerFailed = true },
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.secondaryContainer)
                                    )
                                    Spacer(modifier = Modifier.width(Dimens.Space14))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = artist.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = if (isCurrentArtist) FontWeight.Bold else FontWeight.SemiBold,
                                            color = if (isCurrentArtist) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(Dimens.Space2))
                                        Text(
                                            text = stringResource(R.string.albums_songs_format, artist.albumCount, artist.songCount),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    if (isSelectionMode) {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Rounded.Check else Icons.Rounded.RadioButtonUnchecked,
                                            contentDescription = null,
                                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        if (isPinned) {
                                            Icon(
                                                imageVector = Icons.Rounded.PushPin,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .padding(end = Dimens.Space6)
                                                    .size(Dimens.StatusIcon)
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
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
                            highlightedArtistName = currentArtistName
                            delay(1400L)
                            highlightedArtistName = null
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
                val selectedArtists = filteredArtists.filter { selectedArtistNames.contains(it.name) }
                val selectedSongs = selectedArtists.flatMap { it.songs }
                val allArtistsPinned = selectedArtists.isNotEmpty() && selectedArtists.all { pinnedArtistNames.contains(it.name) }

                SelectionActionPillBar(
                    selectedCount = selectedArtists.size,
                    totalCount = filteredArtists.size,
                    onSelectAll = {
                        selectedArtistNames.clear()
                        selectedArtistNames.addAll(filteredArtists.map { it.name })
                    },
                    onClearSelection = { selectedArtistNames.clear() },
                    onPlayNext = {
                        onPlayNext(selectedSongs)
                        selectedArtistNames.clear()
                    },
                    onAddToQueue = {
                        onAddToQueue(selectedSongs)
                        selectedArtistNames.clear()
                    },
                    onAddToPlaylist = {
                        songsForPlaylist = selectedSongs
                    },
                    onPinToHome = onPinArtistsToHome?.let { pin ->
                        {
                            pin(selectedArtists)
                            selectedArtistNames.clear()
                        }
                    },
                    pinLabel = if (allArtistsPinned) {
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

    optionsArtist?.let { artist ->
        LibraryItemOptionsSheet(
            title = artist.name,
            onSelect = { selectedArtistNames.add(artist.name) },
            onPlayNext = { onPlayNext(artist.songs) },
            onAddToQueue = { onAddToQueue(artist.songs) },
            onAddToPlaylist = { songsForPlaylist = artist.songs },
            onDelete = { songsToDelete = artist.songs },
            onDismiss = { optionsArtist = null },
            isPinnedToHome = artist.name in pinnedArtistNames,
            onTogglePin = onPinArtistsToHome?.let { pin -> { pin(listOf(artist)) } }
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
            selectedArtistNames.clear()
        },
        onDeleteSongsFromDevice = onDeleteSongsFromDevice
    )
}
