package adnsson.musicplayer.ui.sheets

import adnsson.musicplayer.ui.components.library.LocalSelectionSheetHost
import androidx.activity.compose.BackHandler
import adnsson.musicplayer.ui.components.detail.PlaylistTrackItem
import adnsson.musicplayer.ui.components.detail.ReorderAutoScroll
import adnsson.musicplayer.ui.components.detail.ReorderDragState
import adnsson.musicplayer.ui.components.detail.playlistRows
import adnsson.musicplayer.ui.components.library.SelectionMenuAction
import adnsson.musicplayer.ui.components.library.SelectionMenuPopup
import adnsson.musicplayer.ui.components.library.SelectionReveal
import adnsson.musicplayer.ui.dialogs.ExpressiveConfirmDeleteSheet
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.EnterExitState
import adnsson.musicplayer.R
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.player.MiniPlayerBar
import adnsson.musicplayer.ui.components.buttons.MultiIconPillGroup
import adnsson.musicplayer.ui.components.buttons.PillIconAction
import adnsson.musicplayer.ui.components.scroll.PillScrollbar
import adnsson.musicplayer.ui.components.scroll.SongsFloatingActionPill
import adnsson.musicplayer.ui.dialogs.SaveQueueAsPlaylistSheet
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalAnimationApi::class)
@Composable
internal fun NowPlayingQueueSheet(
    visible: Boolean,
    currentSong: Song,
    isPlaying: Boolean,
    hasMiniPlayer: Boolean = true,
    swipeTrackChangeEnabled: Boolean = true,
    queue: List<Song>,
    repeatMode: Int,
    isQueueLocked: Boolean,
    onToggleQueueLock: () -> Unit,
    onPlayQueueItem: (Int) -> Unit,
    onPrev: () -> Unit = {},
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit = {},
    onDismissMiniPlayer: () -> Unit = {},
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onSaveQueueAsPlaylist: (String) -> Unit,
    onClearQueue: () -> Unit,
    onDismiss: () -> Unit,
    onCoverChange: (Boolean) -> Unit = {}
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = Modifier.zIndex(5f)
    ) {
        var showSaveDialog by remember { mutableStateOf(false) }
        var playlistName by remember { mutableStateOf("") }
        var showClearConfirm by remember { mutableStateOf(false) }
        var showRemoveConfirm by remember { mutableStateOf(false) }
        val sheetDragDismissY = remember { Animatable(0f) }
        var sheetHeightPx by remember { mutableFloatStateOf(1600f) }
        val dismissThresholdPx = with(LocalDensity.current) { 120.dp.toPx() }

        val queueListState = rememberLazyListState()
        val queueScope = rememberCoroutineScope()

        // Urutan hanya diubah lokal selama drag, lalu dikirim ke player saat jari diangkat.
        val drag = remember { ReorderDragState(queueListState) }
        val savedRows = remember(queue) { playlistRows(queue) }
        val rows = drag.pendingRows ?: savedRows
        val currentRows by rememberUpdatedState(rows)
        val currentSavedRows by rememberUpdatedState(savedRows)
        val locked by rememberUpdatedState(isQueueLocked)
        val toggleLock by rememberUpdatedState(onToggleQueueLock)
        val unlockQueue = { if (locked) toggleLock() }
        val lockQueue = { if (!locked) toggleLock() }
        LaunchedEffect(queue) {
            if (drag.draggingKey == null) drag.reset()
        }
        ReorderAutoScroll(
            drag = drag,
            edgePx = with(LocalDensity.current) { 96.dp.toPx() },
            maxStepPx = with(LocalDensity.current) { 14.dp.toPx() }
        )
        fun saveOrder() {
            val key = drag.draggingKey
            val reordered = drag.finish() ?: return
            val from = currentSavedRows.indexOfFirst { it.key == key }
            val to = reordered.indexOfFirst { it.key == key }
            if (from >= 0 && to >= 0 && from != to) onMoveQueueItem(from, to)
        }

        val selectedKeys = remember { mutableStateListOf<String>() }
        var isSelectRequested by remember { mutableStateOf(false) }
        val isSelectionMode = isSelectRequested || selectedKeys.isNotEmpty()
        val exitSelection: () -> Unit = {
            isSelectRequested = false
            selectedKeys.clear()
        }
        BackHandler(enabled = !isQueueLocked) { lockQueue() }
        BackHandler(enabled = isSelectionMode) { exitSelection() }
        var highlightedSongId by remember { mutableStateOf<Long?>(null) }
        val currentQueueIndex = remember(queue, currentSong.id) {
            queue.indexOfFirst { it.id == currentSong.id }
        }
        val scrollbarLabels = remember(queue) {
            queue.map { it.title }
        }
        val previousSong = remember(queue, currentQueueIndex, repeatMode) {
            when {
                queue.isEmpty() || currentQueueIndex < 0 -> null
                currentQueueIndex > 0 -> queue[currentQueueIndex - 1]
                repeatMode == Player.REPEAT_MODE_ALL && queue.size > 1 -> queue.last()
                else -> null
            }
        }
        val nextSong = remember(queue, currentQueueIndex, repeatMode) {
            when {
                queue.isEmpty() || currentQueueIndex < 0 -> null
                currentQueueIndex < queue.lastIndex -> queue[currentQueueIndex + 1]
                repeatMode == Player.REPEAT_MODE_ALL && queue.size > 1 -> queue.first()
                else -> null
            }
        }
        val queueFabBottomPadding by animateDpAsState(
            targetValue = if (hasMiniPlayer) 96.dp else Dimens.Space20,
            animationSpec = tween(240, easing = FastOutSlowInEasing),
            label = "queue_fab_bottom"
        )
        val currentOnDismiss by rememberUpdatedState(onDismiss)

        // Beri tahu layar di belakang saat sheet sudah menutup penuh (tidak sedang animasi/ditarik).
        val currentOnCoverChange by rememberUpdatedState(onCoverChange)
        LaunchedEffect(Unit) {
            snapshotFlow {
                transition.currentState == EnterExitState.Visible &&
                    transition.targetState == EnterExitState.Visible &&
                    sheetDragDismissY.value <= 0f
            }.collect { currentOnCoverChange(it) }
        }
        DisposableEffect(Unit) {
            onDispose { currentOnCoverChange(false) }
        }

        LaunchedEffect(visible) {
            if (visible) {
                sheetDragDismissY.snapTo(0f)
            }
        }

        fun settleSheetDrag(shouldDismiss: Boolean) {
            queueScope.launch {
                if (shouldDismiss) {
                    sheetDragDismissY.animateTo(
                        targetValue = sheetHeightPx,
                        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                    )
                    currentOnDismiss()
                } else {
                    sheetDragDismissY.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f)
                    )
                }
            }
        }

        val listPullToDismissConnection = remember(queueListState, dismissThresholdPx) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    val currentOffset = sheetDragDismissY.value
                    if (currentOffset > 0f && available.y < 0f) {
                        val consumedY = available.y.coerceAtLeast(-currentOffset)
                        queueScope.launch {
                            sheetDragDismissY.snapTo((currentOffset + consumedY).coerceAtLeast(0f))
                        }
                        return Offset(0f, consumedY)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset {
                    if (
                        source == NestedScrollSource.UserInput &&
                        drag.draggingKey == null &&
                        !queueListState.canScrollBackward &&
                        available.y > 0f
                    ) {
                        queueScope.launch {
                            sheetDragDismissY.snapTo(sheetDragDismissY.value + available.y)
                        }
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    val currentOffset = sheetDragDismissY.value
                    if (currentOffset > 0f) {
                        val shouldDismiss = currentOffset > dismissThresholdPx ||
                            (available.y > 900f && currentOffset > 36f)
                        settleSheetDrag(shouldDismiss)
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

        val swipeHintAnim = remember { Animatable(0f) }
        LaunchedEffect(isQueueLocked, queue.size) {
            if (!isQueueLocked && queue.isNotEmpty()) {
                delay(260L)
                swipeHintAnim.animateTo(56f, tween(340, easing = FastOutSlowInEasing))
                swipeHintAnim.animateTo(-56f, tween(420, easing = FastOutSlowInEasing))
                swipeHintAnim.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 300f))
            } else {
                swipeHintAnim.snapTo(0f)
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = Dimens.Space28, topEnd = Dimens.Space28),
            tonalElevation = 3.dp,
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { if (it.height > 0) sheetHeightPx = it.height.toFloat() }
                .statusBarsPadding()
                .graphicsLayer { translationY = sheetDragDismissY.value.coerceAtLeast(0f) }
                .pointerInput(Unit) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    settleSheetDrag(sheetDragDismissY.value > dismissThresholdPx)
                                },
                                onDragCancel = {
                                    settleSheetDrag(false)
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    queueScope.launch {
                                        sheetDragDismissY.snapTo(
                                            (sheetDragDismissY.value + dragAmount).coerceAtLeast(0f)
                                        )
                                    }
                                }
                            )
                        }
                        .padding(top = Dimens.Space12, bottom = Dimens.Space6)
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(Dimens.Space4)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.Space20, vertical = Dimens.Space8)
                ) {
                    Text(
                        text = "${stringResource(R.string.queue_title)} (${queue.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (!isQueueLocked && queue.isNotEmpty()) {
                        Surface(
                            onClick = { showClearConfirm = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.error,
                            tonalElevation = Dimens.Space1,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = stringResource(R.string.clear_queue),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(Dimens.Space8))
                    }
                    MultiIconPillGroup(
                        actions = buildList {
                            if (!isQueueLocked) {
                                add(
                                    PillIconAction(
                                        icon = Icons.Rounded.Checklist,
                                        contentDescription = stringResource(R.string.select_action),
                                        onClick = {
                                            lockQueue()
                                            drag.reset()
                                            isSelectRequested = true
                                        }
                                    )
                                )
                            }
                            add(
                                PillIconAction(
                                    icon = if (isQueueLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                    contentDescription = stringResource(
                                        if (isQueueLocked) R.string.unlock_queue_desc else R.string.lock_queue_desc
                                    ),
                                    tint = if (!isQueueLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    onClick = {
                                        exitSelection()
                                        toggleLock()
                                        drag.reset()
                                    }
                                )
                            )
                            add(
                                PillIconAction(
                                    icon = Icons.Rounded.Save,
                                    contentDescription = stringResource(R.string.save_playlist),
                                    onClick = { showSaveDialog = true }
                                )
                            )
                        }
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .nestedScroll(listPullToDismissConnection)
                ) {
                    val itemDismissThresholdPx = with(LocalDensity.current) { 120.dp.toPx() }
                    LazyColumn(
                        state = queueListState,
                        contentPadding = PaddingValues(
                            top = Dimens.Space6,
                            bottom = when {
                                isSelectionMode -> 220.dp
                                hasMiniPlayer -> 104.dp
                                else -> Dimens.Space24
                            }
                        ),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(rows, key = { _, row -> row.key }) { idx, row ->
                            val song = row.song
                            PlaylistTrackItem(
                                song = song,
                                rowKey = row.key,
                                index = idx,
                                total = rows.size,
                                drag = drag,
                                isReorderLocked = isQueueLocked,
                                demoHintPx = if (idx == 0 && !isQueueLocked) swipeHintAnim.value else 0f,
                                dismissThresholdPx = itemDismissThresholdPx,
                                isCurrent = song.id == currentSong.id,
                                isPlaying = isPlaying,
                                isHighlighted = song.id == highlightedSongId,
                                isPinned = false,
                                onDragStart = { drag.start(currentRows, row.key) },
                                onDragEnd = { saveOrder() },
                                onUnlockReorder = {
                                    unlockQueue()
                                    drag.reset()
                                },
                                isSelectionMode = isSelectionMode,
                                isSelected = row.key in selectedKeys,
                                onToggleSelected = {
                                    if (!selectedKeys.remove(row.key)) selectedKeys.add(row.key)
                                },
                                onRemove = { onRemoveQueueItem(idx) },
                                onTogglePlayPause = onTogglePlayPause,
                                onClick = { onPlayQueueItem(idx) },
                                modifier = if (drag.draggingKey != null && drag.draggingKey != row.key) {
                                    Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                                } else {
                                    Modifier
                                },
                                restingColor = MaterialTheme.colorScheme.surfaceContainer
                            )
                        }
                    }

                    if (isQueueLocked) {
                        PillScrollbar(
                            listState = queueListState,
                            itemLabels = scrollbarLabels,
                            hasMiniPlayer = hasMiniPlayer,
                            bottomPadding = queueFabBottomPadding,
                            modifier = Modifier.align(Alignment.CenterEnd)
                        )
                    }

                    SongsFloatingActionPill(
                        listState = queueListState,
                        currentSongIndexInList = currentQueueIndex,
                        visible = !isSelectionMode,
                        onScrollToTop = {
                            queueScope.launch {
                                queueListState.animateScrollToItem(0)
                            }
                        },
                        onScrollToCurrentSong = {
                            if (currentQueueIndex >= 0) {
                                queueScope.launch {
                                    queueListState.animateScrollToItem(currentQueueIndex)
                                    highlightedSongId = currentSong.id
                                    delay(1400L)
                                    highlightedSongId = null
                                }
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = Dimens.Space20, bottom = queueFabBottomPadding)
                    )

                    if (hasMiniPlayer) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .zIndex(3f)
                        ) {
                            MiniPlayerBar(
                                song = currentSong,
                                isDismissed = false,
                                isPlaying = isPlaying,
                                onPrev = onPrev,
                                onPlayPause = onTogglePlayPause,
                                onNext = onNext,
                                onExpandNowPlaying = onDismiss,
                                onDismiss = onDismissMiniPlayer,
                                isFullRounded = true,
                                swipeTrackChangeEnabled = swipeTrackChangeEnabled,
                                previousSong = previousSong,
                                nextSong = nextSong
                            )
                        }
                    }
                }
            }
        }

        val selectedCount = rows.count { it.key in selectedKeys }
        Box(modifier = Modifier.fillMaxSize()) {
            SelectionReveal(
                visible = isSelectionMode,
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                // Host root berada di bawah Now Playing, jadi panel seleksi digambar langsung di sheet ini.
                CompositionLocalProvider(LocalSelectionSheetHost provides null) {
                SelectionMenuPopup(
                    selectedCount = selectedCount,
                    totalCount = rows.size,
                    onSelectAll = {
                        selectedKeys.clear()
                        selectedKeys.addAll(rows.map { it.key })
                    },
                    onDeselectAll = { selectedKeys.clear() },
                    onClearSelection = exitSelection,
                    actions = listOf(
                        SelectionMenuAction(
                            icon = Icons.Rounded.DeleteOutline,
                            label = stringResource(R.string.remove_from_queue_action),
                            isDestructive = true,
                            onClick = { if (selectedCount > 0) showRemoveConfirm = true }
                        )
                    )
                )
                }
            }
        }

        if (showClearConfirm) {
            ExpressiveConfirmDeleteSheet(
                title = stringResource(R.string.queue_clear_title),
                message = stringResource(R.string.queue_clear_message),
                confirmLabel = stringResource(R.string.search_history_clear),
                onDismiss = { showClearConfirm = false },
                onConfirm = {
                    showClearConfirm = false
                    onClearQueue()
                }
            )
        }

        if (showRemoveConfirm) {
            ExpressiveConfirmDeleteSheet(
                title = stringResource(R.string.queue_remove_title),
                message = stringResource(R.string.queue_remove_message, selectedCount),
                confirmLabel = stringResource(R.string.btn_remove),
                icon = Icons.Rounded.DeleteOutline,
                onDismiss = { showRemoveConfirm = false },
                onConfirm = {
                    showRemoveConfirm = false
                    if (selectedCount == rows.size) {
                        onClearQueue()
                    } else {
                        // Dari belakang agar indeks yang belum dihapus tidak bergeser.
                        rows.indices.reversed()
                            .filter { rows[it].key in selectedKeys }
                            .forEach(onRemoveQueueItem)
                    }
                    exitSelection()
                }
            )
        }

        if (showSaveDialog) {
            SaveQueueAsPlaylistSheet(
                playlistName = playlistName,
                onPlaylistNameChange = { playlistName = it },
                onDismiss = { showSaveDialog = false },
                onConfirm = {
                    val trimmedName = playlistName.trim()
                    if (trimmedName.isNotEmpty()) {
                        onSaveQueueAsPlaylist(trimmedName)
                        playlistName = ""
                        showSaveDialog = false
                    }
                }
            )
        }
    }
}
