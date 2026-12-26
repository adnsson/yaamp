package adnsson.musicplayer.ui.screens.detail

import adnsson.musicplayer.data.lyrics.LyricsRevision
import adnsson.musicplayer.R
import adnsson.musicplayer.data.artwork.ArtworkResolver
import adnsson.musicplayer.data.audio.SongTagReader
import adnsson.musicplayer.data.lyrics.LyricLine
import adnsson.musicplayer.data.repository.AudioRepository
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.detail.DetailBackdrop
import adnsson.musicplayer.ui.components.detail.DetailBarButton
import adnsson.musicplayer.ui.components.detail.DetailTopBar
import adnsson.musicplayer.ui.components.detail.SongAddActionsSheet
import adnsson.musicplayer.ui.components.detail.SongDetailAudioFileSection
import adnsson.musicplayer.ui.components.detail.SongDetailHero
import adnsson.musicplayer.ui.components.detail.SongDetailLyricsSection
import adnsson.musicplayer.ui.components.detail.SongDetailMetadataSection
import adnsson.musicplayer.ui.components.detail.SongMoreActionsSheet
import adnsson.musicplayer.ui.components.detail.rememberDetailCollapse
import adnsson.musicplayer.ui.components.scroll.scrollableRoundedPanel
import adnsson.musicplayer.ui.dialogs.DeleteSongsDialog
import adnsson.musicplayer.ui.overlays.TagEditorOverlay
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.formatDuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SongDetailScreen(
    song: Song,
    repository: AudioRepository,
    isFavorite: Boolean,
    hasMiniPlayer: Boolean = false,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenArtist: ((String) -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onDeleteSong: (() -> Unit)? = null,
    onTagsSaved: (List<Song>) -> Unit = {}
) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val backgroundCoverUri = song.albumArtUri

    var specs by remember(song.id) { mutableStateOf(Triple(song.formatLabel, "—", "—")) }
    var readableTags by remember(song.id) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var lyricLines by remember(song.id) { mutableStateOf<List<LyricLine>?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var showTagEditor by remember { mutableStateOf(false) }

    LaunchedEffect(song.id, song.filePath, LyricsRevision.value) {
        readableTags = withContext(Dispatchers.IO) {
            val file = java.io.File(song.filePath)
            if (file.isFile && file.canRead()) {
                SongTagReader.read(file)?.entries.orEmpty()
                    .filter { it.key.isNotBlank() && it.value.isNotBlank() }
                    .map { it.key to it.value.trim() }
            } else emptyList()
        }

        val newSpecs = withContext(Dispatchers.IO) {
            repository.extractAudioSpecs(song)
        }
        if (newSpecs != specs) {
            specs = newSpecs
        }

        delay(120)
        val newLyrics = withContext(Dispatchers.IO) {
            repository.loadParsedLyrics(song)
        }
        lyricLines = newLyrics
    }

    val listState = rememberLazyListState()
    val collapse = rememberDetailCollapse(listState)
    val collapseFraction by collapse.fraction
    val topBarAlpha by collapse.topBarAlpha

    val bitrateLabel = remember(song.bitrate, song.sizeBytes, song.durationMs) {
        val kbps = when {
            song.bitrate > 0 -> song.bitrate / 1000
            song.durationMs > 0L && song.sizeBytes > 0L -> {
                ((song.sizeBytes * 8.0) / (song.durationMs / 1000.0) / 1000.0).toInt()
            }
            else -> 0
        }
        if (kbps > 0) String.format(Locale.US, "%,d kbps", kbps) else null
    }

    val formatSummary = remember(specs.first, bitrateLabel, song.durationMs) {
        buildList {
            add(specs.first.ifBlank { song.formatLabel })
            if (bitrateLabel != null) add(bitrateLabel)
            add(formatDuration(song.durationMs))
        }.joinToString(" • ")
    }

    val fileSizeText = remember(song.sizeBytes) {
        if (song.sizeBytes > 0L) {
            String.format(Locale.US, "%.1f MB", song.sizeBytes / (1024.0 * 1024.0))
        } else {
            "—"
        }
    }

    val dateAddedText = remember(song.dateAddedSeconds) {
        if (song.dateAddedSeconds > 0L) {
            val fmt = DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault())
            fmt.format(Date(song.dateAddedSeconds * 1000L))
        } else {
            null
        }
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPadding = (if (hasMiniPlayer) 108.dp else Dimens.Space32) + navBarBottom

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceColor)
    ) {
        DetailBackdrop(backgroundCoverUri) { collapseFraction }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = 64.dp,
                bottom = bottomPadding,
                start = Dimens.Space16,
                end = Dimens.Space16
            ),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space16),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .scrollableRoundedPanel(listState)
        ) {
            item(key = "hero") {
                SongDetailHero(
                    song = song,
                    formatSummary = formatSummary,
                    collapseFraction = collapseFraction,
                    onOpenArtist = onOpenArtist,
                    onEdit = { showTagEditor = true },
                    onPlay = onPlay,
                    onAdd = { showAddSheet = true }
                )
            }

            // Awal panel permukaan (seperti detail album): konten di bawahnya tidak lagi di atas backdrop blur
            item(key = "panel_start") {
                Spacer(modifier = Modifier.height(Dimens.Space4))
            }

            item(key = "metadata_release") {
                SongDetailMetadataSection(song, readableTags, dateAddedText)
            }

            item(key = "audio_file_info") {
                SongDetailAudioFileSection(song, specs, bitrateLabel, fileSizeText)
            }

            item(key = "lyrics") {
                SongDetailLyricsSection(lyricLines)
            }
        }

        DetailTopBar(
            title = song.title,
            subtitle = song.artist,
            alpha = topBarAlpha,
            navigation = {
                DetailBarButton(
                    Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back_desc), topBarAlpha,
                    onClick = onBack
                )
            },
            actions = {
                DetailBarButton(
                    Icons.Rounded.MoreVert, stringResource(R.string.more_options_desc), topBarAlpha
                ) { showMoreSheet = true }
            }
        )
    }

    if (showAddSheet) {
        SongAddActionsSheet(
            title = song.title,
            isFavorite = isFavorite,
            onToggleFavorite = onToggleFavorite,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onAddToPlaylist = onAddToPlaylist,
            onDismiss = { showAddSheet = false }
        )
    }

    if (showMoreSheet) {
        SongMoreActionsSheet(
            title = song.title,
            canDelete = onDeleteSong != null,
            onRequestDelete = { showDeleteConfirmation = true },
            onDismiss = { showMoreSheet = false }
        )
    }

    if (showDeleteConfirmation && onDeleteSong != null) {
        DeleteSongsDialog(
            count = 1,
            onDismiss = { showDeleteConfirmation = false },
            onConfirm = {
                showDeleteConfirmation = false
                onDeleteSong()
            }
        )
    }

    if (showTagEditor) {
        TagEditorOverlay(
            songs = remember(song.id) { listOf(song) },
            repository = repository,
            onDismiss = { showTagEditor = false },
            onSaved = { saved ->
                saved.forEach { ArtworkResolver.invalidateAlbum(it.albumId) }
                onTagsSaved(saved)
            }
        )
    }
}
