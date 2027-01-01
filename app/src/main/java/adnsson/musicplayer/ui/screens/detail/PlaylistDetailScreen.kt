package adnsson.musicplayer.ui.screens.detail

import adnsson.musicplayer.ui.components.feedback.TapLock
import adnsson.musicplayer.R
import adnsson.musicplayer.data.playlist.copyCoverToInternalStorage
import adnsson.musicplayer.data.playlist.deleteLocalPlaylistCover
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.buttons.LibraryCoupledActionButtons
import adnsson.musicplayer.ui.components.buttons.PlayShuffleResumeButtons
import adnsson.musicplayer.ui.components.detail.DetailBackdrop
import adnsson.musicplayer.ui.components.detail.DetailHeroColumn
import adnsson.musicplayer.ui.components.detail.PlaylistCover
import adnsson.musicplayer.ui.components.detail.PlaylistNameField
import adnsson.musicplayer.ui.components.detail.PlaylistSongsHeader
import adnsson.musicplayer.ui.components.detail.PlaylistTopBar
import adnsson.musicplayer.ui.components.detail.PlaylistTrackItem
import adnsson.musicplayer.ui.components.detail.ReorderAutoScroll
import adnsson.musicplayer.ui.components.detail.ReorderDragState
import adnsson.musicplayer.ui.components.detail.playlistRows
import adnsson.musicplayer.ui.components.detail.rememberDetailCollapse
import adnsson.musicplayer.ui.components.library.SelectionMenuAction
import adnsson.musicplayer.ui.components.library.SelectionMenuPopup
import adnsson.musicplayer.ui.components.library.SelectionReveal
import adnsson.musicplayer.ui.components.player.MiniPlayerBar
import adnsson.musicplayer.ui.components.scroll.PillScrollbar
import adnsson.musicplayer.ui.components.scroll.SongsFloatingActionPill
import adnsson.musicplayer.ui.components.scroll.scrollableRoundedPanel
import adnsson.musicplayer.ui.components.sheet.PlaylistOptionsSheet
import adnsson.musicplayer.ui.dialogs.AddSongsBrowserDialog
import adnsson.musicplayer.ui.dialogs.ExpressiveConfirmDeleteSheet
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.formatDuration
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PlaylistDetailScreen(
    playlist: PlaylistEntity,
    allSongs: List<Song>,
    allSongsMap: Map<Long, Song>,
    currentSongId: Long?,
    onBack: () -> Unit,
    onPlayFromStart: () -> Unit,
    onShufflePlay: () -> Unit,
    onResumePlaylist: () -> Unit,
    onExportM3u8: () -> Unit,
    onAddSongsToPlaylist: (List<Long>) -> Unit,
    onReorderTracks: (List<Long>) -> Unit,
    onShuffleUpcoming: () -> Boolean,
    onRemoveSongsFromPlaylist: (List<Long>) -> Unit,
    onPlaySpecificSong: (List<Song>, Int) -> Unit,
    playlists: List<PlaylistEntity> = emptyList(),
    onPlayNext: (List<Song>) -> Unit = {},
    onAddToQueue: (List<Song>) -> Unit = {},
    onAddToPlaylist: (Long, List<Song>) -> Unit = { _, _ -> },
    onCreatePlaylistAndAdd: (String, List<Song>) -> Unit = { _, _ -> },
    isPinnedToHome: Boolean = false,
    onTogglePinPlaylistToHome: (() -> Unit)? = null,
    onEditPlaylist: ((String, String?) -> Unit)? = null,
    pinnedSongIds: Set<Long> = emptySet(),
    onPinSongsToHome: ((List<Song>) -> Unit)? = null,
    isPlaying: Boolean = true,
    hasMiniPlayer: Boolean = false,
    onTogglePlayPause: () -> Unit = {},
    onPrev: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onExpandNowPlaying: () -> Unit = {},
    onDismissMiniPlayer: () -> Unit = {},
    swipeTrackChangeEnabled: Boolean = true,
    onDeletePlaylist: () -> Unit = {}
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
    val editScope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val nameFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val drag = remember { ReorderDragState(listState) }

    val playlistSongs = remember(playlist.trackIds, allSongsMap) {
        playlist.trackIds.mapNotNull { allSongsMap[it] }
    }
    val currentSong = remember(currentSongId, allSongsMap) {
        currentSongId?.let { allSongsMap[it] }
    }
    val totalDurationMs = remember(playlistSongs) { playlistSongs.sumOf { it.durationMs } }
    val customCoverUri = remember(playlist.coverUri) {
        playlist.coverUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
    }
    val defaultSongCoverUri = playlistSongs.firstOrNull()?.albumArtUri

    var isEditMode by remember { mutableStateOf(false) }
    var editNameValue by remember(playlist.id) {
        mutableStateOf(
            TextFieldValue(
                text = playlist.name,
                selection = TextRange(playlist.name.length)
            )
        )
    }
    var editCustomCoverUri by remember(playlist.id, customCoverUri) {
        mutableStateOf(customCoverUri)
    }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            editCustomCoverUri = uri
        }
    }

    val coverUri = if (isEditMode) {
        editCustomCoverUri ?: defaultSongCoverUri
    } else {
        customCoverUri ?: defaultSongCoverUri
    }

    val savedRows = remember(playlistSongs) { playlistRows(playlistSongs) }
    val rows = drag.pendingRows ?: savedRows
    ReorderAutoScroll(
        drag = drag,
        edgePx = with(density) { 96.dp.toPx() },
        maxStepPx = with(density) { 14.dp.toPx() }
    )

    val scrollbarLabels = remember(playlist.name, playlistSongs) {
        buildList {
            add(playlist.name)
            add(playlist.name)
            playlistSongs.forEach { add(it.title) }
        }
    }

    val collapse = rememberDetailCollapse(listState)
    val collapseFraction by collapse.fraction
    val topBarAlpha by collapse.topBarAlpha

    var showAddSongsDialog by remember { mutableStateOf(false) }
    var showDeletePlaylistConfirm by remember { mutableStateOf(false) }
    var showRemoveSongsConfirm by remember { mutableStateOf(false) }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var isReorderLocked by remember { mutableStateOf(true) }

    val cancelInlineEdit: () -> Unit = {
        keyboardController?.hide()
        editNameValue = TextFieldValue(
            text = playlist.name,
            selection = TextRange(playlist.name.length)
        )
        editCustomCoverUri = customCoverUri
        isEditMode = false
        isReorderLocked = true
        drag.reset()
    }

    val startInlineEdit: () -> Unit = {
        editNameValue = TextFieldValue(
            text = playlist.name,
            selection = TextRange(playlist.name.length)
        )
        editCustomCoverUri = customCoverUri
        isEditMode = true
        isReorderLocked = false
        drag.reset()
    }

    val commitInlineEdit: () -> Unit = {
        val trimmedName = editNameValue.text.trim()
        if (trimmedName.isNotEmpty()) {
            keyboardController?.hide()
            val pendingCover = editCustomCoverUri
            isEditMode = false
            isReorderLocked = true
            drag.reset()

            if (onEditPlaylist != null) {
                editScope.launch {
                    val savedCoverString = when {
                        pendingCover == null -> {
                            deleteLocalPlaylistCover(playlist.coverUri)
                            null
                        }
                        pendingCover == customCoverUri -> playlist.coverUri
                        else -> {
                            val copied = copyCoverToInternalStorage(context, pendingCover, playlist.id)
                            if (copied != null) {
                                deleteLocalPlaylistCover(playlist.coverUri)
                                copied
                            } else {
                                playlist.coverUri
                            }
                        }
                    }
                    onEditPlaylist(trimmedName, savedCoverString)
                }
            }
        }
    }

    LaunchedEffect(isEditMode) {
        if (isEditMode) {
            listState.animateScrollToItem(0)
            delay(80L)
            runCatching { nameFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    BackHandler(enabled = isEditMode || !isReorderLocked) {
        if (isEditMode) {
            cancelInlineEdit()
        } else {
            isReorderLocked = true
            drag.reset()
        }
    }

    val dismissThresholdPx = with(density) { 120.dp.toPx() }
    val swipeHintAnim = remember { Animatable(0f) }

    LaunchedEffect(isReorderLocked, playlistSongs.size) {
        if (!isReorderLocked && playlistSongs.isNotEmpty()) {
            delay(260L)
            swipeHintAnim.animateTo(56f, tween(340, easing = FastOutSlowInEasing))
            swipeHintAnim.animateTo(-56f, tween(420, easing = FastOutSlowInEasing))
            swipeHintAnim.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 300f))
        } else {
            swipeHintAnim.snapTo(0f)
        }
    }

    val selectedSongIds = remember { mutableStateListOf<Long>() }
    var isSelectRequested by remember { mutableStateOf(false) }
    val isSelectionMode = isSelectRequested || selectedSongIds.isNotEmpty()
    val exitSelection: () -> Unit = {
        isSelectRequested = false
        selectedSongIds.clear()
    }
    BackHandler(enabled = isSelectionMode) { exitSelection() }

    val currentTrackIds by rememberUpdatedState(playlist.trackIds)
    val currentRows by rememberUpdatedState(rows)

    LaunchedEffect(playlistSongs) {
        if (drag.draggingKey == null) drag.reset()
    }

    fun saveOrder() {
        val reordered = drag.finish() ?: return
        // Lagu yang tidak ada di library tetap di posisinya.
        val visible = reordered.mapTo(ArrayDeque()) { it.song.id }
        val known = reordered.mapTo(HashSet()) { it.song.id }
        onReorderTracks(currentTrackIds.map { if (it in known) visible.removeFirst() else it })
    }

    val currentIndexInList = remember(playlistSongs, currentSongId) {
        val idx = if (currentSongId == null) -1 else playlistSongs.indexOfFirst { it.id == currentSongId }
        if (idx >= 0) idx + 2 else -1
    }
    val locateScope = rememberCoroutineScope()
    var highlightedSongId by remember { mutableStateOf<Long?>(null) }

    val showMiniPlayerBar = hasMiniPlayer && currentSong != null
    val fabBottomPadding by animateDpAsState(
        targetValue = if (showMiniPlayerBar) 96.dp else Dimens.Space20,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "playlist_fab_bottom"
    )

    val selectedSongs = remember(rows, selectedSongIds.size) {
        rows.map { it.song }.filter { it.id in selectedSongIds }.distinctBy { it.id }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceColor)
    ) {
        DetailBackdrop(coverUri) { collapseFraction }

        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 64.dp, bottom = 160.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .scrollableRoundedPanel(listState)
            ) {
                item(key = "hero") {
                    TapLock(locked = isSelectionMode) {
                        DetailHeroColumn(collapseFraction) {
                            PlaylistCover(
                                coverUri = coverUri,
                                name = playlist.name,
                                isEditMode = isEditMode,
                                hasCustomCover = editCustomCoverUri != null,
                                onPickCover = {
                                    coverPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onRemoveCover = { editCustomCoverUri = null }
                            )

                            Spacer(modifier = Modifier.height(Dimens.Space20))

                            PlaylistNameField(
                                isEditMode = isEditMode,
                                name = playlist.name,
                                value = editNameValue,
                                onValueChange = { editNameValue = it },
                                focusRequester = nameFocusRequester,
                                onDone = commitInlineEdit
                            )

                            Spacer(modifier = Modifier.height(Dimens.Space4))
                            Text(
                                text = stringResource(R.string.playlist_songs_duration_format, playlistSongs.size, formatDuration(totalDurationMs)),
                                style = MaterialTheme.typography.bodySmall,
                                color = onSurfaceVariantColor,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(Dimens.Space20))

                            val hasResume = playlist.hasStarted && playlist.currentTrackId != null
                            if (!hasResume) {
                                LibraryCoupledActionButtons(
                                    primaryLabel = stringResource(R.string.play_action),
                                    primaryIcon = Icons.Rounded.PlayArrow,
                                    onPrimaryClick = onPlayFromStart,
                                    secondaryLabel = stringResource(R.string.shuffle_action),
                                    secondaryIcon = Icons.Rounded.Shuffle,
                                    onSecondaryClick = onShufflePlay,
                                    enabled = playlistSongs.isNotEmpty()
                                )
                            } else {
                                PlayShuffleResumeButtons(
                                    enabled = playlistSongs.isNotEmpty(),
                                    onPlay = onPlayFromStart,
                                    onShuffle = onShufflePlay,
                                    onResume = onResumePlaylist
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(Dimens.Space12))
                }

                item(key = "panel_start") {
                    TapLock(locked = isSelectionMode) {
                        PlaylistSongsHeader(
                            isReorderLocked = isReorderLocked,
                            onAddSongs = { showAddSongsDialog = true },
                            onShuffleOrder = {
                                val list = currentTrackIds
                                if (list.size > 1 && !onShuffleUpcoming()) {
                                    var shuffled = list.shuffled()
                                    while (shuffled == list) {
                                        shuffled = list.shuffled()
                                    }
                                    onReorderTracks(shuffled)
                                }
                            },
                            onSelect = {
                                isReorderLocked = true
                                drag.reset()
                                isSelectRequested = true
                            },
                            onToggleLock = {
                                exitSelection()
                                isReorderLocked = !isReorderLocked
                                drag.reset()
                            }
                        )
                    }
                }

                itemsIndexed(rows, key = { _, row -> row.key }) { index, row ->
                    val song = row.song
                    PlaylistTrackItem(
                        song = song,
                        rowKey = row.key,
                        index = index,
                        total = rows.size,
                        drag = drag,
                        isReorderLocked = isReorderLocked,
                        demoHintPx = if (index == 0 && !isReorderLocked) swipeHintAnim.value else 0f,
                        dismissThresholdPx = dismissThresholdPx,
                        isCurrent = song.id == currentSongId,
                        isPlaying = isPlaying,
                        isHighlighted = highlightedSongId == song.id,
                        isPinned = song.id in pinnedSongIds,
                        onDragStart = {
                            isReorderLocked = false
                            drag.start(currentRows, row.key)
                        },
                        onDragEnd = { saveOrder() },
                        onUnlockReorder = {
                            isReorderLocked = false
                            drag.reset()
                        },
                        isSelectionMode = isSelectionMode,
                        isSelected = song.id in selectedSongIds,
                        onToggleSelected = {
                            if (!selectedSongIds.remove(song.id)) selectedSongIds.add(song.id)
                        },
                        modifier = if (drag.draggingKey != null && drag.draggingKey != row.key) {
                            Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                        } else {
                            Modifier
                        },
                        onRemove = { onRemoveSongsFromPlaylist(listOf(song.id)) },
                        onTogglePlayPause = onTogglePlayPause,
                        onClick = { onPlaySpecificSong(rows.map { it.song }, index) }
                    )
                }
            }

            PillScrollbar(
                listState = listState,
                itemLabels = scrollbarLabels,
                hasMiniPlayer = showMiniPlayerBar,
                bottomPadding = fabBottomPadding,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .statusBarsPadding()
                    .padding(top = 60.dp)
            )

            SongsFloatingActionPill(
                listState = listState,
                currentSongIndexInList = currentIndexInList,
                visible = isReorderLocked && !isSelectionMode,
                onScrollToTop = {
                    locateScope.launch { listState.animateScrollToItem(0) }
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

            if (showMiniPlayerBar && !isSelectionMode) {
                val activeList = playlistSongs.ifEmpty { allSongs }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                ) {
                    MiniPlayerBar(
                        song = currentSong,
                        isDismissed = false,
                        isPlaying = isPlaying,
                        onPrev = {
                            if (onPrev != null) {
                                onPrev()
                            } else if (activeList.isNotEmpty()) {
                                val idx = activeList.indexOfFirst { it.id == currentSong.id }
                                val prevIdx = if (idx > 0) idx - 1 else activeList.lastIndex
                                onPlaySpecificSong(activeList, prevIdx)
                            }
                        },
                        onPlayPause = onTogglePlayPause,
                        onNext = {
                            if (onNext != null) {
                                onNext()
                            } else if (activeList.isNotEmpty()) {
                                val idx = activeList.indexOfFirst { it.id == currentSong.id }
                                val nextIdx = if (idx in 0 until activeList.lastIndex) idx + 1 else 0
                                onPlaySpecificSong(activeList, nextIdx)
                            }
                        },
                        onExpandNowPlaying = onExpandNowPlaying,
                        onDismiss = onDismissMiniPlayer,
                        isFullRounded = true,
                        swipeTrackChangeEnabled = swipeTrackChangeEnabled
                    )
                }
            }
        }

        SelectionReveal(
            visible = isSelectionMode,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (showMiniPlayerBar) 86.dp else 0.dp)
        ) {
            val distinctIds = rows.map { it.song.id }.distinct()
            SelectionMenuPopup(
                selectedCount = selectedSongs.size,
                totalCount = distinctIds.size,
                onSelectAll = {
                    selectedSongIds.clear()
                    selectedSongIds.addAll(distinctIds)
                },
                onDeselectAll = { selectedSongIds.clear() },
                onClearSelection = exitSelection,
                modifier = Modifier.padding(horizontal = Dimens.Space16),
                actions = listOf(
                    SelectionMenuAction(
                        icon = Icons.Rounded.DeleteForever,
                        label = stringResource(R.string.remove_from_playlist_action),
                        isDestructive = true,
                        onClick = {
                            if (selectedSongs.isNotEmpty()) {
                                showRemoveSongsConfirm = true
                            }
                        }
                    )
                )
            )
        }

        PlaylistTopBar(
            title = playlist.name,
            subtitle = stringResource(R.string.playlist_songs_duration_format, playlistSongs.size, formatDuration(totalDurationMs)),
            topBarAlpha = topBarAlpha,
            isEditMode = isEditMode,
            canSave = editNameValue.text.trim().isNotEmpty(),
            onCancel = cancelInlineEdit,
            onSave = commitInlineEdit,
            onBack = {
                if (!isReorderLocked) {
                    isReorderLocked = true
                    drag.reset()
                } else {
                    onBack()
                }
            },
            onMenu = { showOptionsSheet = true },
            locked = isSelectionMode
        )
    }

    if (showOptionsSheet) {
        PlaylistOptionsSheet(
            title = playlist.name,
            isPinnedToHome = isPinnedToHome,
            onEdit = if (onEditPlaylist != null) startInlineEdit else null,
            onTogglePin = onTogglePinPlaylistToHome,
            onExport = onExportM3u8,
            onDelete = { showDeletePlaylistConfirm = true },
            onDismiss = { showOptionsSheet = false }
        )
    }

    if (showDeletePlaylistConfirm) {
        ExpressiveConfirmDeleteSheet(
            title = stringResource(R.string.delete_playlist_dialog_title),
            message = stringResource(R.string.delete_playlist_single_message, playlist.name),
            onDismiss = { showDeletePlaylistConfirm = false },
            onConfirm = {
                showDeletePlaylistConfirm = false
                editScope.launch {
                    deleteLocalPlaylistCover(playlist.coverUri)
                    onDeletePlaylist()
                }
            }
        )
    }

    if (showRemoveSongsConfirm) {
        ExpressiveConfirmDeleteSheet(
            title = stringResource(R.string.remove_from_playlist_dialog_title),
            message = stringResource(
                R.string.remove_from_playlist_dialog_message,
                selectedSongs.size
            ),
            confirmLabel = stringResource(R.string.btn_remove),
            icon = Icons.Rounded.DeleteOutline,
            onDismiss = { showRemoveSongsConfirm = false },
            onConfirm = {
                onRemoveSongsFromPlaylist(selectedSongs.map { it.id })
                showRemoveSongsConfirm = false
                exitSelection()
            }
        )
    }

    if (showAddSongsDialog) {
        AddSongsBrowserDialog(
            playlistName = playlist.name,
            existingTrackIds = playlist.trackIds.toSet(),
            allSongs = allSongs,
            onDismiss = { showAddSongsDialog = false },
            onConfirmAdd = { chosenIds ->
                onAddSongsToPlaylist(chosenIds)
                showAddSongsDialog = false
            }
        )
    }
}
