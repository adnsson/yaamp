package adnsson.musicplayer.ui.screens.detail

import adnsson.musicplayer.ui.components.feedback.TapLock
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedVisibility
import adnsson.musicplayer.ui.components.library.SelectionActionPillBar
import adnsson.musicplayer.R
import adnsson.musicplayer.data.prefs.rememberPersistedEnum
import adnsson.musicplayer.model.HomeSongCollection
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.buttons.LibraryCoupledActionButtons
import adnsson.musicplayer.ui.components.detail.CollectionSearchField
import adnsson.musicplayer.ui.components.detail.DetailBackdrop
import adnsson.musicplayer.ui.components.detail.DetailBarButton
import adnsson.musicplayer.ui.components.detail.DetailHeroColumn
import adnsson.musicplayer.ui.components.detail.DetailTopBar
import adnsson.musicplayer.ui.components.detail.SongActionDialogs
import adnsson.musicplayer.ui.components.detail.rememberDetailCollapse
import adnsson.musicplayer.ui.components.home.MixQuadrantImage
import adnsson.musicplayer.ui.components.library.SongPreferenceCard
import adnsson.musicplayer.ui.components.scroll.PillScrollbar
import adnsson.musicplayer.ui.components.scroll.scrollableRoundedPanel
import adnsson.musicplayer.ui.components.sheet.ExpressiveActionBottomSheet
import adnsson.musicplayer.ui.components.sheet.SheetMenuAction
import adnsson.musicplayer.ui.dialogs.ExpressiveConfirmDeleteSheet
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Calendar

private enum class LastAddedFilter(@param:StringRes val labelRes: Int) {
    ONE_WEEK(R.string.last_added_filter_1_week),
    ONE_MONTH(R.string.last_added_filter_1_month),
    THREE_MONTHS(R.string.last_added_filter_3_months),
    SIX_MONTHS(R.string.last_added_filter_6_months),
    ONE_YEAR(R.string.last_added_filter_1_year),
    ALL_TIME(R.string.last_added_filter_all_time);

    fun cutoffEpochSeconds(): Long {
        if (this == ALL_TIME) return 0L
        val cal = Calendar.getInstance()
        when (this) {
            ONE_WEEK -> cal.add(Calendar.DAY_OF_YEAR, -7)
            ONE_MONTH -> cal.add(Calendar.MONTH, -1)
            THREE_MONTHS -> cal.add(Calendar.MONTH, -3)
            SIX_MONTHS -> cal.add(Calendar.MONTH, -6)
            ONE_YEAR -> cal.add(Calendar.YEAR, -1)
            ALL_TIME -> Unit
        }
        return cal.timeInMillis / 1000L
    }
}

@Composable
fun HomeCollectionDetailScreen(
    collection: HomeSongCollection,
    currentSongId: Long?,
    playlists: List<PlaylistEntity>,
    allSongsMap: Map<Long, Song> = emptyMap(),
    isPlaying: Boolean = true,
    hasMiniPlayer: Boolean = (currentSongId != null),
    favoriteSongIds: Set<Long> = emptySet(),
    onToggleFavoriteSong: ((Song) -> Unit)? = null,
    onTogglePlayPause: (() -> Unit)? = null,
    onBack: () -> Unit,
    onClearHistory: (() -> Unit)? = null,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onPlayNext: (List<Song>) -> Unit,
    onAddToQueue: (List<Song>) -> Unit,
    onAddToPlaylist: (Long, List<Song>) -> Unit,
    onCreatePlaylistAndAdd: (String, List<Song>) -> Unit = { _, _ -> },
    onDeleteSongsFromDevice: (List<Song>) -> Unit
) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
    val backgroundCoverUri = collection.coverUris.firstOrNull()
        ?: collection.songs.firstOrNull()?.albumArtUri

    val lastAddedTitle = stringResource(R.string.home_qs_last_added)
    val isLastAdded = collection.title == lastAddedTitle
    var selectedFilter by rememberPersistedEnum(
        "home_last_added_filter", LastAddedFilter.ALL_TIME, LastAddedFilter.entries.toTypedArray()
    )
    var showFilterSheet by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var isSearchOpen by remember(collection.title) { mutableStateOf(false) }
    var searchQuery by remember(collection.title) { mutableStateOf("") }
    BackHandler(enabled = isSearchOpen) {
        isSearchOpen = false
        searchQuery = ""
    }

    val displayedSongs = remember(collection.songs, isLastAdded, selectedFilter, searchQuery) {
        val byDate = if (!isLastAdded || selectedFilter == LastAddedFilter.ALL_TIME) {
            collection.songs
        } else {
            val cutoffSeconds = selectedFilter.cutoffEpochSeconds()
            collection.songs.filter { it.dateAddedSeconds >= cutoffSeconds }
        }
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            byDate
        } else {
            byDate.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.artist.contains(query, ignoreCase = true) ||
                    it.album.contains(query, ignoreCase = true)
            }
        }
    }

    val scrollbarLabels = remember(displayedSongs) {
        if (displayedSongs.size < 5) {
            emptyList()
        } else {
            listOf("1", "1") + displayedSongs.indices.map { (it + 1).toString() }
        }
    }

    var targetSongsForPlaylist by remember { mutableStateOf<List<Song>?>(null) }
    var targetSongsToDelete by remember { mutableStateOf<List<Song>?>(null) }
    val selectedSongIds = remember(collection.title) { mutableStateListOf<Long>() }
    val isSelectionMode = selectedSongIds.isNotEmpty()
    BackHandler(enabled = isSelectionMode) { selectedSongIds.clear() }
    val listState = rememberLazyListState()

    val collapse = rememberDetailCollapse(listState)
    val collapseFraction by collapse.fraction
    val topBarAlpha by collapse.topBarAlpha

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceColor)
    ) {
        DetailBackdrop(backgroundCoverUri) { collapseFraction }

        if (collection.songs.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(top = 64.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_no_tracks),
                    color = onSurfaceVariantColor
                )
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        top = 64.dp,
                        bottom = if (hasMiniPlayer) 160.dp else Dimens.Space24
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .scrollableRoundedPanel(listState)
                ) {
                    item(key = "hero") {
                        TapLock(locked = isSelectionMode) {
                            DetailHeroColumn(collapseFraction) {
                                if (collection.coverUris.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(28.dp),
                                        tonalElevation = 4.dp,
                                        shadowElevation = 10.dp,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.size(224.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            verticalArrangement = Arrangement.spacedBy(Dimens.Space2)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)
                                            ) {
                                                MixQuadrantImage(
                                                    uri = collection.coverUris.getOrNull(0),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                )
                                                MixQuadrantImage(
                                                    uri = collection.coverUris.getOrNull(1),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                )
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)
                                            ) {
                                                MixQuadrantImage(
                                                    uri = collection.coverUris.getOrNull(2),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                )
                                                MixQuadrantImage(
                                                    uri = collection.coverUris.getOrNull(3),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(Dimens.Space20))
                                }

                                Text(
                                    text = collection.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = onSurfaceColor,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = Dimens.Space8)
                                )
                                Spacer(modifier = Modifier.height(Dimens.Space4))
                                Text(
                                    text = collection.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = onSurfaceVariantColor,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(Dimens.Space20))

                                LibraryCoupledActionButtons(
                                    primaryLabel = stringResource(R.string.play_all_action),
                                    primaryIcon = Icons.Rounded.PlayArrow,
                                    onPrimaryClick = { onPlaySongs(displayedSongs, 0) },
                                    secondaryLabel = stringResource(R.string.shuffle_action),
                                    secondaryIcon = Icons.Rounded.Shuffle,
                                    onSecondaryClick = { onPlaySongs(displayedSongs.shuffled(), 0) },
                                    enabled = displayedSongs.isNotEmpty()
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(Dimens.Space12))
                    }

                    item(key = "panel_start") {
                        TapLock(locked = isSelectionMode) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = Dimens.Space20,
                                        end = Dimens.Space16,
                                        top = Dimens.Space16,
                                        bottom = Dimens.Space8
                                    )
                            ) {
                                Text(
                                    text = stringResource(R.string.tab_songs),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = onSurfaceColor,
                                    modifier = Modifier.weight(1f)
                                )

                                if (onClearHistory != null && collection.songs.isNotEmpty()) {
                                    Surface(
                                        onClick = { showClearConfirm = true },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.error,
                                        tonalElevation = Dimens.Space1,
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteSweep,
                                                contentDescription = stringResource(R.string.search_history_clear),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                if (isLastAdded) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = onSurfaceColor,
                                        modifier = Modifier.height(42.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = {
                                                    isSearchOpen = !isSearchOpen
                                                    if (!isSearchOpen) searchQuery = ""
                                                },
                                                modifier = Modifier.size(42.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isSearchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                                                    contentDescription = stringResource(R.string.nav_search),
                                                    tint = onSurfaceColor
                                                )
                                            }
                                            VerticalDivider(
                                                modifier = Modifier.height(22.dp),
                                                color = MaterialTheme.colorScheme.outlineVariant
                                            )
                                            IconButton(
                                                onClick = { showFilterSheet = true },
                                                modifier = Modifier.size(42.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.FilterList,
                                                    contentDescription = stringResource(R.string.last_added_filter_desc),
                                                    tint = onSurfaceColor
                                                )
                                            }
                                        }
                                    }
                                }
                        }
                        }
                    }

                    if (isSearchOpen) {
                        item(key = "collection_search") {
                            TapLock(locked = isSelectionMode) {
                                CollectionSearchField(query = searchQuery, onQueryChange = { searchQuery = it })
                            }
                        }
                    }

                    if (displayedSongs.isEmpty()) {
                        item(key = "filtered_empty") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = Dimens.Space32, horizontal = Dimens.Space20)
                            ) {
                                Text(
                                    text = stringResource(R.string.home_no_tracks),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = onSurfaceVariantColor,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            displayedSongs,
                            key = { idx, s -> "${collection.title}_${selectedFilter.name}_${idx}_${s.id}" }
                        ) { index, song ->
                            val pos = when {
                                displayedSongs.size == 1 -> GroupPosition.SINGLE
                                index == 0 -> GroupPosition.TOP
                                index == displayedSongs.lastIndex -> GroupPosition.BOTTOM
                                else -> GroupPosition.MIDDLE
                            }
                            SongPreferenceCard(
                                song = song,
                                position = pos,
                                isCurrent = song.id == currentSongId,
                                isPlaying = isPlaying,
                                isSelectionMode = isSelectionMode,
                                isSelected = song.id in selectedSongIds,
                                isFavorite = song.id in favoriteSongIds,
                                onToggleFavorite = onToggleFavoriteSong?.let { toggle -> { toggle(song) } },
                                onTogglePlayPause = onTogglePlayPause,
                                onPlayNext = { onPlayNext(listOf(song)) },
                                onAddToQueue = { onAddToQueue(listOf(song)) },
                                onAddToPlaylist = { targetSongsForPlaylist = listOf(song) },
                                onDeleteFromDevice = { targetSongsToDelete = listOf(song) },
                                detailOnClick = true,
                                onSelect = { selectedSongIds.add(song.id) },
                                onClick = {
                                    if (isSelectionMode) {
                                        if (song.id in selectedSongIds) selectedSongIds.remove(song.id)
                                        else selectedSongIds.add(song.id)
                                    } else {
                                        onPlaySongs(displayedSongs, index)
                                    }
                                }
                            )
                        }
                    }
                }

                PillScrollbar(
                    listState = listState,
                    itemLabels = scrollbarLabels,
                    hasMiniPlayer = hasMiniPlayer,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .statusBarsPadding()
                        .padding(top = 60.dp)
                )
            }
        }

        DetailTopBar(
            title = collection.title,
            subtitle = stringResource(R.string.songs_count_format, displayedSongs.size),
            alpha = topBarAlpha,
            locked = isSelectionMode,
            navigation = {
                DetailBarButton(
                    Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back_desc), topBarAlpha,
                    onClick = onBack
                )
            }
        )

        AnimatedVisibility(
            visible = isSelectionMode,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = ExitTransition.None,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (hasMiniPlayer) 86.dp else 0.dp)
        ) {
            val selectedSongs = displayedSongs.filter { it.id in selectedSongIds }
            val allSelectedFavorite = selectedSongs.isNotEmpty() && selectedSongs.all { it.id in favoriteSongIds }
            SelectionActionPillBar(
                selectedCount = selectedSongs.size,
                totalCount = displayedSongs.size,
                onSelectAll = {
                    selectedSongIds.clear()
                    selectedSongIds.addAll(displayedSongs.map { it.id }.distinct())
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
                onAddToPlaylist = { targetSongsForPlaylist = selectedSongs },
                onFavorite = onToggleFavoriteSong?.let { toggle ->
                    {
                        selectedSongs
                            .distinctBy { it.id }
                            .filter { allSelectedFavorite || it.id !in favoriteSongIds }
                            .forEach(toggle)
                        selectedSongIds.clear()
                    }
                },
                favoriteLabel = if (allSelectedFavorite) {
                    stringResource(R.string.remove_from_favorites_action)
                } else {
                    stringResource(R.string.add_to_favorites_action)
                },
                onDelete = { targetSongsToDelete = selectedSongs }
            )
        }
    }

    if (showClearConfirm) {
        ExpressiveConfirmDeleteSheet(
            title = stringResource(R.string.history_clear_title),
            message = stringResource(R.string.history_clear_message),
            confirmLabel = stringResource(R.string.search_history_clear),
            icon = Icons.Rounded.DeleteSweep,
            onDismiss = { showClearConfirm = false },
            onConfirm = {
                showClearConfirm = false
                onClearHistory?.invoke()
            }
        )
    }

    if (showFilterSheet) {
        ExpressiveActionBottomSheet(
            title = stringResource(R.string.last_added_filter_desc),
            actions = LastAddedFilter.entries.map { option ->
                SheetMenuAction(
                    label = stringResource(option.labelRes),
                    icon = if (option == LastAddedFilter.ALL_TIME) Icons.Rounded.AllInclusive else Icons.Rounded.DateRange,
                    isSelected = option == selectedFilter,
                    onClick = { selectedFilter = option }
                )
            },
            onDismiss = { showFilterSheet = false }
        )
    }

    SongActionDialogs(
        songsForPlaylist = targetSongsForPlaylist,
        songsToDelete = targetSongsToDelete,
        playlists = playlists,
        allSongsMap = allSongsMap,
        onDismissPlaylist = { targetSongsForPlaylist = null },
        onDismissDelete = { targetSongsToDelete = null },
        onAddToPlaylist = onAddToPlaylist,
        onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
        onFinished = { selectedSongIds.clear() },
        onDeleteSongsFromDevice = onDeleteSongsFromDevice
    )
}
