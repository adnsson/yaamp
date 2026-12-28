package adnsson.musicplayer.ui.overlays

import adnsson.musicplayer.ui.components.feedback.lockTouches
import adnsson.musicplayer.data.lyrics.LyricsRevision
import adnsson.musicplayer.data.lyrics.LyricLine
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.RootTab
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.state.AppController
import adnsson.musicplayer.state.AppData
import adnsson.musicplayer.state.artistGroupByName
import adnsson.musicplayer.ui.components.library.LocalSelectionSheetHost
import adnsson.musicplayer.ui.components.player.MiniPlayerBar
import adnsson.musicplayer.ui.screens.player.NowPlayingCarouselPager
import adnsson.musicplayer.ui.screens.settings.SettingsCategory
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import androidx.media3.common.Player
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val MINI_PLAYER_OFFSET_ON_MAIN_TABS = 80.dp
private val NOW_PLAYING_CARD_CORNER = 48.dp

@Composable
fun BoxScope.PlayerOverlays(app: AppController, data: AppData) {
    val nav = app.nav
    val player = app.player
    val playback = data.playback
    val currentSong = playback.currentSong
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val miniPlayerBottomOffset by animateDpAsState(
        targetValue = if (nav.isOnMainTabs) MINI_PLAYER_OFFSET_ON_MAIN_TABS else 0.dp,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "miniplayer_bottom_offset"
    )

    // 0f = MiniPlayer, 1f = Full-screen Now Playing
    val expandFraction = remember { Animatable(if (nav.showNowPlaying) 1f else 0f) }
    var isDraggingSheet by remember { mutableStateOf(false) }
    var dragFollowX by remember { mutableFloatStateOf(0f) }
    var rootWidthPx by remember { mutableFloatStateOf(1080f) }
    var rootHeightPx by remember { mutableFloatStateOf(2400f) }
    var overlayOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var measuredMiniBoundsInRoot by remember { mutableStateOf<Rect?>(null) }

    LaunchedEffect(nav.showNowPlaying, currentSong != null) {
        if (currentSong == null) {
            isDraggingSheet = false
            dragFollowX = 0f
            expandFraction.snapTo(0f)
            return@LaunchedEffect
        }
        if (!isDraggingSheet) {
            val target = if (nav.showNowPlaying) 1f else 0f
            if (expandFraction.value != target) {
                expandFraction.animateTo(
                    targetValue = target,
                    animationSpec = spring(dampingRatio = 0.92f, stiffness = 400f)
                )
                dragFollowX = 0f
            }
        }
    }

    // Lagu sebelum/sesudah untuk "peek" saat swipe di MiniPlayer (wrap-around hanya saat repeat all).
    val queue = playback.queue
    val currentIndex = queue.indexOfFirst { it.id == currentSong?.id }
    val wrapQueue = playback.repeatMode == Player.REPEAT_MODE_ALL
    val previousSong = if (currentIndex < 0 || queue.size < 2) null else when {
        currentIndex > 0 -> queue[currentIndex - 1]
        wrapQueue -> queue.last()
        else -> null
    }
    val nextSong = if (currentIndex < 0 || queue.size < 2) null else when {
        currentIndex < queue.lastIndex -> queue[currentIndex + 1]
        wrapQueue -> queue.first()
        else -> null
    }

    val progress = expandFraction.value.coerceIn(0f, 1f)
    val isMorphingOrExpanded = currentSong != null && (nav.showNowPlaying || isDraggingSheet || progress > 0.001f)

    // Sembunyikan miniplayer di tab Settings, modal Settings, EQ, Now Playing/Lyric, dan Dialog pemilih lagu
    val isHiddenRootTab = nav.isOnMainTabs &&
        app.pagers.activeRootTab == RootTab.SETTINGS
    val isDialogOpen = nav.newPlaylistForSongs != null

    val isSelectionSheetActive = LocalSelectionSheetHost.current?.isActive == true

    val isMiniPlayerAllowed = !nav.showSettingsModal &&
        !isSelectionSheetActive &&
        !isHiddenRootTab &&
        (!app.settings.miniPlayerRootOnly || nav.isOnMainTabs) &&
        !nav.showStandaloneEqualizer &&
        !nav.showNowPlaying &&
        !isDialogOpen &&
        currentSong != null &&
        !nav.isMiniPlayerDismissed

    val rootWidthDp = with(density) { rootWidthPx.toDp() }
    val rootHeightDp = with(density) { rootHeightPx.toDp() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { overlayOriginInRoot = it.positionInRoot() }
            .onSizeChanged {
                if (it.width > 0) rootWidthPx = it.width.toFloat()
                if (it.height > 0) rootHeightPx = it.height.toFloat()
            }
    ) {
        if (isMiniPlayerAllowed) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = miniPlayerBottomOffset)
                    .lockTouches(nav.isHomeEditMode)
                    .graphicsLayer {
                        alpha = if (!isMorphingOrExpanded) 1f else 0f
                    }
            ) {
                MiniPlayerBar(
                    song = currentSong,
                    isDismissed = nav.isMiniPlayerDismissed,
                    isPlaying = playback.isPlaying,
                    onPrev = { player.previous() },
                    onPlayPause = { player.togglePlayPause() },
                    onNext = { player.next() },
                    onExpandNowPlaying = {
                        nav.isMiniPlayerDismissed = false
                        nav.showNowPlaying = true
                    },
                    onExpandDragStart = {
                        isDraggingSheet = true
                        dragFollowX = 0f
                    },
                    onExpandDragDelta = { deltaY ->
                        val maxTravel = (rootHeightPx * 0.62f).coerceAtLeast(320f)
                        val next = (expandFraction.value - (deltaY / maxTravel)).coerceIn(0f, 1f)
                        scope.launch { expandFraction.snapTo(next) }
                    },
                    onExpandDragEnd = { velocityY ->
                        val shouldExpand = expandFraction.value > 0.16f || velocityY < -450f
                        isDraggingSheet = false
                        if (nav.showNowPlaying != shouldExpand) {
                            nav.showNowPlaying = shouldExpand
                        } else {
                            scope.launch {
                                expandFraction.animateTo(
                                    targetValue = if (shouldExpand) 1f else 0f,
                                    animationSpec = spring(dampingRatio = 0.92f, stiffness = 420f)
                                )
                                dragFollowX = 0f
                            }
                        }
                    },
                    onBoundsInRootChanged = { rect ->
                        if (rect.width > 0f && rect.height > 0f) {
                            measuredMiniBoundsInRoot = rect
                        }
                    },
                    onDismiss = { nav.isMiniPlayerDismissed = true },
                    isFullRounded = !nav.isOnMainTabs,
                    swipeTrackChangeEnabled = app.settings.miniPlayerSwipeEnabled,
                    previousSong = previousSong,
                    nextSong = nextSong
                )
            }
        }

        if (isMorphingOrExpanded && currentSong != null) {
            val fallbackBottom = rootHeightPx - with(density) { (miniPlayerBottomOffset + 12.dp).toPx() }
            val fallbackHeight = with(density) { 72.dp.toPx() }
            val fallbackMarginX = with(density) { (if (!nav.isOnMainTabs) 12.dp else 0.dp).toPx() }

            val startRect = measuredMiniBoundsInRoot
                ?.translate(-overlayOriginInRoot)
                ?: Rect(
                    left = fallbackMarginX,
                    top = (fallbackBottom - fallbackHeight).coerceAtLeast(0f),
                    right = (rootWidthPx - fallbackMarginX).coerceAtLeast(fallbackMarginX + 1f),
                    bottom = fallbackBottom.coerceAtLeast(fallbackHeight)
                )
            val endRect = Rect(0f, 0f, rootWidthPx, rootHeightPx)

            val horizontalNudge = (dragFollowX * (1f - progress) * progress * 0.6f).coerceIn(-48f, 48f)
            val currentLeft = lerp(startRect.left, endRect.left, progress) + horizontalNudge
            val currentTop = lerp(startRect.top, endRect.top, progress)
            val currentRight = lerp(startRect.right, endRect.right, progress) + horizontalNudge
            val currentBottom = lerp(startRect.bottom, endRect.bottom, progress)

            val currentWidthDp = with(density) { (currentRight - currentLeft).coerceAtLeast(1f).toDp() }
            val currentHeightDp = with(density) { (currentBottom - currentTop).coerceAtLeast(1f).toDp() }

            val isFullscreenNowPlaying = nav.showNowPlaying && !isDraggingSheet && progress >= 0.999f

            // Transisi sudut dimulai lebih awal & mulus (bukan melompat di 0.97f..0.985f)
            val cornerCollapse = ((progress - 0.65f) / 0.35f).coerceIn(0f, 1f)
            val topCorner = lerp(NOW_PLAYING_CARD_CORNER, 0.dp, cornerCollapse)
            val miniBottomCorner = if (!nav.isOnMainTabs) Dimens.Space24 else 0.dp
            val detachedBottomCorner = lerp(
                miniBottomCorner,
                NOW_PLAYING_CARD_CORNER,
                ((progress - 0.15f) / 0.50f).coerceIn(0f, 1f)
            )
            val bottomCorner = lerp(detachedBottomCorner, 0.dp, cornerCollapse)
            val morphShape = if (isFullscreenNowPlaying) {
                RectangleShape
            } else {
                RoundedCornerShape(
                    topStart = topCorner,
                    topEnd = topCorner,
                    bottomStart = bottomCorner,
                    bottomEnd = bottomCorner
                )
            }

            // Scrim tetap ada sampai progress benar-benar penuh agar tepi sudut tidak berkedip
            if (progress < 0.999f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f * progress))
                )
            }

            Box(
                modifier = Modifier
                    .offset { IntOffset(currentLeft.roundToInt(), currentTop.roundToInt()) }
                    .width(currentWidthDp)
                    .height(currentHeightDp)
                    .graphicsLayer {
                        shape = morphShape
                        clip = !isFullscreenNowPlaying
                        shadowElevation = if (isFullscreenNowPlaying) {
                            0f
                        } else {
                            with(density) { ((1f - progress) * 6f).dp.toPx() }
                        }
                    }
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                val nowPlayingAlpha = if (isFullscreenNowPlaying) {
                    1f
                } else {
                    ((progress - 0.14f) / 0.56f).coerceIn(0f, 1f)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .requiredSize(rootWidthDp, rootHeightDp)
                        .graphicsLayer { alpha = nowPlayingAlpha }
                ) {
                    NowPlayingHost(
                        app = app,
                        data = data,
                        song = currentSong,
                        containerShape = RectangleShape,
                        onInteractiveMinimizeStart = {
                            isDraggingSheet = true
                            dragFollowX = 0f
                        },
                        onInteractiveMinimizeDelta = { deltaX, deltaY ->
                            val maxTravel = (rootHeightPx * 0.72f).coerceAtLeast(380f)
                            val next = (expandFraction.value - (deltaY / maxTravel)).coerceIn(0f, 1f)
                            dragFollowX += deltaX
                            scope.launch { expandFraction.snapTo(next) }
                        },
                        onInteractiveMinimizeEnd = { velocityY ->
                            val shouldKeepOpen = expandFraction.value > 0.76f && velocityY < 900f
                            isDraggingSheet = false
                            nav.showNowPlaying = shouldKeepOpen
                            scope.launch {
                                expandFraction.animateTo(
                                    targetValue = if (shouldKeepOpen) 1f else 0f,
                                    animationSpec = spring(dampingRatio = 0.92f, stiffness = 420f)
                                )
                                dragFollowX = 0f
                            }
                        }
                    )
                }

                val miniContentAlpha = (1f - (progress / 0.38f)).coerceIn(0f, 1f)
                if (miniContentAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .graphicsLayer { alpha = miniContentAlpha }
                    ) {
                        MiniPlayerBar(
                            song = currentSong,
                            isDismissed = false,
                            isPlaying = playback.isPlaying,
                            onPrev = {},
                            onPlayPause = {},
                            onNext = {},
                            onExpandNowPlaying = {},
                            onDismiss = {},
                            isFullRounded = !nav.isOnMainTabs,
                            swipeTrackChangeEnabled = false,
                            applyOuterMargins = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NowPlayingHost(
    app: AppController,
    data: AppData,
    song: Song,
    containerShape: Shape = RectangleShape,
    onInteractiveMinimizeStart: () -> Unit = {},
    onInteractiveMinimizeDelta: (Float, Float) -> Unit = { _, _ -> },
    onInteractiveMinimizeEnd: (Float) -> Unit = {}
) {
    val nav = app.nav
    val player = app.player
    val settings = app.settings
    val playback = data.playback
    val eq = player.equalizerManager

    var specs by remember(song.id) { mutableStateOf(Triple(song.formatLabel, "16-bit", "44.1 kHz")) }
    var lyricLines by remember(song.id) { mutableStateOf<List<LyricLine>>(emptyList()) }

    LaunchedEffect(song.id, LyricsRevision.value) {
        specs = app.repository.extractAudioSpecs(song)
        lyricLines = app.repository.loadParsedLyrics(song)
    }

    NowPlayingCarouselPager(
        song = song,
        specs = specs,
        lyricLines = lyricLines,
        lyricSettings = settings.lyricSettings,
        isPlaying = playback.isPlaying,
        positionFlow = player.currentPositionMs,
        durationMs = playback.durationMs,
        queue = playback.queue,
        isShuffle = playback.isShuffle,
        repeatMode = playback.repeatMode,
        sleepTimerRemainingMs = playback.sleepRemainingMs,
        sleepFinishLastSong = settings.sleepFinishLastSong,
        bitPerfectStatus = playback.bitPerfectStatus,
        eqState = playback.eqState,
        coverArtSwipeTrackChange = settings.nowPlayingCoverSwipeTrack,
        miniPlayerSwipeEnabled = settings.miniPlayerSwipeEnabled,
        hasMiniPlayer = !nav.isMiniPlayerDismissed && !settings.miniPlayerRootOnly,
        isFavorite = song.id in settings.favoriteSongIds,
        onToggleFavorite = { settings.toggleFavoriteSong(song.id) },
        onToggleEqEnabled = { eq.setEnabled(it) },
        onSelectEqPreset = { eq.applyPreset(it) },
        onEqPreampChange = { eq.setPreamp(it) },
        onEqBandLevelChange = { idx, db -> eq.setBandLevel(idx, db) },
        onResetEq = { eq.resetToFlat() },
        onMinimize = { nav.showNowPlaying = false },
        onDismissMiniPlayer = { nav.isMiniPlayerDismissed = true },
        onInteractiveMinimizeStart = onInteractiveMinimizeStart,
        onInteractiveMinimizeDelta = onInteractiveMinimizeDelta,
        onInteractiveMinimizeEnd = onInteractiveMinimizeEnd,
        onOpenArtist = { artistName ->
            artistGroupByName(data.allSongs, artistName)?.let {
                nav.selectedAlbum = null
                nav.selectedArtist = it
                nav.showNowPlaying = false
            }
        },
        onPrev = { player.previous() },
        onPlayPause = { player.togglePlayPause() },
        onNext = { player.next() },
        onSeek = { fraction -> player.seekTo((fraction * player.durationMs.value).toLong()) },
        onSeekMs = { ms -> player.seekTo(ms) },
        onToggleShuffle = { player.toggleShuffleInQueue() },
        onCycleRepeat = { player.cycleRepeatMode() },
        onSetSleepTimer = { mins, finishLastSong ->
            settings.updateSleepFinishLastSong(finishLastSong)
            player.setSleepTimer(mins, finishLastSong)
        },
        onPlayQueueItem = { idx -> player.playQueueIndex(idx) },
        onMoveQueueItem = { from, to -> player.moveQueueItem(from, to) },
        onRemoveQueueItem = { idx -> player.removeQueueItem(idx) },
        onSaveQueueAsPlaylist = { name ->
            app.scope.launch {
                app.playlistDao.insertPlaylist(
                    PlaylistEntity(
                        name = name,
                        trackIds = playback.queue.map { it.id },
                        playbackOrderIds = playback.queue.map { it.id },
                        currentTrackId = song.id,
                        lastPositionMs = player.currentPositionMs.value,
                        isShuffled = playback.isShuffle,
                        hasStarted = true
                    )
                )
            }
        },
        onClearQueue = {
            player.clearQueue()
            nav.showNowPlaying = false
        },
        openLyricsInitially = nav.openNowPlayingOnLyrics,
        onConsumedOpenLyrics = { nav.openNowPlayingOnLyrics = false },
        lyricsOpenedFromHome = nav.lyricsOpenedFromHome,
        onLeaveHomeLyrics = { nav.lyricsOpenedFromHome = false },
        onOpenLyricSettings = { nav.openSettings(SettingsCategory.LYRICS, returnToLyrics = true) },
        containerShape = containerShape
    )
}
