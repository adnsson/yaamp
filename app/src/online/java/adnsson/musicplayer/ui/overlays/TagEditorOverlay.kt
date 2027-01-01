package adnsson.musicplayer.ui.overlays

import adnsson.musicplayer.ui.components.player.LocalSeekPlayer
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.material.icons.rounded.ContentCopy
import adnsson.musicplayer.R
import adnsson.musicplayer.data.artwork.FullCover
import adnsson.musicplayer.data.artwork.loadFullCover
import adnsson.musicplayer.data.artwork.resolveArtworkPayload
import adnsson.musicplayer.data.artwork.saveCoverToGallery
import adnsson.musicplayer.data.audio.SongTagReader
import adnsson.musicplayer.data.audio.TagKeys
import adnsson.musicplayer.data.audio.TagSaveStatus
import adnsson.musicplayer.data.audio.renameSongFile
import adnsson.musicplayer.data.metadata.EditableMetadata
import adnsson.musicplayer.data.metadata.fetchAllProvidersMetadata
import adnsson.musicplayer.data.repository.AudioRepository
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.animation.SlideInOverlay
import adnsson.musicplayer.ui.components.artwork.CoverViewerDialog
import adnsson.musicplayer.ui.components.detail.DetailBackdrop
import adnsson.musicplayer.ui.components.detail.DetailBarButton
import adnsson.musicplayer.ui.components.detail.DetailTopBar
import adnsson.musicplayer.ui.components.dialog.ExpressiveDiscardDialog
import adnsson.musicplayer.ui.components.feedback.ExpressiveLoadingIndicator
import adnsson.musicplayer.ui.components.lyrics.LyricCandidate
import adnsson.musicplayer.ui.components.lyrics.rememberLyricsSearchState
import adnsson.musicplayer.ui.components.sheet.LyricsPreviewSheet
import adnsson.musicplayer.ui.components.sheet.LyricsProviderSheet
import adnsson.musicplayer.ui.components.tag.ARTWORK_UI_KEY
import adnsson.musicplayer.ui.components.tag.TagAccessDialog
import adnsson.musicplayer.ui.components.tag.tagEditorItems
import adnsson.musicplayer.ui.components.tag.TagEditorMenuSheet
import adnsson.musicplayer.ui.components.tag.TagFieldState
import adnsson.musicplayer.ui.components.tag.TagHeroHeader
import adnsson.musicplayer.ui.components.tag.collectTagChanges
import adnsson.musicplayer.ui.components.tag.fillTagFields
import adnsson.musicplayer.util.showToast
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TagEditorOverlay(
    songs: List<Song>,
    repository: AudioRepository?,
    onDismiss: () -> Unit,
    onSaved: (List<Song>) -> Unit = {}
) {
    if (songs.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    SlideInOverlay(visible = true, onDismiss = onDismiss) { requestClose ->
        TagEditorContent(
            songs = songs,
            repository = repository,
            closeOverlay = requestClose,
            backTrigger = 0,
            onSaved = onSaved
        )
    }
}


@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun TagEditorContent(
    songs: List<Song>,
    repository: AudioRepository?,
    closeOverlay: () -> Unit,
    backTrigger: Int = 0,
    onSaved: (List<Song>) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val player = LocalSeekPlayer.current
    val isBatch = songs.size > 1
    val primary = songs.first()
    val songsKey = remember(songs) { songs.joinToString(",") { "${it.id}:${it.filePath}" } }
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val isDarkSurface = surfaceColor.luminance() < 0.5f
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var container by remember { mutableStateOf(primary.formatLabel) }
    var writable by remember { mutableStateOf(false) }
    var hasArtwork by remember { mutableStateOf(false) }
    val mainFields = remember { mutableStateMapOf<String, TagFieldState>() }
    val extraFields = remember { mutableStateListOf<TagFieldState>() }
    var selectedArtworkModel by remember(primary.id) { mutableStateOf<Any?>(primary.albumArtUri) }
    var selectedCoverId by remember { mutableStateOf<String?>(null) }
    var showDiscard by remember { mutableStateOf(false) }
    var showAccessDialog by remember { mutableStateOf(false) }
    var showMenuSheet by remember { mutableStateOf(false) }
    var manualEdit by remember { mutableStateOf(false) }
    var renameAfterSave by remember { mutableStateOf(false) }
    var renamePattern by remember { mutableIntStateOf(0) } // 0 = artist-title, 1 = title-artist
    var showAdvanced by remember { mutableStateOf(false) }
    var showCoverViewer by remember { mutableStateOf(false) }
    var viewerCover by remember { mutableStateOf<FullCover?>(null) }
    var viewerLoading by remember { mutableStateOf(false) }
    var showLyricsFetchSheet by remember { mutableStateOf(false) }
    var lyricsPreview by remember { mutableStateOf<LyricCandidate?>(null) }
    val lyricsSearch = rememberLyricsSearchState(primary)
    var matches by remember { mutableStateOf<List<EditableMetadata>>(emptyList()) }
    var activeMatchIndex by remember { mutableIntStateOf(0) }
    var matchLoading by remember { mutableStateOf(false) }
    var matchExpanded by remember { mutableStateOf(false) }
    var matchApplied by remember { mutableStateOf(false) }
    var fetchNonce by remember { mutableIntStateOf(0) }
    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedArtworkModel = uri
            selectedCoverId = "gallery:$uri"
            manualEdit = true
            mainFields[ARTWORK_UI_KEY]?.let { field ->
                if (!field.readOnly) field.value = uri.toString()
            }
        }
    }
    val backgroundCoverUri = remember(selectedArtworkModel, primary.albumArtUri) {
        (selectedArtworkModel as? Uri) ?: primary.albumArtUri
    }
    LaunchedEffect(songsKey, repository) {
        loading = true
        val datas = withContext(Dispatchers.IO) {
            songs.map { s -> repository?.readSongTags(s) ?: SongTagReader.fallbackFromSong(s) }
        }
        val allWritable = datas.all { it.writable }
        writable = allWritable
        container = datas.first().container
        hasArtwork = datas.any { it.hasArtwork }
        fillTagFields(datas, isBatch, allWritable, mainFields, extraFields)
        loading = false
    }
    LaunchedEffect(loading, fetchNonce) {
        if (loading) return@LaunchedEffect
        matchLoading = true
        matchApplied = false
        matchExpanded = false
        activeMatchIndex = 0
        val artistQ = mainFields[TagKeys.ARTIST]?.original.orEmpty().ifBlank { primary.artist }
        val titleQ = mainFields[TagKeys.TITLE]?.original.orEmpty().ifBlank { primary.title }
        val albumQ = mainFields[TagKeys.ALBUM]?.original.orEmpty().ifBlank { primary.album }
        val query = if (isBatch) "$albumQ $artistQ".trim() else "$titleQ $artistQ".trim()
        matches = fetchAllProvidersMetadata(
            query = query,
            targetTitle = if (isBatch) "" else titleQ,
            targetArtist = artistQ,
            isAlbum = isBatch
        )
        matchLoading = false
    }
    val coverCandidates = remember(matches, primary.albumArtUri) {
        val seen = LinkedHashSet<String>()
        buildList {
            matches.forEach { m ->
                val url = m.artworkUrl?.trim().orEmpty()
                if (url.isNotBlank() && seen.add(url)) add(url)
            }
        }
    }
    val changedCount = mainFields
        .filterKeys { it != ARTWORK_UI_KEY }
        .values.count { it.dirty && !it.readOnly } +
        extraFields.count { it.dirty && !it.readOnly }
    fun requestClose() {
        if (saving) return
        if (changedCount > 0 || selectedCoverId != null) showDiscard = true else closeOverlay()
    }
    fun revertAll() {
        mainFields.values.forEach { it.value = it.original }
        extraFields.forEach { it.value = it.original }
        selectedArtworkModel = primary.albumArtUri
        selectedCoverId = null
        matchApplied = false
    }
    fun save() {
        if (saving || loading) return
        val changes = collectTagChanges(mainFields, extraFields)
        scope.launch {
            saving = true
            val artworkPayload = if (selectedCoverId != null) {
                resolveArtworkPayload(context, selectedArtworkModel)
            } else {
                null
            }
            if (selectedCoverId != null && artworkPayload == null) {
                saving = false
                context.showToast(context.getString(R.string.tag_toast_partial))
                return@launch
            }
            if (changes.isEmpty() && artworkPayload == null) {
                saving = false
                context.showToast(context.getString(R.string.tag_toast_no_changes))
                closeOverlay()
                return@launch
            }
            val write = suspend {
                withContext(Dispatchers.IO) {
                    songs.map { s ->
                        repository?.writeSongTags(s, changes, artworkPayload) ?: TagSaveStatus.FAILED
                    }
                }
            }
            val statuses = player?.withFilesReleased(songs.map { it.id }.toSet(), write) ?: write()
            val renameFailures = if (renameAfterSave) {
    withContext(Dispatchers.IO) {
        songs.zip(statuses).count { (song, status) ->
            status == TagSaveStatus.SAVED &&
                !renameSongFile(context, song, changes, renamePattern)
        }
    }
} else {
    0
}

            saving = false
            if (renameFailures > 0) {
                context.showToast(context.getString(R.string.tag_rename_failed, renameFailures))
            }
            val savedCount = statuses.count { it == TagSaveStatus.SAVED }
            when {
                statuses.all { it == TagSaveStatus.SAVED } -> {
                    context.showToast(context.getString(R.string.tag_toast_saved))
                    onSaved(songs)
                    closeOverlay()
                }
                statuses.any { it == TagSaveStatus.NO_ACCESS } && savedCount == 0 -> {
                    showAccessDialog = true
                }
                statuses.all { it == TagSaveStatus.BASIC_ONLY } && artworkPayload == null -> {
                    context.showToast(context.getString(R.string.tag_toast_basic_only, container))
                    onSaved(songs)
                    closeOverlay()
                }
                savedCount > 0 -> {
                    context.showToast(context.getString(R.string.tag_toast_partial))
                    onSaved(songs)
                    closeOverlay()
                }
                else -> context.showToast(context.getString(R.string.tag_toast_partial))
            }
        }
    }
    fun applyCoverUrl(url: String) {
        selectedArtworkModel = url
        selectedCoverId = url
        mainFields[ARTWORK_UI_KEY]?.let { field ->
            if (!field.readOnly) field.value = url
        }
        manualEdit = true
    }
    fun applyMatch(f: EditableMetadata) {
        fun set(key: String, v: String) {
            if (v.isNotBlank()) mainFields[key]?.let { if (!it.readOnly) it.value = v }
        }
        if (!isBatch) set(TagKeys.TITLE, f.title)
        set(TagKeys.ARTIST, f.artist)
        set(TagKeys.ALBUM, f.album)
        set(TagKeys.ALBUMARTIST, f.albumArtist)
        set(TagKeys.GENRE, f.genre)
        set(TagKeys.DATE, f.year)
        if (!isBatch) set(TagKeys.TRACKNUMBER, f.trackNumber)
        f.artworkUrl?.takeIf { it.isNotBlank() }?.let { applyCoverUrl(it) }
        matchApplied = true
        manualEdit = true
    }
    BackHandler(enabled = !saving && (changedCount > 0 || selectedCoverId != null)) {
        showDiscard = true
    }
    LaunchedEffect(backTrigger) {
        if (backTrigger > 0) requestClose()
    }
    val listState = rememberLazyListState()
    val collapseRangePx = remember(density) { with(density) { 420.dp.toPx() } }
    val collapseFraction by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / collapseRangePx).coerceIn(0f, 1f)
        }
    }
    val topBarAlpha by remember {
        derivedStateOf { ((collapseFraction - 0.35f) / 0.50f).coerceIn(0f, 1f) }
    }
    val showAppBarTitle by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || collapseFraction > 0.72f }
    }
    LaunchedEffect(showCoverViewer, selectedArtworkModel, selectedCoverId) {
        if (!showCoverViewer) {
            viewerCover = null
            return@LaunchedEffect
        }
        viewerLoading = true
        viewerCover = null
        viewerCover = loadFullCover(
            context = context,
            model = selectedArtworkModel,
            song = primary,
            fromEmbedded = selectedCoverId == null
        )
        viewerLoading = false
    }
    fun downloadCover() {
        val cover = viewerCover ?: return
        val name = listOf(primary.artist, primary.album)
            .filter { it.isNotBlank() }
            .joinToString(" - ")
        scope.launch {
            val ok = withContext(Dispatchers.IO) { saveCoverToGallery(context, cover, name) }
            context.showToast(
                context.getString(if (ok) R.string.tag_cover_saved else R.string.tag_cover_save_failed)
            )
        }
    }
    val liveTitle = if (isBatch) {
        primary.album
    } else {
        mainFields[TagKeys.TITLE]?.value?.takeIf { it.isNotBlank() } ?: primary.title
    }
    val liveArtist = mainFields[TagKeys.ARTIST]?.value?.takeIf { it.isNotBlank() } ?: primary.artist
    val bestMatch = matches.getOrNull(activeMatchIndex) ?: matches.firstOrNull()
    val formColor = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceColor)
    ) {
        DetailBackdrop(model = backgroundCoverUri, collapseFraction = { collapseFraction })
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 64.dp, bottom = 0.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                // Warna panel diteruskan sampai bawah layar walau isinya pendek.
                .drawBehind {
                    val layout = listState.layoutInfo
                    val last = layout.visibleItemsInfo.lastOrNull()
                    if (last?.key == "form_bottom") {
                        val top = (last.offset + last.size - layout.viewportStartOffset).toFloat()
                        if (top < size.height) {
                            drawRect(formColor, Offset(0f, top), Size(size.width, size.height - top))
                        }
                    }
                }
        ) {
            item(key = "hero") {
                TagHeroHeader(
                    artworkModel = selectedArtworkModel,
                    title = liveTitle,
                    artist = liveArtist,
                    container = container,
                    song = primary,
                    songCount = songs.size,
                    hasArtwork = hasArtwork || selectedCoverId != null,
                    collapseFraction = { collapseFraction },
                    onOpenCover = { showCoverViewer = true },
                    onPickCover = { galleryPicker.launch("image/*") }
                )
            }
            tagEditorItems(
                containerColor = formColor,
                bestMatch = bestMatch,
                matches = matches,
                activeMatchIndex = activeMatchIndex,
                matchLoading = matchLoading,
                matchExpanded = matchExpanded,
                matchApplied = matchApplied,
                onToggleMatchExpanded = { matchExpanded = !matchExpanded },
                onApplyMatch = { applyMatch(it) },
                onSelectMatch = { index, item ->
                    activeMatchIndex = index
                    applyMatch(item)
                },
                onRefetch = { fetchNonce++ },
                fallbackArtwork = primary.albumArtUri,
                renameAfterSave = renameAfterSave,
                onRenameAfterSaveChange = { renameAfterSave = it },
                renamePattern = renamePattern,
                onRenamePatternChange = { renamePattern = it },
                loading = loading,
                saving = saving,
                writable = writable,
                isBatch = isBatch,
                container = container,
                changedCount = changedCount,
                manualEdit = manualEdit,
                onToggleManualEdit = { manualEdit = !manualEdit },
                showAdvanced = showAdvanced,
                onToggleAdvanced = { showAdvanced = !showAdvanced },
                mainFields = mainFields,
                extraFields = extraFields,
                lyricsScanning = lyricsSearch.isScanning,
                onSearchLyrics = {
                    lyricsSearch.reset()
                    lyricsPreview = null
                    showLyricsFetchSheet = true
                },
                coverCandidates = coverCandidates,
                selectedCoverId = selectedCoverId,
                onSelectCover = { applyCoverUrl(it) }
            )
        }
        if (loading || saving || matchLoading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
            )
        }
        // Alpha top bar berubah tiap frame saat scroll; dibaca di scope sendiri agar editor tidak ikut recompose.
        DeferredRead {
            DetailTopBar(
                title = liveTitle,
                alpha = topBarAlpha,
                showTitle = showAppBarTitle,
                navigation = {
                    DetailBarButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.tag_back),
                        barAlpha = topBarAlpha,
                        onClick = { requestClose() }
                    )
                },
                actions = {
                    DetailBarButton(
                        icon = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.more_options_desc),
                        barAlpha = topBarAlpha,
                        onClick = { showMenuSheet = true }
                    )
                }
            )
        }
        ExtendedFloatingActionButton(
            onClick = { save() },
            icon = {
                if (saving) {
                    ExpressiveLoadingIndicator(
                        size = 22.dp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else {
                    Icon(Icons.Rounded.Check, contentDescription = null)
                }
            },
            text = { Text(stringResource(if (saving) R.string.tag_saving else R.string.tag_save)) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
                .padding(end = 20.dp, bottom = 86.dp)
        )
    }
    if (showLyricsFetchSheet) {
        LyricsProviderSheet(
            search = lyricsSearch,
            canDismiss = !lyricsSearch.isScanning,
            onSelect = { lyricsPreview = it },
            onDismiss = { showLyricsFetchSheet = false }
        )
    }
    lyricsPreview?.let { selected ->
        LyricsPreviewSheet(
            selected = selected,
            showRaw = true,
            applyLabel = stringResource(R.string.lyrics_copy_to_field),
            applyIcon = Icons.Rounded.ContentCopy,
            onDismiss = { lyricsPreview = null },
            onApply = {
                extraFields.firstOrNull { it.key == TagKeys.LYRICS }?.value = selected.raw
                lyricsPreview = null
                showLyricsFetchSheet = false
                context.showToast(context.getString(R.string.lyrics_added_to_tag))
            }
        )
    }
    if (showMenuSheet) {
        TagEditorMenuSheet(
            title = liveTitle,
            canRevert = changedCount > 0 || selectedCoverId != null,
            onRefetch = { fetchNonce++ },
            onRevertAll = { revertAll() },
            onDismiss = { showMenuSheet = false }
        )
    }
    if (showAccessDialog) {
        TagAccessDialog(onDismiss = { showAccessDialog = false })
    }
    if (showCoverViewer) {
        CoverViewerDialog(
            cover = viewerCover,
            loading = viewerLoading,
            onDownload = { downloadCover() },
            onDismiss = { showCoverViewer = false }
        )
    }
    if (showDiscard) {
        val discardCount = if (changedCount > 0) changedCount else 1
        ExpressiveDiscardDialog(
            count = discardCount,
            onDiscard = {
                showDiscard = false
                closeOverlay()
            },
            onKeepEditing = { showDiscard = false }
        )
    }
}

@Composable
private fun DeferredRead(content: @Composable () -> Unit) = content()
