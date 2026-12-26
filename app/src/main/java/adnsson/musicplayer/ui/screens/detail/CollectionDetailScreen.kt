package adnsson.musicplayer.ui.screens.detail

import adnsson.musicplayer.util.albumSortComparator
import adnsson.musicplayer.ui.components.feedback.TapLock
import adnsson.musicplayer.R
import adnsson.musicplayer.data.prefs.rememberPersistedBoolean
import adnsson.musicplayer.data.prefs.rememberPersistedEnum
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.model.SongSortOption
import adnsson.musicplayer.ui.components.artwork.LocalBlurEnabled
import adnsson.musicplayer.ui.components.buttons.LibraryCoupledActionButtons
import adnsson.musicplayer.ui.components.buttons.SpinningIconButton
import adnsson.musicplayer.ui.components.detail.DetailBackdrop
import adnsson.musicplayer.ui.components.detail.DetailBarButton
import adnsson.musicplayer.ui.components.detail.DetailHeroColumn
import adnsson.musicplayer.ui.components.detail.DetailTopBar
import adnsson.musicplayer.ui.components.detail.SongActionDialogs
import adnsson.musicplayer.ui.components.detail.rememberDetailCollapse
import adnsson.musicplayer.ui.components.library.SelectionActionPillBar
import adnsson.musicplayer.ui.components.library.SongPreferenceCard
import adnsson.musicplayer.ui.components.scroll.PillScrollbar
import adnsson.musicplayer.ui.components.scroll.scrollableRoundedPanel
import adnsson.musicplayer.ui.components.sheet.ExpressiveActionBottomSheet
import adnsson.musicplayer.ui.components.sheet.ExpressiveSortBottomSheet
import adnsson.musicplayer.ui.components.sheet.SheetMenuAction
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.AlbumTrackOrderComparator
import adnsson.musicplayer.util.GroupPosition
import adnsson.musicplayer.util.NaturalTitleComparator
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Daftar kecil diurutkan langsung agar tidak berkedip; daftar besar diurutkan di thread latar. */
private const val SYNC_SORT_LIMIT = 300

private fun sortSongsForDetail(
    songs: List<Song>,
    option: SongSortOption,
    ascending: Boolean,
    useAlbumTrackOrder: Boolean
): List<Song> {
    return when (option) {
        SongSortOption.TITLE -> {
            val byTitle = Comparator<Song> { x, y -> NaturalTitleComparator.compare(x.title, y.title) }
            songs.sortedWith(byTitle).let { if (ascending) it else it.reversed() }
        }
        SongSortOption.ALBUM -> if (useAlbumTrackOrder) {
            songs.sortedWith(AlbumTrackOrderComparator).let { if (ascending) it else it.reversed() }
        } else {
            songs.sortedWith(albumSortComparator(ascending))
        }
        SongSortOption.DURATION -> {
            val byDuration = songs.sortedBy { it.durationMs }
            if (ascending) byDuration else byDuration.reversed()
        }
        SongSortOption.DATE_ADDED -> {
            val byDate = songs.sortedBy { it.dateAddedSeconds }
            if (ascending) byDate else byDate.reversed()
        }
    }
}

@Composable
fun CollectionDetailScreen(
    title: String,
    backgroundCoverUri: Uri?,
    songs: List<Song>,
    playlists: List<PlaylistEntity>,
    allSongsMap: Map<Long, Song> = emptyMap(),
    currentSongId: Long?,
    onTogglePlayPause: (() -> Unit)? = null,
    defaultSort: SongSortOption,
    useAlbumTrackOrder: Boolean,
    showTrackNumbers: Boolean,
    bottomListPadding: Dp = 160.dp,
    isPlaying: Boolean = true,
    hasMiniPlayer: Boolean = false,
    isPinnedToHome: Boolean = false,
    onTogglePinToHome: (() -> Unit)? = null,
    favoriteSongIds: Set<Long> = emptySet(),
    onToggleFavoriteSongs: ((List<Song>) -> Unit)? = null,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onShuffleSongs: (List<Song>) -> Unit,
    onPlayNext: (List<Song>) -> Unit,
    onAddToQueue: (List<Song>) -> Unit,
    onAddToPlaylist: (Long, List<Song>) -> Unit,
    onCreatePlaylistAndAdd: (String, List<Song>) -> Unit = { _, _ -> },
    onDeleteSongsFromDevice: (List<Song>) -> Unit,
    onEditMetadata: (() -> Unit)? = null,
    heroArtwork: @Composable BoxScope.() -> Unit,
    heroSubtitles: @Composable ColumnScope.() -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val isDarkSurface = surfaceColor.luminance() < 0.5f
    val blurEnabled = LocalBlurEnabled.current

    var songSort by rememberPersistedEnum(
        "collection_detail_sort_${defaultSort.name}", defaultSort, SongSortOption.entries.toTypedArray()
    )
    var songSortAscending by rememberPersistedBoolean("collection_detail_sort_${defaultSort.name}_asc", true)
    var showSongSortSheet by remember { mutableStateOf(false) }
    var showOptionsSheet by remember { mutableStateOf(false) }

    var targetSongsForPlaylist by remember { mutableStateOf<List<Song>?>(null) }
    var targetSongsToDelete by remember { mutableStateOf<List<Song>?>(null) }

    val selectedSongIds = remember { mutableStateListOf<Long>() }
    val isSelectionMode = selectedSongIds.isNotEmpty()
    val listState = rememberLazyListState()

    val collapse = rememberDetailCollapse(listState)
    val collapseFraction by collapse.fraction
    val topBarAlpha by collapse.topBarAlpha

    BackHandler(enabled = isSelectionMode) {
        selectedSongIds.clear()
    }

    val displayedSongs by produceState(
        initialValue = if (songs.size <= SYNC_SORT_LIMIT) {
            sortSongsForDetail(songs, songSort, songSortAscending, useAlbumTrackOrder)
        } else {
            songs
        },
        songs, songSort, songSortAscending, useAlbumTrackOrder
    ) {
        value = withContext(Dispatchers.Default) {
            sortSongsForDetail(songs, songSort, songSortAscending, useAlbumTrackOrder)
        }
    }

    val scrollbarLabels = remember(title, displayedSongs, songSort, useAlbumTrackOrder) {
        buildList {
            add(title)
            add(title)
            displayedSongs.forEach { song ->
                val label = when (songSort) {
                    SongSortOption.ALBUM -> if (useAlbumTrackOrder) song.title else song.album
                    else -> song.title
                }
                add(label)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceColor)
    ) {
        DetailBackdrop(backgroundCoverUri) { collapseFraction }

        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    top = 64.dp,
                    bottom = bottomListPadding
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .scrollableRoundedPanel(listState)
            ) {
                item(key = "hero") {
                    TapLock(locked = isSelectionMode) {
                        DetailHeroColumn(collapseFraction) {
                            Surface(
                                shape = RoundedCornerShape(28.dp),
                                tonalElevation = 4.dp,
                                shadowElevation = 10.dp,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.size(224.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize(),
                                    content = heroArtwork
                                )
                            }

                            Spacer(modifier = Modifier.height(Dimens.Space20))

                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = onSurfaceColor,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = Dimens.Space8)
                            )

                            heroSubtitles()

                            Spacer(modifier = Modifier.height(Dimens.Space20))

                            LibraryCoupledActionButtons(
                                primaryLabel = stringResource(R.string.play_all_action),
                                primaryIcon = Icons.Rounded.PlayArrow,
                                onPrimaryClick = { onPlaySongs(displayedSongs, 0) },
                                secondaryLabel = stringResource(R.string.shuffle_action),
                                secondaryIcon = Icons.Rounded.Shuffle,
                                onSecondaryClick = { onShuffleSongs(displayedSongs) },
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
                            if (!isSelectionMode) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    tonalElevation = Dimens.Space1,
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        SpinningIconButton(
                                            icon = Icons.AutoMirrored.Rounded.Sort,
                                            contentDescription = stringResource(R.string.sort_action),
                                            onClick = { showSongSortSheet = true },
                                            tint = onSurfaceColor,
                                            iconSize = Dimens.Space20
                                        )
                                    }
                                }
                            }
                    }
                    }
                }

                itemsIndexed(
                    displayedSongs,
                    key = { _, s -> "${songSort.name}_${songSortAscending}_${s.id}" }
                ) { index, song ->
                    val pos = when {
                        displayedSongs.size == 1 -> GroupPosition.SINGLE
                        index == 0 -> GroupPosition.TOP
                        index == displayedSongs.lastIndex -> GroupPosition.BOTTOM
                        else -> GroupPosition.MIDDLE
                    }
                    val isSelected = selectedSongIds.contains(song.id)
                    val trackNum = if (showTrackNumbers) {
                        if (songSort == SongSortOption.ALBUM) {
                            song.trackNumber.takeIf { it > 0 } ?: (index + 1)
                        } else {
                            index + 1
                        }
                    } else {
                        null
                    }
                    SongPreferenceCard(
                        song = song,
                        position = pos,
                        trackNumber = trackNum,
                        isCurrent = song.id == currentSongId,
                        isPlaying = isPlaying,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected,
                        isFavorite = favoriteSongIds.contains(song.id),
                        onPlayNext = { onPlayNext(listOf(song)) },
                        onAddToQueue = { onAddToQueue(listOf(song)) },
                        onAddToPlaylist = { targetSongsForPlaylist = listOf(song) },
                        onToggleFavorite = onToggleFavoriteSongs?.let { toggle -> { toggle(listOf(song)) } },
                        onDeleteFromDevice = { targetSongsToDelete = listOf(song) },
                        detailOnClick = true,
                        onTogglePlayPause = onTogglePlayPause,
                        onSelect = { selectedSongIds.add(song.id) },
                        onClick = {
                            if (isSelectionMode) {
                                if (isSelected) selectedSongIds.remove(song.id)
                                else selectedSongIds.add(song.id)
                            } else {
                                onPlaySongs(displayedSongs, index)
                            }
                        }
                    )
                }
            }

            PillScrollbar(
                listState = listState,
                itemLabels = scrollbarLabels,
                hasMiniPlayer = hasMiniPlayer,
                bottomPadding = if (hasMiniPlayer) 96.dp else Dimens.Space20,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .statusBarsPadding()
                    .padding(top = 60.dp)
            )
        }

        DetailTopBar(
            title = title,
            subtitle = stringResource(R.string.songs_count_format, displayedSongs.size),
            alpha = topBarAlpha,
            locked = isSelectionMode,
            navigation = {
                DetailBarButton(
                    Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back_desc), topBarAlpha,
                    onClick = onBack
                )
            },
            actions = {
                DetailBarButton(
                    Icons.Rounded.MoreVert, stringResource(R.string.more_options_desc), topBarAlpha
                ) { showOptionsSheet = true }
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
            val selectedSongs = displayedSongs.filter { selectedSongIds.contains(it.id) }
            val allSelectedFavorite = selectedSongs.isNotEmpty() && selectedSongs.all { favoriteSongIds.contains(it.id) }
            SelectionActionPillBar(
                selectedCount = selectedSongs.size,
                totalCount = displayedSongs.size,
                onSelectAll = {
                    selectedSongIds.clear()
                    selectedSongIds.addAll(displayedSongs.map { it.id })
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
                onFavorite = onToggleFavoriteSongs?.let { toggle ->
                    {
                        toggle(selectedSongs)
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

    if (showOptionsSheet) {
        val pinLabel = stringResource(
            if (isPinnedToHome) R.string.unpin_from_home_action
            else R.string.pin_to_home_action
        )
        val sheetActions = buildList {
            add(
                SheetMenuAction(
                    label = stringResource(R.string.play_next_action),
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    onClick = { onPlayNext(displayedSongs) }
                )
            )
            add(
                SheetMenuAction(
                    label = stringResource(R.string.add_to_queue_action),
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    onClick = { onAddToQueue(displayedSongs) }
                )
            )
            add(
                SheetMenuAction(
                    label = stringResource(R.string.add_to_playlist_action),
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    onClick = { targetSongsForPlaylist = displayedSongs }
                )
            )
            if (onEditMetadata != null) {
                add(
                    SheetMenuAction(
                        label = stringResource(R.string.tag_edit_action),
                        icon = Icons.Rounded.Edit,
                        onClick = onEditMetadata
                    )
                )
            }
            if (onTogglePinToHome != null) {
                add(
                    SheetMenuAction(
                        label = pinLabel,
                        icon = Icons.Rounded.PushPin,
                        onClick = onTogglePinToHome
                    )
                )
            }
            add(
                SheetMenuAction(
                    label = stringResource(R.string.delete_from_device_action),
                    icon = Icons.Rounded.DeleteForever,
                    isDestructive = true,
                    onClick = { targetSongsToDelete = displayedSongs }
                )
            )
        }
        ExpressiveActionBottomSheet(
            title = title,
            actions = sheetActions,
            onDismiss = { showOptionsSheet = false }
        )
    }

    if (showSongSortSheet) {
        val opts = listOf(
            SongSortOption.TITLE to stringResource(R.string.sort_title),
            SongSortOption.ALBUM to stringResource(R.string.sort_album),
            SongSortOption.DURATION to stringResource(R.string.sort_duration),
            SongSortOption.DATE_ADDED to stringResource(R.string.sort_date_added)
        )
        ExpressiveSortBottomSheet(
            sortOptions = opts,
            selectedSort = songSort,
            isSortAscending = songSortAscending,
            onToggleDirection = { songSortAscending = !songSortAscending },
            onSelectSort = { opt ->
                if (songSort == opt) {
                    songSortAscending = !songSortAscending
                } else {
                    songSort = opt
                    songSortAscending = opt != SongSortOption.DATE_ADDED
                }
                showSongSortSheet = false
            },
            onDismiss = { showSongSortSheet = false }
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
        onFinished = {
            selectedSongIds.clear()
        },
        onDeleteSongsFromDevice = onDeleteSongsFromDevice
    )
}
