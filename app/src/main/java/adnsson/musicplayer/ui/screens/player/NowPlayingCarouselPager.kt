package adnsson.musicplayer.ui.screens.player

import adnsson.musicplayer.data.lyrics.LyricLine
import adnsson.musicplayer.model.LyricSettings
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.player.audio.BitPerfectStatus
import adnsson.musicplayer.player.audio.EqPreset
import adnsson.musicplayer.player.audio.EqualizerUiState
import adnsson.musicplayer.ui.components.animation.SlideInOverlay
import adnsson.musicplayer.ui.theme.Dimens
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun NowPlayingCarouselPager(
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
    lyricsOpenedFromHome: Boolean = false,
    onLeaveHomeLyrics: () -> Unit = {},
    containerShape: Shape = RectangleShape
) {
    val fallbackPrimary = MaterialTheme.colorScheme.primary

    // 0 = Equalizer (kiri), 1 = Now Playing (tengah), 2 = Lyrics (kanan)
    val initialPage = if (openLyricsInitially) 2 else 1
    val pagerScope = rememberCoroutineScope()
    val carouselPageOffset = remember { Animatable(initialPage.toFloat()) }
    var externalLyricsOpen by remember { mutableStateOf(false) }

    LaunchedEffect(openLyricsInitially) {
        if (openLyricsInitially) {
            carouselPageOffset.animateTo(
                targetValue = 2f,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 360f)
            )
            onConsumedOpenLyrics()
        }
    }

    val snapToPage: (Int) -> Unit = { targetPage ->
        externalLyricsOpen = false
        pagerScope.launch {
            carouselPageOffset.animateTo(
                targetValue = targetPage.toFloat().coerceIn(0f, 2f),
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f)
            )
        }
    }

    // Begitu pengguna berpindah ke Now Playing, Back kembali mengikuti alur biasa.
    LaunchedEffect(lyricsOpenedFromHome, openLyricsInitially) {
        if (lyricsOpenedFromHome && !openLyricsInitially) {
            snapshotFlow { carouselPageOffset.value }.first { it <= 1.01f }
            onLeaveHomeLyrics()
        }
    }

    // Menutup halaman samping: lirik dari Home langsung kembali ke Home.
    val closeSubPage: () -> Unit = {
        if (lyricsOpenedFromHome && carouselPageOffset.targetValue > 1.5f) {
            onLeaveHomeLyrics()
            onMinimize()
        } else {
            snapToPage(1)
        }
    }

    val isAtCenterPage = abs(carouselPageOffset.targetValue - 1f) < 0.01f
    BackHandler(enabled = true) {
        when {
            externalLyricsOpen -> externalLyricsOpen = false
            !isAtCenterPage -> closeSubPage()
            else -> onMinimize()
        }
    }

    val handleSubPageClose: () -> Unit = {
        if (abs(carouselPageOffset.targetValue - 1f) < 0.01f && abs(carouselPageOffset.value - 1f) < 0.01f) {
            onMinimize()
        } else {
            closeSubPage()
        }
    }

    val currentPos = carouselPageOffset.value
    val leftDist = (currentPos - 0f).coerceIn(0f, 1f)
    val centerDist = abs(currentPos - 1f).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        val density = LocalDensity.current
        val pageWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val gapPx = with(density) { Dimens.Space16.toPx() }
        val stepPx = pageWidthPx + gapPx

        val showEqualizerPanel = currentPos < 0.999f
        val isLyricsSettled = currentPos >= 2f

        if (showEqualizerPanel) {
            val leftScale = 1f - 0.08f * leftDist
            val leftCorner = (24f * leftDist).dp
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = (0f - currentPos) * stepPx
                        scaleX = leftScale
                        scaleY = leftScale
                        alpha = 1f - 0.35f * leftDist
                    }
                    .clip(RoundedCornerShape(leftCorner))
            ) {
                EqualizerScreen(
                    eqState = eqState,
                    onToggleEnabled = onToggleEqEnabled,
                    onSelectPreset = onSelectEqPreset,
                    onPreampChange = onEqPreampChange,
                    onBandLevelChange = onEqBandLevelChange,
                    onReset = onResetEq,
                    onClose = handleSubPageClose,
                    carouselPageOffset = carouselPageOffset,
                    carouselStepPx = stepPx
                )
            }
        }

        if (!isLyricsSettled) {
            val centerScale = 1f - 0.08f * centerDist
            val centerCorner = (24f * centerDist).dp
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = (1f - currentPos) * stepPx
                        scaleX = centerScale
                        scaleY = centerScale
                        alpha = 1f - 0.35f * centerDist
                    }
                    .clip(RoundedCornerShape(centerCorner))
            ) {
                NowPlayingScreen(
                    song = song,
                    specs = specs,
                    lyricLines = lyricLines,
                    isPlaying = isPlaying,
                    positionFlow = positionFlow,
                    durationMs = durationMs,
                    queue = queue,
                    isShuffle = isShuffle,
                    repeatMode = repeatMode,
                    sleepTimerRemainingMs = sleepTimerRemainingMs,
                    sleepFinishLastSong = sleepFinishLastSong,
                    bitPerfectStatus = bitPerfectStatus,
                    eqState = eqState,
                    coverArtSwipeTrackChange = coverArtSwipeTrackChange,
                    miniPlayerSwipeEnabled = miniPlayerSwipeEnabled,
                    hasMiniPlayer = hasMiniPlayer,
                    isFavorite = isFavorite,
                    onToggleFavorite = onToggleFavorite,
                    onToggleEqEnabled = onToggleEqEnabled,
                    onSelectEqPreset = onSelectEqPreset,
                    onEqPreampChange = onEqPreampChange,
                    onEqBandLevelChange = onEqBandLevelChange,
                    onResetEq = onResetEq,
                    onMinimize = onMinimize,
                    onDismissMiniPlayer = onDismissMiniPlayer,
                    onInteractiveMinimizeStart = onInteractiveMinimizeStart,
                    onInteractiveMinimizeDelta = onInteractiveMinimizeDelta,
                    onInteractiveMinimizeEnd = onInteractiveMinimizeEnd,
                    onOpenArtist = onOpenArtist,
                    onPrev = onPrev,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onSeek = onSeek,
                    onSeekMs = onSeekMs,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onSetSleepTimer = onSetSleepTimer,
                    onPlayQueueItem = onPlayQueueItem,
                    onMoveQueueItem = onMoveQueueItem,
                    onRemoveQueueItem = onRemoveQueueItem,
                    onSaveQueueAsPlaylist = onSaveQueueAsPlaylist,
                    onClearQueue = onClearQueue,
                    onOpenLyricSettings = onOpenLyricSettings,
                    lyricSettings = lyricSettings,
                    openLyricsInitially = false,
                    onConsumedOpenLyrics = onConsumedOpenLyrics,
                    containerShape = containerShape,
                    carouselPageOffset = carouselPageOffset,
                    carouselStepPx = stepPx,
                    onOpenCarouselEqualizer = { snapToPage(0) },
                    onOpenCarouselLyrics = { snapToPage(2) },
                    onOpenExternalLyrics = { externalLyricsOpen = true }
                )
            }
        }

        // Lirik (backdrop + baris blur) hanya dikomposisi saat halamannya benar-benar terlihat.
        if (currentPos > 1.001f) {
            val positionMs by positionFlow.collectAsState()
            val clampedPos = currentPos.coerceIn(0f, 2f)
            val rightDist = (2f - clampedPos).coerceIn(0f, 1f)
            val isSettledRight = isLyricsSettled
            val rightScale = if (isSettledRight) 1f else (1f - 0.08f * rightDist)
            val rightCorner = if (isSettledRight) 0.dp else (24f * rightDist).dp
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = ((2f - clampedPos) * stepPx).coerceAtLeast(0f)
                        scaleX = rightScale
                        scaleY = rightScale
                        alpha = if (isSettledRight) 1f else (1f - 0.35f * rightDist)
                    }
                    .then(
                        if (!isSettledRight) Modifier.clip(RoundedCornerShape(rightCorner))
                        else Modifier
                    )
            ) {
                LyricsScreen(
                    song = song,
                    dominantColor = fallbackPrimary,
                    lyricLines = lyricLines,
                    lyricSettings = lyricSettings,
                    positionMs = positionMs,
                    onSeekMs = onSeekMs,
                    onOpenLyricSettings = onOpenLyricSettings,
                    onClose = handleSubPageClose,
                    onPrev = onPrev,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    isPlaying = isPlaying,
                    carouselPageOffset = carouselPageOffset,
                    carouselStepPx = stepPx
                )
            }
        }

        SlideInOverlay(
            visible = externalLyricsOpen,
            onDismiss = { externalLyricsOpen = false }
        ) { requestClose ->
            val positionMs by positionFlow.collectAsState()
            LyricsScreen(
                song = song,
                dominantColor = fallbackPrimary,
                lyricLines = lyricLines,
                lyricSettings = lyricSettings,
                positionMs = positionMs,
                onSeekMs = onSeekMs,
                onOpenLyricSettings = onOpenLyricSettings,
                onClose = requestClose,
                onPrev = onPrev,
                onPlayPause = onPlayPause,
                onNext = onNext,
                isPlaying = isPlaying
            )
        }
    }
}
