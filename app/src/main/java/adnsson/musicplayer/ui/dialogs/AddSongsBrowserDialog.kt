package adnsson.musicplayer.ui.dialogs

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import adnsson.musicplayer.R
import adnsson.musicplayer.data.audio.startsWith
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.animation.AppSlideTokens
import adnsson.musicplayer.ui.components.buttons.MultiIconPillGroup
import adnsson.musicplayer.ui.components.buttons.PillIconAction
import adnsson.musicplayer.ui.components.dialog.AddSongBrowseCategory
import adnsson.musicplayer.ui.components.dialog.FolderOrGroupRow
import adnsson.musicplayer.ui.components.dialog.SelectableSongRow
import adnsson.musicplayer.ui.components.dialog.SongBrowserGroup
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import adnsson.musicplayer.util.NaturalTitleComparator
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.Locale
import kotlinx.coroutines.launch

private const val FALLBACK_FOLDER_PATH = "Internal Storage"

private data class BrowserNavState(
    val category: AddSongBrowseCategory,
    val folderPath: String?,
    val groupKey: String?
)

private val CATEGORY_DISPLAY_ORDER = listOf(
    AddSongBrowseCategory.SONGS,
    AddSongBrowseCategory.FOLDER,
    AddSongBrowseCategory.ARTIST,
    AddSongBrowseCategory.ALBUM,
    AddSongBrowseCategory.GENRE,
    AddSongBrowseCategory.YEAR
)

private fun normalizeForSearch(text: String): String =
    java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase(Locale.ROOT)
        .trim()

private fun matchesQuery(haystack: String, tokens: List<String>): Boolean =
    tokens.isEmpty() || tokens.all { haystack.contains(it) }

private fun normalizeDirPath(filePath: String): String {
    val normalized = filePath.replace('\\', '/')
    val parent = normalized.substringBeforeLast('/', "")
    return parent.ifBlank { FALLBACK_FOLDER_PATH }
}

private fun extractStorageRoot(normalizedDirPath: String): String {
    if (normalizedDirPath == "/storage/emulated/0" || normalizedDirPath.startsWith("/storage/emulated/0/")) {
        return "/storage/emulated/0"
    }
    if (normalizedDirPath.startsWith("/storage/")) {
        val parts = normalizedDirPath.removePrefix("/storage/").split('/')
        val volume = parts.firstOrNull().orEmpty()
        if (volume.isNotEmpty() && volume != "emulated" && volume != "self") {
            return "/storage/$volume"
        }
    }
    val segments = normalizedDirPath.trimStart('/').split('/')
    return if (segments.isNotEmpty() && segments[0].isNotEmpty()) {
        "/${segments[0]}"
    } else {
        FALLBACK_FOLDER_PATH
    }
}

private fun formatFolderDisplayName(path: String, internalStorageLabel: String): String = when (path) {
    "/storage/emulated/0", "/sdcard", FALLBACK_FOLDER_PATH -> internalStorageLabel
    else -> File(path).name.ifBlank { path }
}

private fun songsUnderFolder(
    folderPath: String,
    sortedAllSongs: List<Song>,
    songDirMap: Map<Long, String>
): List<Song> = sortedAllSongs.filter { song ->
    val dir = songDirMap[song.id] ?: FALLBACK_FOLDER_PATH
    dir == folderPath || dir.startsWith("$folderPath/")
}

private fun buildSubfolders(
    folderPath: String,
    songsUnderFolder: List<Song>,
    songDirMap: Map<Long, String>,
    ctx: Context
): List<SongBrowserGroup> {
    val prefix = "$folderPath/"
    return songsUnderFolder
        .mapNotNull { song ->
            val dir = songDirMap[song.id] ?: FALLBACK_FOLDER_PATH
            if (dir.startsWith(prefix)) {
                val childName = dir.removePrefix(prefix).substringBefore('/')
                if (childName.isNotEmpty()) "$folderPath/$childName" to song else null
            } else {
                null
            }
        }
        .groupBy({ it.first }, { it.second })
        .map { (childPath, songs) ->
            val childName = File(childPath).name.ifBlank { childPath }
            SongBrowserGroup(
                key = childPath,
                title = childName,
                subtitle = ctx.getString(R.string.songs_path_format, songs.size, childPath),
                coverUri = songs.firstOrNull()?.albumArtUri,
                songs = songs,
                searchText = normalizeForSearch("$childName $childPath")
            )
        }
        .sortedWith { a, b -> NaturalTitleComparator.compare(a.title, b.title) }
}

private fun rowPosition(index: Int, size: Int): GroupPosition = when {
    size <= 1 -> GroupPosition.SINGLE
    index == 0 -> GroupPosition.TOP
    index == size - 1 -> GroupPosition.BOTTOM
    else -> GroupPosition.MIDDLE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSongsBrowserDialog(
    playlistName: String,
    existingTrackIds: Set<Long>,
    allSongs: List<Song>,
    onDismiss: () -> Unit,
    onConfirmAdd: (List<Long>) -> Unit,
    isCreateMode: Boolean = false
) {
    var selectedCategory by remember { mutableStateOf(AddSongBrowseCategory.SONGS) }
    var openedGroupKey by remember { mutableStateOf<String?>(null) }
    var currentFolderPath by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    val closeSearch = {
        searchOpen = false
        query = ""
    }
    val selectedIds = remember { mutableStateListOf<Long>() }

    val ctx = LocalContext.current
    val internalStorageLabel = stringResource(R.string.internal_storage)
    val unknownGenreLabel = stringResource(R.string.unknown_genre)
    val unknownYearLabel = stringResource(R.string.unknown_year)

    val sortedAllSongs = remember(allSongs) {
        allSongs.sortedWith { a, b -> NaturalTitleComparator.compare(a.title, b.title) }
    }

    val songDirMap = remember(sortedAllSongs) {
        HashMap<Long, String>(sortedAllSongs.size * 2).also { map ->
            sortedAllSongs.forEach { map[it.id] = normalizeDirPath(it.filePath) }
        }
    }

    val rootFolderGroups = remember(sortedAllSongs, songDirMap, internalStorageLabel) {
        sortedAllSongs.groupBy { song ->
            extractStorageRoot(songDirMap[song.id] ?: FALLBACK_FOLDER_PATH)
        }.map { (rootPath, songs) ->
            val title = formatFolderDisplayName(rootPath, internalStorageLabel)
            SongBrowserGroup(
                key = rootPath,
                title = title,
                subtitle = ctx.getString(R.string.songs_path_format, songs.size, rootPath),
                coverUri = songs.firstOrNull()?.albumArtUri,
                songs = songs,
                searchText = normalizeForSearch("$title $rootPath")
            )
        }.sortedWith { a, b -> NaturalTitleComparator.compare(a.title, b.title) }
    }

    // Semua folder berisi lagu (termasuk induknya, tanpa root penyimpanan) untuk pencarian.
    val allFolderGroups = remember(sortedAllSongs, songDirMap) {
        val byFolder = HashMap<String, MutableList<Song>>()
        sortedAllSongs.forEach { song ->
            var path = songDirMap[song.id] ?: FALLBACK_FOLDER_PATH
            val root = extractStorageRoot(path)
            while (path.length > root.length) {
                byFolder.getOrPut(path) { mutableListOf() }.add(song)
                path = path.substringBeforeLast('/')
            }
        }
        byFolder.map { (path, songs) ->
            val folderName = File(path).name.ifBlank { path }
            SongBrowserGroup(
                key = path,
                title = folderName,
                subtitle = ctx.getString(R.string.songs_path_format, songs.size, path),
                coverUri = songs.firstOrNull()?.albumArtUri,
                songs = songs,
                searchText = normalizeForSearch(folderName)
            )
        }.sortedBy { it.title.lowercase() }
    }

    val songsUnderCurrentFolder = remember(currentFolderPath, sortedAllSongs, songDirMap) {
        val cur = currentFolderPath ?: return@remember emptyList()
        songsUnderFolder(cur, sortedAllSongs, songDirMap)
    }

    val currentDirectSongs = remember(currentFolderPath, songsUnderCurrentFolder, songDirMap) {
        val cur = currentFolderPath ?: return@remember emptyList()
        songsUnderCurrentFolder.filter { song ->
            (songDirMap[song.id] ?: FALLBACK_FOLDER_PATH) == cur
        }
    }

    val artistGroups = remember(sortedAllSongs) {
        sortedAllSongs
            .flatMap { song -> song.artistNames.map { it to song } }
            .groupBy({ it.first }, { it.second })
            .map { (artist, rawSongs) ->
                val songs = rawSongs.distinctBy { it.id }
                val albumCount = songs.map { it.albumId }.distinct().size
                SongBrowserGroup(
                    key = "artist_$artist",
                    title = artist,
                    subtitle = ctx.getString(R.string.albums_songs_format, albumCount, songs.size),
                    coverUri = songs.firstOrNull()?.albumArtUri,
                    songs = songs,
                    searchText = normalizeForSearch(artist)
                )
            }.sortedWith { a, b -> NaturalTitleComparator.compare(a.title, b.title) }
    }

    val albumGroups = remember(sortedAllSongs) {
        sortedAllSongs.groupBy { it.albumId }.map { (albumId, songs) ->
            val first = songs.first()
            SongBrowserGroup(
                key = "album_$albumId",
                title = first.album,
                subtitle = ctx.getString(R.string.artist_songs_format, first.artist, songs.size),
                coverUri = first.albumArtUri,
                songs = songs,
                searchText = normalizeForSearch("${first.album} ${first.artist}")
            )
        }.sortedWith { a, b -> NaturalTitleComparator.compare(a.title, b.title) }
    }

    val genreGroups = remember(sortedAllSongs, unknownGenreLabel) {
        sortedAllSongs
            .groupBy { song ->
                val raw = song.genre.trim()
                if (raw.isEmpty()) "" else raw.lowercase(Locale.ROOT)
            }
            .map { (normalizedKey, songs) ->
                val displayName = if (normalizedKey.isEmpty()) {
                    unknownGenreLabel
                } else {
                    songs.first().genre.trim().ifBlank { unknownGenreLabel }
                }
                SongBrowserGroup(
                    key = "genre_${normalizedKey.ifEmpty { "unknown" }}",
                    title = displayName,
                    subtitle = ctx.getString(R.string.songs_count_format, songs.size),
                    coverUri = songs.firstOrNull()?.albumArtUri,
                    songs = songs,
                    searchText = normalizeForSearch(displayName)
                )
            }
            .sortedWith { a, b ->
                val aUnknown = a.key == "genre_unknown"
                val bUnknown = b.key == "genre_unknown"
                when {
                    aUnknown && !bUnknown -> 1
                    !aUnknown && bUnknown -> -1
                    else -> NaturalTitleComparator.compare(a.title, b.title)
                }
            }
    }

    val yearGroups = remember(sortedAllSongs, unknownYearLabel) {
        sortedAllSongs
            .groupBy { song -> if (song.year > 0) song.year else 0 }
            .map { (yearValue, songs) ->
                val title = if (yearValue > 0) yearValue.toString() else unknownYearLabel
                SongBrowserGroup(
                    key = "year_$yearValue",
                    title = title,
                    subtitle = ctx.getString(R.string.songs_count_format, songs.size),
                    coverUri = songs.firstOrNull()?.albumArtUri,
                    songs = songs,
                    searchText = normalizeForSearch(title)
                )
            }
            .sortedWith(
                compareBy<SongBrowserGroup> { it.key == "year_0" }
                    .thenByDescending { it.key.removePrefix("year_").toIntOrNull() ?: 0 }
            )
    }

    val groupsForCategory: (AddSongBrowseCategory) -> List<SongBrowserGroup> = { category ->
        when (category) {
            AddSongBrowseCategory.SONGS, AddSongBrowseCategory.FOLDER -> emptyList()
            AddSongBrowseCategory.ARTIST -> artistGroups
            AddSongBrowseCategory.ALBUM -> albumGroups
            AddSongBrowseCategory.GENRE -> genreGroups
            AddSongBrowseCategory.YEAR -> yearGroups
        }
    }

    val activeGroups = groupsForCategory(selectedCategory)
    val openedGroup = remember(openedGroupKey, activeGroups) {
        activeGroups.find { it.key == openedGroupKey }
    }

    val queryTokens = remember(query) {
        normalizeForSearch(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
    }

    val songSearchIndex = remember(sortedAllSongs) {
        HashMap<Long, String>(sortedAllSongs.size * 2).also { map ->
            sortedAllSongs.forEach { map[it.id] = normalizeForSearch("${it.title} ${it.artist} ${it.album}") }
        }
    }

    val displayedSongs = remember(
        selectedCategory,
        sortedAllSongs,
        openedGroup,
        currentFolderPath,
        currentDirectSongs,
        queryTokens,
        songSearchIndex
    ) {
        val baseSongs = when {
            selectedCategory == AddSongBrowseCategory.SONGS -> sortedAllSongs
            selectedCategory == AddSongBrowseCategory.FOLDER && currentFolderPath != null -> currentDirectSongs
            else -> openedGroup?.songs.orEmpty()
        }
        if (queryTokens.isEmpty()) baseSongs
        else baseSongs.filter { song -> matchesQuery(songSearchIndex[song.id].orEmpty(), queryTokens) }
    }

    val isInsideFolder = selectedCategory == AddSongBrowseCategory.FOLDER && currentFolderPath != null
    val hasBackNavigation = isInsideFolder || openedGroup != null
    val showSelectAllButton = selectedCategory == AddSongBrowseCategory.SONGS ||
        isInsideFolder ||
        openedGroup != null

    val pagerState = rememberPagerState { CATEGORY_DISPLAY_ORDER.size }
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val category = CATEGORY_DISPLAY_ORDER[page]
            if (category != selectedCategory) {
                selectedCategory = category
                openedGroupKey = null
                currentFolderPath = null
            }
        }
    }

    val navigateUp: () -> Boolean = {
        when {
            isInsideFolder -> {
                val cur = currentFolderPath!!
                val root = extractStorageRoot(cur)
                currentFolderPath = if (cur == root) null else File(cur).parent
                query = ""
                true
            }
            openedGroupKey != null -> {
                openedGroupKey = null
                true
            }
            else -> false
        }
    }

    // Geser ke bawah / ketuk luar hanya menutup kalau belum ada lagu yang dicentang.
    var isClosing by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { isClosing || it != SheetValue.Hidden || selectedIds.isEmpty() }
    )

    // Jalankan animasi slide out dulu, baru beri tahu pemanggil untuk melepas dialog.
    val closeThen: (() -> Unit) -> Unit = { action ->
        if (!isClosing) {
            isClosing = true
            scope.launch { sheetState.hide() }.invokeOnCompletion { action() }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = Dimens.Space28, topEnd = Dimens.Space28),
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false)
    ) {
        BackHandler {
            if (searchOpen) closeSearch()
            else if (!navigateUp()) closeThen(onDismiss)
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = Dimens.Space20)
                .padding(bottom = Dimens.Space16)
        ) {
            BottomSheetDefaults.DragHandle(
                width = 36.dp,
                height = 4.dp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .clickable { if (!navigateUp()) closeThen(onDismiss) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (hasBackNavigation) Icons.AutoMirrored.Rounded.ArrowBack
                            else Icons.Rounded.Close,
                            contentDescription = stringResource(
                                if (hasBackNavigation) R.string.back_to_list_desc else R.string.btn_cancel
                            ),
                            modifier = Modifier.size(Dimens.Space20)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(Dimens.Space14))

                val headerTitle = when {
                    isInsideFolder && currentFolderPath != null ->
                        formatFolderDisplayName(currentFolderPath!!, internalStorageLabel)
                    openedGroup != null -> openedGroup.title
                    else -> stringResource(R.string.add_songs_to_playlist_title, playlistName)
                }
                val headerSubtitle = when {
                    isInsideFolder && currentFolderPath != null ->
                        ctx.getString(R.string.songs_path_format, songsUnderCurrentFolder.size, currentFolderPath!!)
                    openedGroup != null -> openedGroup.subtitle
                    else -> stringResource(R.string.selected_count_format, selectedIds.size)
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = headerSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val selectableSongs = remember(
                    showSelectAllButton,
                    isInsideFolder,
                    songsUnderCurrentFolder,
                    displayedSongs,
                    existingTrackIds,
                    queryTokens,
                    songSearchIndex
                ) {
                    if (!showSelectAllButton) return@remember emptyList()
                    val pool = if (isInsideFolder) {
                        if (queryTokens.isEmpty()) songsUnderCurrentFolder else emptyList()
                    } else {
                        displayedSongs
                    }
                    pool.filterNot { it.id in existingTrackIds }
                }
                val selectableIdSet = remember(selectableSongs) {
                    selectableSongs.map { it.id }.toSet()
                }
                val allSelectedInView = selectableSongs.isNotEmpty() &&
                    selectableSongs.all { it.id in selectedIds }
                val anySelectedInView = selectableSongs.any { it.id in selectedIds }

                val selectAllLabel = stringResource(R.string.select_all_action)
                val deselectAllLabel = stringResource(R.string.unselect_all_action)
                val primaryTint = MaterialTheme.colorScheme.primary
                val secondaryTint = MaterialTheme.colorScheme.onSurfaceVariant

                val searchLabel = stringResource(R.string.search_hint)

                val pillActions = buildList {
                    add(
                        PillIconAction(
                            icon = if (searchOpen) Icons.Rounded.SearchOff else Icons.Rounded.Search,
                            contentDescription = searchLabel,
                            tint = if (searchOpen) primaryTint else secondaryTint,
                            onClick = { if (searchOpen) closeSearch() else searchOpen = true }
                        )
                    )
                    if (selectableSongs.isNotEmpty() && !allSelectedInView) {
                        add(
                            PillIconAction(
                                icon = Icons.Rounded.SelectAll,
                                contentDescription = selectAllLabel,
                                tint = primaryTint,
                                onClick = {
                                    selectableSongs.forEach { song ->
                                        if (song.id !in selectedIds) selectedIds.add(song.id)
                                    }
                                }
                            )
                        )
                    }
                    if (anySelectedInView) {
                        add(
                            PillIconAction(
                                icon = Icons.Rounded.Deselect,
                                contentDescription = deselectAllLabel,
                                tint = secondaryTint,
                                onClick = {
                                    selectedIds.removeAll(selectableIdSet)
                                }
                            )
                        )
                    }
                }

                AnimatedVisibility(
                    visible = pillActions.isNotEmpty(),
                    enter = fadeIn(tween(150)) + expandHorizontally(expandFrom = Alignment.End),
                    exit = fadeOut(tween(100)) + shrinkHorizontally(shrinkTowards = Alignment.End)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(modifier = Modifier.width(Dimens.Space8))
                        MultiIconPillGroup(
                            actions = pillActions,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(Dimens.Space10))

            AnimatedVisibility(visible = searchOpen) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text(
                            stringResource(
                                if (selectedCategory == AddSongBrowseCategory.FOLDER) R.string.scan_exclude_search_hint
                                else R.string.search_hint
                            )
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.clear_queue)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focus)
                )
            }

            val chipShape = RoundedCornerShape(Dimens.Space12)
            val categories = listOf(
                AddSongBrowseCategory.SONGS to stringResource(R.string.tab_songs),
                AddSongBrowseCategory.FOLDER to stringResource(R.string.tab_folders),
                AddSongBrowseCategory.ARTIST to stringResource(R.string.tab_artists),
                AddSongBrowseCategory.ALBUM to stringResource(R.string.tab_albums),
                AddSongBrowseCategory.GENRE to stringResource(R.string.label_genre),
                AddSongBrowseCategory.YEAR to stringResource(R.string.label_year)
            )

            val chipState = rememberLazyListState()
            LaunchedEffect(pagerState.targetPage) {
                chipState.animateScrollToItem((pagerState.targetPage - 1).coerceAtLeast(0))
            }

            LazyRow(
                state = chipState,
                horizontalArrangement = Arrangement.spacedBy(Dimens.Space8),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Dimens.Space8)
            ) {
                itemsIndexed(categories) { index, (category, label) ->
                    val isSelected = pagerState.targetPage == index
                    val containerColor = if (isSelected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    }
                    val contentColor = if (isSelected) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }

                    Surface(
                        shape = chipShape,
                        color = containerColor,
                        modifier = Modifier
                            .clip(chipShape)
                            .clickable {
                                // Ketuk chip yang aktif = kembali ke awal kategori.
                                openedGroupKey = null
                                currentFolderPath = null
                                scope.launch { pagerState.animateScrollToPage(index) }
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.Space6),
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = Dimens.Space8)
                        ) {
                            Icon(
                                imageVector = category.icon,
                                contentDescription = null,
                                tint = if (isSelected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(Dimens.Space16)
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                color = contentColor
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(Dimens.Space10))

            HorizontalPager(
                state = pagerState,
                // Di dalam folder/grup, geser dimatikan agar posisi tidak hilang tanpa sengaja.
                userScrollEnabled = !hasBackNavigation,
                pageSpacing = Dimens.Space16,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
            val pageCategory = CATEGORY_DISPLAY_ORDER[page]
            val isCurrentPage = pageCategory == selectedCategory
            val pageState = BrowserNavState(
                category = pageCategory,
                folderPath = if (isCurrentPage && pageCategory == AddSongBrowseCategory.FOLDER) currentFolderPath else null,
                groupKey = if (isCurrentPage && pageCategory != AddSongBrowseCategory.SONGS &&
                    pageCategory != AddSongBrowseCategory.FOLDER
                ) openedGroupKey else null
            )
            AnimatedContent(
                targetState = pageState,
                transitionSpec = {
                    val isFolderNav = initialState.category == AddSongBrowseCategory.FOLDER &&
                        targetState.category == AddSongBrowseCategory.FOLDER
                    val forward = when {
                        isFolderNav -> {
                            val from = initialState.folderPath
                            val to = targetState.folderPath
                            when {
                                from == null && to != null -> true
                                from != null && to == null -> false
                                from != null && to != null -> to.count { it == '/' } >= from.count { it == '/' }
                                else -> true
                            }
                        }
                        else -> initialState.groupKey == null && targetState.groupKey != null
                    }
                    // Geser penuh tanpa fade/skala supaya daftar lama dan baru tidak saling tumpuk.
                    val spec = tween<IntOffset>(
                        durationMillis = AppSlideTokens.CONTENT_EXIT_DURATION_MS,
                        easing = AppSlideTokens.OverlayEnterEasing
                    )
                    val direction = if (forward) 1 else -1
                    slideInHorizontally(spec) { it * direction } togetherWith
                        slideOutHorizontally(spec) { -it * direction }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds(),
                label = "AddSongsBrowserContent"
            ) { state ->
                val stateFolderPath = state.folderPath
                val stateInsideFolder = state.category == AddSongBrowseCategory.FOLDER && stateFolderPath != null

                // Resolve content before entering LazyListScope: remember() requires a composable context.
                val folderTerm = if (state.category == AddSongBrowseCategory.FOLDER) query.trim() else ""
                val foldersToShow = if (folderTerm.isNotEmpty()) {
                    remember(allFolderGroups, folderTerm) {
                        allFolderGroups.filter { it.title.contains(folderTerm, ignoreCase = true) }
                    }
                } else if (state.category == AddSongBrowseCategory.FOLDER) {
                    if (stateFolderPath == null) {
                        rootFolderGroups
                    } else {
                        val folderSongs = remember(stateFolderPath, sortedAllSongs, songDirMap) {
                            songsUnderFolder(stateFolderPath, sortedAllSongs, songDirMap)
                        }
                        remember(stateFolderPath, folderSongs, songDirMap, ctx) {
                            buildSubfolders(stateFolderPath, folderSongs, songDirMap, ctx)
                        }
                    }
                } else emptyList()

                val directSongs = if (stateInsideFolder) {
                    remember(stateFolderPath, sortedAllSongs, songDirMap) {
                        songsUnderFolder(stateFolderPath!!, sortedAllSongs, songDirMap).filter { song ->
                            (songDirMap[song.id] ?: FALLBACK_FOLDER_PATH) == stateFolderPath
                        }
                    }
                } else emptyList()
                // Saat mencari folder, hanya hasil folder yang ditampilkan.
                val folderSongsToShow = if (folderTerm.isEmpty()) directSongs else emptyList()

                val stateGroups = if (
                    state.category != AddSongBrowseCategory.FOLDER &&
                    state.category != AddSongBrowseCategory.SONGS &&
                    state.groupKey == null
                ) groupsForCategory(state.category) else emptyList()
                val groupsToShow = remember(stateGroups, queryTokens) {
                    if (queryTokens.isEmpty()) stateGroups
                    else stateGroups.filter { matchesQuery(it.searchText, queryTokens) }
                }

                val baseSongs = if (state.category == AddSongBrowseCategory.SONGS) {
                    sortedAllSongs
                } else if (state.category != AddSongBrowseCategory.FOLDER) {
                    groupsForCategory(state.category).find { it.key == state.groupKey }?.songs.orEmpty()
                } else emptyList()
                val songsToShow = remember(baseSongs, queryTokens, songSearchIndex) {
                    if (queryTokens.isEmpty()) baseSongs
                    else baseSongs.filter { matchesQuery(songSearchIndex[it.id].orEmpty(), queryTokens) }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (state.category == AddSongBrowseCategory.FOLDER) {
                        val total = foldersToShow.size + if (stateInsideFolder) folderSongsToShow.size else 0
                        if (folderTerm.isNotEmpty() && foldersToShow.isEmpty()) {
                            item {
                                Text(
                                    stringResource(R.string.scan_exclude_no_match),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(Dimens.Space20)
                                )
                            }
                        }
                        itemsIndexed(foldersToShow, key = { _, it -> "folder_${it.key}" }) { index, group ->
                            FolderOrGroupRow(
                                position = rowPosition(index, total),
                                group = group,
                                category = AddSongBrowseCategory.FOLDER,
                                showArtwork = false,
                                existingTrackIds = existingTrackIds,
                                selectedIds = selectedIds,
                                onOpen = {
                                    currentFolderPath = group.key
                                    closeSearch()
                                }
                            )
                        }

                        if (stateInsideFolder) {
                            itemsIndexed(folderSongsToShow, key = { _, it -> "song_${it.id}" }) { index, song ->
                                SelectableSongRow(
                                    position = rowPosition(foldersToShow.size + index, total),
                                    song = song,
                                    existingTrackIds = existingTrackIds,
                                    selectedIds = selectedIds
                                )
                            }
                        }
                    } else if (state.category != AddSongBrowseCategory.SONGS && state.groupKey == null) {
                        itemsIndexed(groupsToShow, key = { _, it -> it.key }) { index, group ->
                            FolderOrGroupRow(
                                position = rowPosition(index, groupsToShow.size),
                                group = group,
                                category = state.category,
                                showArtwork = true,
                                existingTrackIds = existingTrackIds,
                                selectedIds = selectedIds,
                                onOpen = {
                                    openedGroupKey = group.key
                                    query = ""
                                }
                            )
                        }
                    } else {
                        itemsIndexed(songsToShow, key = { _, it -> it.id }) { index, song ->
                            SelectableSongRow(
                                position = rowPosition(index, songsToShow.size),
                                song = song,
                                existingTrackIds = existingTrackIds,
                                selectedIds = selectedIds
                            )
                        }
                    }
                }
            }

            }

            Spacer(modifier = Modifier.height(Dimens.Space10))

                        Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.Space12),
                modifier = Modifier.fillMaxWidth()
            ) {
                val baseSaveLabel = if (isCreateMode) stringResource(R.string.btn_save)
                else stringResource(R.string.btn_add)
                val confirmLabel = if (selectedIds.isEmpty()) baseSaveLabel
                else "$baseSaveLabel (${selectedIds.size})"
                val cancelLabel = if (isCreateMode) stringResource(R.string.add_later_action)
                else stringResource(R.string.btn_cancel)

                FilledTonalButton(
                    onClick = { closeThen(onDismiss) },
                    enabled = !isClosing,
                    shape = CircleShape,
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(Dimens.Space18)
                    )
                    Spacer(modifier = Modifier.width(Dimens.Space6))
                    Text(
                        text = cancelLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = {
                        val ids = selectedIds.toList()
                        closeThen { onConfirmAdd(ids) }
                    },
                    enabled = selectedIds.isNotEmpty() && !isClosing,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isCreateMode) Icons.Rounded.Check else Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(Dimens.Space18)
                    )
                    Spacer(modifier = Modifier.width(Dimens.Space6))
                    Text(
                        text = confirmLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
