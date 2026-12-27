package adnsson.musicplayer.ui.screens.player

import androidx.compose.ui.graphics.graphicsLayer
import adnsson.musicplayer.R
import adnsson.musicplayer.data.lyrics.LyricLine
import adnsson.musicplayer.model.LyricSettings
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.player.audio.BitPerfectStatus
import adnsson.musicplayer.player.audio.EqPreset
import adnsson.musicplayer.player.audio.EqualizerUiState
import adnsson.musicplayer.ui.components.animation.SlideInOverlay
import adnsson.musicplayer.ui.components.animation.playerSharedBounds
import adnsson.musicplayer.ui.components.artwork.appBlur
import adnsson.musicplayer.ui.components.buttons.SpinningIconButton
import adnsson.musicplayer.ui.components.player.CoupledTransportControls
import adnsson.musicplayer.ui.components.player.CoverArtCarousel
import adnsson.musicplayer.ui.components.player.NowPlayingBackground
import adnsson.musicplayer.ui.components.player.NowPlayingBottomBar
import adnsson.musicplayer.ui.components.player.NowPlayingProgressSection
import adnsson.musicplayer.ui.components.player.NowPlayingTitleRow
import adnsson.musicplayer.ui.components.player.QueueSlideHint
import adnsson.musicplayer.ui.components.player.SleepTimerDialog
import adnsson.musicplayer.ui.components.player.nowPlayingDragGestures
import adnsson.musicplayer.ui.components.player.rememberNowPlayingControlColors
import adnsson.musicplayer.ui.sheets.AudioDetailSheet
import adnsson.musicplayer.ui.sheets.NowPlayingQueueSheet
import adnsson.musicplayer.ui.theme.Dimens
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NowPlayingScreen(
    song: Song,
    specs: Triple<String, String, String>,
    lyricLines: List<LyricLine>,
    isPlaying: Boolean,
    positionFlow: StateFlow<Long>,
    durationMs: Long,
    queue: List<Song>,
    isShuffle: Boolean,
    repeatMode: Int,
    sleepTimerRemainingMs: Long?,
    sleepFinishLastSong: Boolean = false,
    bitPerfectStatus: BitPerfectStatus = BitPerfectStatus(),
    eqState: EqualizerUiState = EqualizerUiState(),
    coverArtSwipeTrackChange: Boolean = false,
    miniPlayerSwipeEnabled: Boolean = true,
    hasMiniPlayer: Boolean = true,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onToggleEqEnabled: (Boolean) -> Unit = {},
    onSelectEqPreset: (EqPreset) -> Unit = {},
    onEqPreampChange: (Float) -> Unit = {},
    onEqBandLevelChange: (Int, Float) -> Unit = { _, _ -> },
    onResetEq: () -> Unit = {},
    onMinimize: () -> Unit,
    onDismissMiniPlayer: () -> Unit = {},
    onInteractiveMinimizeStart: () -> Unit = {},
    onInteractiveMinimizeDelta: (Float, Float) -> Unit = { _, _ -> },
    onInteractiveMinimizeEnd: (Float) -> Unit = {},
    onOpenArtist: (String) -> Unit,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Float) -> Unit,
    onSeekMs: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSetSleepTimer: (Int, Boolean) -> Unit,
    onPlayQueueItem: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit = {},
    onSaveQueueAsPlaylist: (String) -> Unit,
    onClearQueue: () -> Unit,
    onOpenLyricSettings: () -> Unit,
    lyricSettings: LyricSettings = LyricSettings(),
    openLyricsInitially: Boolean = false,
    onConsumedOpenLyrics: () -> Unit = {},
    containerShape: Shape = RectangleShape,
    carouselPageOffset: Animatable<Float, AnimationVector1D>? = null,
    carouselStepPx: Float = 0f,
    onOpenCarouselEqualizer: (() -> Unit)? = null,
    onOpenCarouselLyrics: (() -> Unit)? = null,
    onOpenExternalLyrics: (() -> Unit)? = null
) {
    val carouselScope = rememberCoroutineScope()
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val primaryColor = MaterialTheme.colorScheme.primary
    val isDarkSurface = surfaceColor.luminance() < 0.5f

    val colors = rememberNowPlayingControlColors(isDarkSurface)

    var showQueueSheet by remember { mutableStateOf(false) }
    var isQueueLocked by remember { mutableStateOf(true) }
    var isQueueCovering by remember { mutableStateOf(false) }
    var showLyricsScreen by remember { mutableStateOf(openLyricsInitially) }
    LaunchedEffect(openLyricsInitially) {
        if (openLyricsInitially) {
            if (onOpenExternalLyrics != null) {
                onOpenExternalLyrics()
            } else {
                showLyricsScreen = true
            }
            onConsumedOpenLyrics()
        }
    }

    var showEqualizerScreen by remember { mutableStateOf(false) }
    var showDetailSheet by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }

    val hasAnySubOverlay by remember {
        derivedStateOf { showDetailSheet || showQueueSheet || showLyricsScreen || showEqualizerScreen }
    }

    BackHandler(enabled = showDetailSheet || showQueueSheet || carouselPageOffset == null) {
        when {
            showDetailSheet -> showDetailSheet = false
            showQueueSheet -> showQueueSheet = false
            showLyricsScreen -> showLyricsScreen = false
            showEqualizerScreen -> showEqualizerScreen = false
            carouselPageOffset == null -> onMinimize()
        }
    }

    val queueBlurRadius by animateDpAsState(
        targetValue = if (showDetailSheet) Dimens.Space24 else 0.dp,
        label = "queue_bg_blur"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .playerSharedBounds("player_container_${song.id}")
            .clip(containerShape)
            .background(surfaceColor)
            .then(
                if (!hasAnySubOverlay) {
                    Modifier.nowPlayingDragGestures(
                        songKey = song.id,
                        carouselPageOffset = carouselPageOffset,
                        carouselStepPx = carouselStepPx,
                        scope = carouselScope,
                        onInteractiveMinimizeStart = onInteractiveMinimizeStart,
                        onInteractiveMinimizeDelta = onInteractiveMinimizeDelta,
                        onInteractiveMinimizeEnd = onInteractiveMinimizeEnd,
                        onOpenEqualizer = { showEqualizerScreen = true },
                        onOpenLyrics = { showLyricsScreen = true },
                        onOpenQueue = { showQueueSheet = true }
                    )
                } else {
                    Modifier
                }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Saat antrean menutup layar, isi di belakangnya tidak perlu digambar atau di-blur.
                .graphicsLayer { alpha = if (isQueueCovering) 0f else 1f }
                .then(
                    if (!isQueueCovering && queueBlurRadius > 0.dp) {
                        Modifier.appBlur(queueBlurRadius)
                    } else {
                        Modifier
                    }
                )
        ) {
            NowPlayingBackground(song, surfaceColor, isDarkSurface)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = Dimens.Space24, vertical = Dimens.Space16)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.now_playing),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = onSurfaceColor
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    SpinningIconButton(
                        icon = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.minimize_desc),
                        onClick = onMinimize,
                        tint = onSurfaceColor
                    )
                }

                Spacer(modifier = Modifier.height(Dimens.Space16))

                val currentQueueIdx = remember(queue, song.id) {
                    queue.indexOfFirst { it.id == song.id }
                }
                val prevSong = remember(queue, currentQueueIdx, repeatMode) {
                    when {
                        queue.isEmpty() || currentQueueIdx < 0 -> null
                        currentQueueIdx > 0 -> queue[currentQueueIdx - 1]
                        repeatMode == Player.REPEAT_MODE_ALL && queue.size > 1 -> queue.last()
                        else -> null
                    }
                }
                val nextSong = remember(queue, currentQueueIdx, repeatMode) {
                    when {
                        queue.isEmpty() || currentQueueIdx < 0 -> null
                        currentQueueIdx < queue.lastIndex -> queue[currentQueueIdx + 1]
                        repeatMode == Player.REPEAT_MODE_ALL && queue.size > 1 -> queue.first()
                        else -> null
                    }
                }

                CoverArtCarousel(
                    song = song,
                    isPlaying = isPlaying,
                    prevSong = prevSong,
                    nextSong = nextSong,
                    swipeTrackChangeEnabled = coverArtSwipeTrackChange,
                    hasSubOverlay = hasAnySubOverlay,
                    onPrev = onPrev,
                    onNext = onNext,
                    onShowQueue = { showQueueSheet = true },
                    onInteractiveMinimizeStart = onInteractiveMinimizeStart,
                    onInteractiveMinimizeDelta = onInteractiveMinimizeDelta,
                    onInteractiveMinimizeEnd = onInteractiveMinimizeEnd
                )

                Spacer(modifier = Modifier.height(22.dp))
                NowPlayingTitleRow(
                    song = song,
                    colors = colors,
                    isFavorite = isFavorite,
                    onToggleFavorite = onToggleFavorite,
                    onOpenArtist = onOpenArtist
                )

                Spacer(modifier = Modifier.height(Dimens.Space16))

                NowPlayingProgressSection(
                    positionFlow = positionFlow,
                    durationMs = durationMs,
                    isPlaying = isPlaying,
                    specs = specs,
                    isBitPerfectActive = bitPerfectStatus.isBitPerfectActive,
                    pillInactiveBg = colors.inactiveBg,
                    pillInactiveContent = colors.inactiveTint,
                    pillActiveBg = colors.activeBg,
                    pillActiveContent = colors.activeTint,
                    onSeek = onSeek,
                    onOpenDetail = { showDetailSheet = true }
                )

                Spacer(modifier = Modifier.weight(1f))

                val transportIconTint = if (!isDarkSurface) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    onSurfaceColor
                }

                CoupledTransportControls(
                    isPlaying = isPlaying,
                    containerColor = colors.inactiveBg,
                    iconTint = transportIconTint,
                    dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(
                        alpha = if (!isDarkSurface) 0.75f else 1f
                    ),
                    onPrev = onPrev,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )

                Spacer(modifier = Modifier.weight(1f))

                QueueSlideHint(
                    onClick = { showQueueSheet = true },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )

                Spacer(modifier = Modifier.height(Dimens.Space6))

                NowPlayingBottomBar(
                    colors = colors,
                    isEqEnabled = eqState.isEnabled,
                    isShuffle = isShuffle,
                    repeatMode = repeatMode,
                    isSleepActive = sleepTimerRemainingMs != null,
                    onOpenEqualizer = {
                        if (onOpenCarouselEqualizer != null) onOpenCarouselEqualizer()
                        else showEqualizerScreen = true
                    },
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onOpenSleepTimer = { showSleepDialog = true },
                    onOpenLyrics = {
                        if (onOpenCarouselLyrics != null) onOpenCarouselLyrics()
                        else showLyricsScreen = true
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = showQueueSheet || showDetailSheet,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.38f))
                    .pointerInput(Unit) {}
            )
        }

        SlideInOverlay(
            visible = showLyricsScreen && onOpenCarouselLyrics == null,
            onDismiss = { showLyricsScreen = false }
        ) { requestClose ->
            val positionMs by positionFlow.collectAsState()
            LyricsScreen(
                song = song,
                dominantColor = primaryColor,
                lyricLines = lyricLines,
                lyricSettings = lyricSettings,
                positionMs = positionMs,
                onSeekMs = onSeekMs,
                onOpenLyricSettings = onOpenLyricSettings,
                onClose = requestClose,
                isPlaying = isPlaying
            )
        }

        SlideInOverlay(
            visible = showEqualizerScreen && onOpenCarouselEqualizer == null,
            fromLeft = true,
            onDismiss = { showEqualizerScreen = false }
        ) { requestClose ->
            EqualizerScreen(
                eqState = eqState,
                onToggleEnabled = onToggleEqEnabled,
                onSelectPreset = onSelectEqPreset,
                onPreampChange = onEqPreampChange,
                onBandLevelChange = onEqBandLevelChange,
                onReset = onResetEq,
                onClose = requestClose
            )
        }

        NowPlayingQueueSheet(
            visible = showQueueSheet,
            currentSong = song,
            isPlaying = isPlaying,
            hasMiniPlayer = hasMiniPlayer,
            swipeTrackChangeEnabled = miniPlayerSwipeEnabled,
            queue = queue,
            repeatMode = repeatMode,
            isQueueLocked = isQueueLocked,
            onToggleQueueLock = { isQueueLocked = !isQueueLocked },
            onPlayQueueItem = onPlayQueueItem,
            onPrev = onPrev,
            onTogglePlayPause = onPlayPause,
            onNext = onNext,
            onDismissMiniPlayer = onDismissMiniPlayer,
            onMoveQueueItem = onMoveQueueItem,
            onRemoveQueueItem = onRemoveQueueItem,
            onSaveQueueAsPlaylist = onSaveQueueAsPlaylist,
            onClearQueue = {
                onClearQueue()
                showQueueSheet = false
            },
            onDismiss = { showQueueSheet = false },
            onCoverChange = { isQueueCovering = it }
        )

        AudioDetailSheet(
            visible = showDetailSheet,
            song = song,
            specs = specs,
            bitPerfectStatus = bitPerfectStatus,
            eqState = eqState,
            onDismiss = { showDetailSheet = false }
        )
    }

    if (showSleepDialog) {
        SleepTimerDialog(
            sleepTimerRemainingMs = sleepTimerRemainingMs,
            sleepFinishLastSong = sleepFinishLastSong,
            onSetSleepTimer = onSetSleepTimer,
            onDismiss = { showSleepDialog = false }
        )
    }
}
