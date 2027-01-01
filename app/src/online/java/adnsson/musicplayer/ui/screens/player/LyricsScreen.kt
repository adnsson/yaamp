package adnsson.musicplayer.ui.screens.player

import adnsson.musicplayer.ui.components.player.LocalSeekPlayer
import adnsson.musicplayer.R
import androidx.compose.ui.Alignment
import adnsson.musicplayer.ui.components.lyrics.LyricsTransportControls
import androidx.compose.runtime.rememberCoroutineScope
import adnsson.musicplayer.data.lyrics.LyricLine
import adnsson.musicplayer.data.lyrics.saveLyricsToTag
import adnsson.musicplayer.model.LyricSettings
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.detail.DetailBackdrop
import adnsson.musicplayer.ui.components.lyrics.LyricCandidate
import adnsson.musicplayer.ui.components.lyrics.LyricsEmptyState
import adnsson.musicplayer.ui.components.lyrics.LyricsHeader
import adnsson.musicplayer.ui.components.lyrics.SyncedLyricsList
import adnsson.musicplayer.ui.components.lyrics.lyricsSwipeGesture
import adnsson.musicplayer.ui.components.lyrics.rememberLyricsSearchState
import adnsson.musicplayer.ui.components.sheet.LyricsPreviewSheet
import adnsson.musicplayer.ui.components.sheet.LyricsProviderSheet
import adnsson.musicplayer.ui.theme.Dimens
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsScreen(
    song: Song,
    dominantColor: Color,
    lyricLines: List<LyricLine>,
    lyricSettings: LyricSettings,
    positionMs: Long,
    onSeekMs: (Long) -> Unit,
    onOpenLyricSettings: () -> Unit,
    onClose: () -> Unit,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    isPlaying: Boolean = true,
    carouselPageOffset: Animatable<Float, AnimationVector1D>? = null,
    carouselStepPx: Float = 0f
) {
    val view = LocalView.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = LocalSeekPlayer.current

    var visibleLyricLines by remember(song.id) { mutableStateOf(lyricLines) }
    LaunchedEffect(lyricLines) {
        if (lyricLines.isNotEmpty()) visibleLyricLines = lyricLines
    }

    val search = rememberLyricsSearchState(song)
    var showOnlineLyrics by remember { mutableStateOf(false) }
    var previewCandidate by remember(song.id) { mutableStateOf<LyricCandidate?>(null) }
    var savingTag by remember { mutableStateOf(false) }

    val isLyricsPageVisible by remember(carouselPageOffset) {
        derivedStateOf { carouselPageOffset == null || carouselPageOffset.value > 1.5f }
    }
    val shouldKeepScreenOn = lyricSettings.keepScreenOn && isLyricsPageVisible

    DisposableEffect(view, shouldKeepScreenOn) {
        view.keepScreenOn = shouldKeepScreenOn
        onDispose {
            view.keepScreenOn = false
        }
    }

    val isSynced = remember(visibleLyricLines) { visibleLyricLines.any { it.timestampMs != null } }

    var smoothPositionMs by remember { mutableLongStateOf(positionMs) }
    val positionProvider: () -> Long = remember { { smoothPositionMs } }

    LaunchedEffect(positionMs, isPlaying, isSynced, isLyricsPageVisible) {
        smoothPositionMs = positionMs
        if (!isPlaying || !isSynced || !isLyricsPageVisible) return@LaunchedEffect
        val anchorNanos = System.nanoTime()
        while (true) {
            withFrameNanos { now ->
                val elapsedMs = ((now - anchorNanos) / 1_000_000L)
                    .coerceIn(0L, MAX_EXTRAPOLATION_MS)
                smoothPositionMs = positionMs + elapsedMs
            }
        }
    }

    val activeLineIndex by remember(visibleLyricLines, isSynced) {
        derivedStateOf {
            if (!isSynced) -1
            else visibleLyricLines.indexOfLast { (it.timestampMs ?: Long.MAX_VALUE) <= smoothPositionMs }
        }
    }

    fun applyLyrics(selected: LyricCandidate) {
        scope.launch {
            savingTag = true
            visibleLyricLines = selected.parsedLines
            val write = suspend { withContext(Dispatchers.IO) { saveLyricsToTag(context, song, selected.raw) } }
            val saved = player?.withFilesReleased(setOf(song.id), write) ?: write()
            savingTag = false
            previewCandidate = null
            showOnlineLyrics = false
            Toast.makeText(
                context,
                context.getString(
                    if (saved) R.string.lyrics_saved_to_tag else R.string.lyrics_save_tag_failed
                ),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .lyricsSwipeGesture(carouselPageOffset, carouselStepPx, scope, onClose)
    ) {
        DetailBackdrop(model = song.albumArtUri, collapseFraction = { 0f })

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = Dimens.Space24, vertical = Dimens.Space14)
        ) {
            LyricsHeader(song = song, onOpenSettings = onOpenLyricSettings)
            Spacer(modifier = Modifier.height(Dimens.Space12))

            if (visibleLyricLines.isEmpty()) {
                LyricsEmptyState(
                    searching = search.isScanning,
                    onSearch = { showOnlineLyrics = true }
                )
            } else {
                SyncedLyricsList(
                    songId = song.id,
                    lines = visibleLyricLines,
                    isSynced = isSynced,
                    activeLineIndex = activeLineIndex,
                    positionProvider = positionProvider,
                    lyricSettings = lyricSettings,
                    onSeekMs = onSeekMs
                )
            }
        }

        if (lyricSettings.showPlaybackControls) {
            LyricsTransportControls(
                isPlaying = isPlaying,
                onPrev = onPrev,
                onPlayPause = onPlayPause,
                onNext = onNext,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = Dimens.Space16)
            )
        }
    }

    if (showOnlineLyrics) {
        LyricsProviderSheet(
            search = search,
            enabled = !savingTag,
            onSelect = { previewCandidate = it },
            onDismiss = {
                showOnlineLyrics = false
                previewCandidate = null
            }
        )
    }

    previewCandidate?.let { selected ->
        LyricsPreviewSheet(
            selected = selected,
            enabled = !savingTag,
            onApply = { applyLyrics(selected) },
            onDismiss = { previewCandidate = null }
        )
    }
}

private const val MAX_EXTRAPOLATION_MS = 1200L
