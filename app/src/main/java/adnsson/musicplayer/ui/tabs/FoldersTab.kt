package adnsson.musicplayer.ui.tabs

import adnsson.musicplayer.data.storage.rememberStorageRoots
import androidx.compose.ui.platform.LocalContext
import adnsson.musicplayer.data.storage.StorageKind
import adnsson.musicplayer.data.storage.isInStorage
import adnsson.musicplayer.ui.components.library.buildStorageContent
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import adnsson.musicplayer.ui.components.sheet.NameInputSheet
import adnsson.musicplayer.ui.components.feedback.lockTouches
import adnsson.musicplayer.R
import adnsson.musicplayer.data.audio.startsWith
import adnsson.musicplayer.model.FolderGroup
import adnsson.musicplayer.model.FolderSortOption
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.SearchFilter
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.animation.appSlideContentTransform
import adnsson.musicplayer.ui.components.buttons.LibraryCoupledActionButtons
import adnsson.musicplayer.ui.components.detail.SongActionDialogs
import adnsson.musicplayer.ui.components.library.DirectoryExplorerList
import adnsson.musicplayer.ui.components.library.FoldersPathBar
import adnsson.musicplayer.ui.components.library.FoldersSelectionBar
import adnsson.musicplayer.ui.components.library.InlineLibrarySearchBar
import adnsson.musicplayer.ui.components.library.SearchReveal
import adnsson.musicplayer.ui.components.library.SongPreferenceCard
import adnsson.musicplayer.ui.components.library.buildDirectoryContent
import adnsson.musicplayer.ui.components.library.filterByKeyword
import adnsson.musicplayer.ui.components.library.rememberHeaderEntrance
import adnsson.musicplayer.ui.components.scroll.PillScrollbar
import adnsson.musicplayer.ui.components.sheet.LibraryItemOptionsSheet
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.dateAddedBucketLabel
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val INVALID_FOLDER_NAME_REGEX = Regex("""[\\/:*?"<>|\u0000]""")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FoldersTabContent(
    folders: List<FolderGroup>,
    playlists: List<PlaylistEntity>,
    allSongsMap: Map<Long, Song> = emptyMap(),
    sortOption: FolderSortOption,
    isSortAscending: Boolean,
    onChangeSort: (FolderSortOption) -> Unit,
    onPlayAll: (List<Song>) -> Unit,
    onShuffleAll: (List<Song>) -> Unit = {},
    onPlayNext: (List<Song>) -> Unit,
    onAddToQueue: (List<Song>) -> Unit,
    onAddToPlaylist: (Long, List<Song>) -> Unit,
    onCreatePlaylistAndAdd: (String, List<Song>) -> Unit = { _, _ -> },
    onDeleteSongsFromDevice: (List<Song>) -> Unit,
    onSelectFolder: (FolderGroup) -> Unit = {},
    onPlaySong: ((Song, List<Song>) -> Unit)? = null,
    listState: LazyListState,
    isFilterOpen: Boolean = false,
    onCloseFilter: () -> Unit = {},
    isSearchOpen: Boolean = false,
    searchQuery: String = "",
    selectedFilter: SearchFilter = SearchFilter.ALL,
    onSearchQueryChange: (String) -> Unit = {},
    onSelectFilter: (SearchFilter) -> Unit = {},
    hasMiniPlayer: Boolean = false,
    isTabSelected: Boolean = true,
    currentSongId: Long? = null,
    isPlaying: Boolean = false,
    favoriteSongIds: Set<Long> = emptySet(),
    onToggleFavoriteSong: ((Song) -> Unit)? = null,
    onTogglePlayPause: (() -> Unit)? = null,
    onRenameFolder: ((FolderGroup, String) -> Unit)? = null,
    storageFilter: StorageKind? = null,
    onShownFolderCountChange: (Int) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val header = rememberHeaderEntrance(isTabSelected)
    val headerOffsetDp = header.offsetDp
    val headerAlpha = header.alpha

    val context = LocalContext.current
    val mounted = rememberStorageRoots(context)
    val volumes = remember(mounted, storageFilter) {
        mounted.filter { storageFilter == null || it.kind == storageFilter }
    }
    // Satu penyimpanan: langsung tampilkan isinya. Lebih dari satu: root berisi daftar penyimpanan.
    val rootPath = volumes.singleOrNull()?.path ?: "/storage"

    val kindLabels = mapOf(
        StorageKind.INTERNAL to stringResource(R.string.internal_storage),
        StorageKind.SD_CARD to stringResource(R.string.sd_card_storage),
        StorageKind.USB to stringResource(R.string.usb_storage)
    )
    val storageLabels = remember(volumes, kindLabels) {
        val counts = HashMap<String, Int>()
        volumes.associate { volume ->
            val fallback = kindLabels.getValue(volume.kind)
            // Internal mengikuti bahasa app; SD/USB memakai nama dari sistem.
            val label = if (volume.kind == StorageKind.INTERNAL) fallback
            else volume.description.ifEmpty { fallback }
            val number = (counts[label] ?: 0) + 1
            counts[label] = number
            volume.path to if (number > 1) "$label $number" else label
        }
    }

    val storageFolders = remember(folders, volumes) {
        folders.mapNotNull { folder ->
            val normalized = folder.path.trimEnd('/')
            if (volumes.any { normalized.isInStorage(it.path) }) folder.copy(path = normalized) else null
        }
    }

    fun contentFor(path: String) = if (path == "/storage") {
        buildStorageContent(storageFolders, volumes, storageLabels)
    } else {
        buildDirectoryContent(storageFolders, path, sortOption, isSortAscending)
    }

    fun parentOf(path: String) =
        if (volumes.any { it.path == path }) "/storage" else path.substringBeforeLast('/')

    var currentPath by rememberSaveable("folders_explorer_current_path") { mutableStateOf(rootPath) }
    var lastRootPath by rememberSaveable("folders_explorer_root") { mutableStateOf(rootPath) }
    var localFilterQuery by rememberSaveable("folders_local_filter") { mutableStateOf("") }
    var isNavigatingForward by remember { mutableStateOf(true) }
    var isFirstSortEffect by rememberSaveable("folders_sort_init") { mutableStateOf(true) }

    val selectedFolderPaths = remember { mutableStateListOf<String>() }
    val selectedSongIds = remember { mutableStateListOf<Long>() }
    val isSelectionMode = selectedFolderPaths.isNotEmpty() || selectedSongIds.isNotEmpty()

    LaunchedEffect(currentPath) {
        localFilterQuery = ""
    }

    val pathStates = remember {
        mutableStateMapOf<String, LazyListState>().apply { this[rootPath] = listState }
    }
    val scrollPositions = remember { mutableStateMapOf<String, Pair<Int, Int>>() }

    LaunchedEffect(isFilterOpen) {
        if (!isFilterOpen && localFilterQuery.isNotEmpty()) {
            localFilterQuery = ""
        }
    }

    fun stateFor(path: String): LazyListState = pathStates.getOrPut(path) {
        val saved = scrollPositions[path]
        if (saved != null) LazyListState(saved.first, saved.second) else LazyListState()
    }

    fun saveCurrentScroll() {
        pathStates[currentPath]?.let { st ->
            scrollPositions[currentPath] = st.firstVisibleItemIndex to st.firstVisibleItemScrollOffset
        }
    }

    fun navigateForward(target: String) {
        saveCurrentScroll()
        selectedFolderPaths.clear()
        selectedSongIds.clear()
        isNavigatingForward = true
        currentPath = target
    }

    fun navigateBack(target: String) {
        saveCurrentScroll()
        selectedFolderPaths.clear()
        selectedSongIds.clear()
        isNavigatingForward = false
        currentPath = target
    }

    LaunchedEffect(volumes) {
        // Pindah ke root baru hanya jika sedang di root lama, atau penyimpanannya sudah dicabut.
        val rootChanged = lastRootPath != rootPath && currentPath == lastRootPath
        val removed = currentPath != rootPath && volumes.none { currentPath.isInStorage(it.path) }
        lastRootPath = rootPath
        if (rootChanged || removed) {
            pathStates.clear()
            scrollPositions.clear()
            pathStates[rootPath] = listState
            currentPath = rootPath
        } else if (pathStates[rootPath] == null) {
            pathStates[rootPath] = listState
        }
    }

    LaunchedEffect(sortOption, isSortAscending) {
        if (isFirstSortEffect) {
            isFirstSortEffect = false
        } else {
            scrollPositions.clear()
            pathStates[currentPath]?.let { st ->
                scope.launch { st.scrollToItem(0, 0) }
            }
        }
    }

    val canNavigateUp = currentPath.length > rootPath.length

    BackHandler(enabled = isSelectionMode) {
        selectedFolderPaths.clear()
        selectedSongIds.clear()
    }

    BackHandler(enabled = isFilterOpen && !isSelectionMode) {
        localFilterQuery = ""
        onCloseFilter()
    }

    BackHandler(enabled = canNavigateUp && !isSelectionMode && !isFilterOpen) {
        navigateBack(parentOf(currentPath))
    }

    var songsForPlaylist by remember { mutableStateOf<List<Song>?>(null) }
    var songsToDelete by remember { mutableStateOf<List<Song>?>(null) }
    var optionsFolder by remember { mutableStateOf<FolderGroup?>(null) }
    var folderToRename by remember { mutableStateOf<FolderGroup?>(null) }

    val directoryContent = remember(storageFolders, storageLabels, currentPath, sortOption, isSortAscending, localFilterQuery) {
        contentFor(currentPath)
            .filterByKeyword(localFilterQuery)
    }

    val shownFolderCount = directoryContent.subFolders.size
    LaunchedEffect(shownFolderCount) { onShownFolderCountChange(shownFolderCount) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Spacer(modifier = Modifier.height(Dimens.Space4))

            SearchReveal(isFilterOpen) {
                Column {
                    InlineLibrarySearchBar(
                        searchQuery = localFilterQuery,
                        selectedFilter = selectedFilter,
                        onSearchQueryChange = { localFilterQuery = it },
                        onSelectFilter = onSelectFilter
                    )
                    Spacer(modifier = Modifier.height(Dimens.Space14))
                }
            }

            Box(modifier = Modifier.lockTouches(isSelectionMode)) {
                FoldersPathBar(
                    rootPath = rootPath,
                    currentPath = currentPath,
                    storageLabels = storageLabels,
                    isSelectionMode = isSelectionMode,
                    songCount = directoryContent.allRecursiveSongs.size,
                    sortOption = sortOption,
                    isSortAscending = isSortAscending,
                    onChangeSort = onChangeSort,
                    onNavigateBack = { navigateBack(it) },
                    headerOffsetDp = headerOffsetDp,
                    headerAlpha = headerAlpha
                )
            }

            Spacer(modifier = Modifier.height(Dimens.Space12))

            // Hanya daftar isi folder dan lagu yang dianimasikan slide saat path berubah
            AnimatedContent(
                targetState = currentPath,
                transitionSpec = { appSlideContentTransform(forward = isNavigatingForward) },
                label = "FolderNavigation",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
            ) { path ->
                val pathState = stateFor(path)
                val isActive = path == currentPath
                val activeQuery = if (isActive) localFilterQuery else ""
                val pathContent = remember(storageFolders, storageLabels, path, sortOption, isSortAscending, activeQuery) {
                    contentFor(path)
                        .filterByKeyword(activeQuery)
                }
                val pathScrollLabels = remember(pathContent, sortOption) {
                    if (sortOption == FolderSortOption.DATE_ADDED) {
                        pathContent.subFolders.map {
                            dateAddedBucketLabel(it.songs.maxOfOrNull { s -> s.dateAddedSeconds } ?: 0L)
                        } + pathContent.directSongs.map { dateAddedBucketLabel(it.dateAddedSeconds) }
                    } else {
                        pathContent.subFolders.map { it.name } + pathContent.directSongs.map { it.title }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    DirectoryExplorerList(
                        foldersIsEmpty = pathContent.subFolders.isEmpty() && pathContent.directSongs.isEmpty(),
                        directoryContent = pathContent,
                        listState = pathState,
                        hasMiniPlayer = hasMiniPlayer,
                        searchQuery = activeQuery,
                        sortOption = sortOption,
                        isSortAscending = isSortAscending,
                        isSelectionMode = isSelectionMode && isActive,
                        selectedFolderPaths = if (isActive) selectedFolderPaths else emptyList(),
                        selectedSongIds = if (isActive) selectedSongIds else emptyList(),
                        onNavigateToPath = { target -> if (isActive) navigateForward(target) },
                        onOpenLeafFolder = { folder ->
                            if (isActive) {
                                saveCurrentScroll()
                                onSelectFolder(folder)
                            }
                        },
                        onPlayAll = onPlayAll,
                        onPlaySong = onPlaySong,
                        onToggleFolderSelection = { p ->
                            if (selectedFolderPaths.contains(p)) selectedFolderPaths.remove(p)
                            else selectedFolderPaths.add(p)
                        },
                        onToggleSongSelection = { id ->
                            if (selectedSongIds.contains(id)) selectedSongIds.remove(id)
                            else selectedSongIds.add(id)
                        },
                        onFolderOptions = { folder -> if (isActive) optionsFolder = folder },
                        songRow = { song, position ->
                            val selecting = isSelectionMode && isActive
                            val isSelected = isActive && song.id in selectedSongIds
                            SongPreferenceCard(
                                song = song,
                                position = position,
                                isCurrent = song.id == currentSongId,
                                isPlaying = isPlaying,
                                isSelectionMode = selecting,
                                isSelected = isSelected,
                                isFavorite = song.id in favoriteSongIds,
                                detailOnClick = true,
                                onTogglePlayPause = onTogglePlayPause,
                                onSelect = { if (isActive) selectedSongIds.add(song.id) },
                                onPlayNext = { onPlayNext(listOf(song)) },
                                onAddToQueue = { onAddToQueue(listOf(song)) },
                                onAddToPlaylist = { songsForPlaylist = listOf(song) },
                                onToggleFavorite = onToggleFavoriteSong?.let { toggle -> { toggle(song) } },
                                onDeleteFromDevice = { songsToDelete = listOf(song) },
                                onClick = {
                                    if (selecting) {
                                        if (isSelected) selectedSongIds.remove(song.id)
                                        else selectedSongIds.add(song.id)
                                    } else if (onPlaySong != null) {
                                        onPlaySong(song, pathContent.directSongs)
                                    } else {
                                        val start = pathContent.directSongs.indexOf(song).coerceAtLeast(0)
                                        onPlayAll(pathContent.directSongs.drop(start) + pathContent.directSongs.take(start))
                                    }
                                }
                            )
                        }
                    )

                    PillScrollbar(
                        listState = pathState,
                        itemLabels = pathScrollLabels,
                        hasMiniPlayer = hasMiniPlayer,
                        modifier = Modifier.align(Alignment.CenterEnd)
                    )
                }
            }
        }

        FoldersSelectionBar(
            visible = isSelectionMode,
            directoryContent = directoryContent,
            selectedFolderPaths = selectedFolderPaths,
            selectedSongIds = selectedSongIds,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onAddToPlaylist = { songsForPlaylist = it },
            onDelete = { songsToDelete = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (hasMiniPlayer) 184.dp else 110.dp)
        )
    }

    optionsFolder?.let { folder ->
        LibraryItemOptionsSheet(
            title = folder.name,
            onSelect = { selectedFolderPaths.add(folder.path) },
            onPlayNext = { onPlayNext(folder.songs) },
            onAddToQueue = { onAddToQueue(folder.songs) },
            onAddToPlaylist = { songsForPlaylist = folder.songs },
            onRename = if (onRenameFolder != null && !folder.path.equals(rootPath, ignoreCase = true)) {
                { folderToRename = folder }
            } else {
                null
            },
            onDelete = { songsToDelete = folder.songs },
            onDismiss = { optionsFolder = null }
        )
    }

    folderToRename?.let { folder ->
        val siblingNames = remember(storageFolders, folder.path) {
            val parent = folder.path.substringBeforeLast('/')
            val prefix = "$parent/"
            storageFolders.mapNotNull { candidate ->
                if (candidate.path.length <= prefix.length ||
                    !candidate.path.startsWith(prefix, ignoreCase = true)
                ) {
                    return@mapNotNull null
                }
                val child = candidate.path.substring(prefix.length).substringBefore('/')
                child.takeIf { it.isNotEmpty() && !it.equals(folder.name, ignoreCase = true) }
                    ?.lowercase(Locale.ROOT)
            }.toSet()
        }
        RenameFolderDialog(
            folder = folder,
            existingNames = siblingNames,
            onDismiss = { folderToRename = null },
            onConfirm = { newName ->
                folderToRename = null
                selectedFolderPaths.remove(folder.path)
                val oldPrefix = "${folder.path}/"
                pathStates.keys
                    .filter { it == folder.path || it.startsWith(oldPrefix, ignoreCase = true) }
                    .toList()
                    .forEach { pathStates.remove(it) }
                scrollPositions.keys
                    .filter { it == folder.path || it.startsWith(oldPrefix, ignoreCase = true) }
                    .toList()
                    .forEach { scrollPositions.remove(it) }
                onRenameFolder?.invoke(folder, newName)
            }
        )
    }

    SongActionDialogs(
        songsForPlaylist = songsForPlaylist,
        songsToDelete = songsToDelete,
        playlists = playlists,
        allSongsMap = allSongsMap,
        onDismissPlaylist = { songsForPlaylist = null },
        onDismissDelete = { songsToDelete = null },
        onAddToPlaylist = onAddToPlaylist,
        onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
        onFinished = {
            selectedFolderPaths.clear()
            selectedSongIds.clear()
        },
        onDeleteSongsFromDevice = onDeleteSongsFromDevice
    )
}

@Composable
private fun RenameFolderDialog(
    folder: FolderGroup,
    existingNames: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember(folder.path) { mutableStateOf(folder.name) }

    val trimmed = name.trim()
    val hasInvalidName = trimmed == "." ||
        trimmed == ".." ||
        INVALID_FOLDER_NAME_REGEX.containsMatchIn(trimmed)
    val isDuplicate = trimmed.isNotEmpty() &&
        !trimmed.equals(folder.name, ignoreCase = true) &&
        trimmed.lowercase(Locale.ROOT) in existingNames
    val invalidNameText = stringResource(R.string.folder_name_invalid_chars)
    val duplicateText = stringResource(R.string.folder_name_exists)
    val errorText = when {
        hasInvalidName -> invalidNameText
        isDuplicate -> duplicateText
        else -> null
    }
    val canSave = trimmed.isNotEmpty() && trimmed != folder.name && errorText == null

    NameInputSheet(
        title = stringResource(R.string.rename_action),
        icon = Icons.Rounded.DriveFileRenameOutline,
        label = stringResource(R.string.folder_name_label),
        value = name,
        onValueChange = { name = it },
        onDismiss = onDismiss,
        onConfirm = { if (canSave) onConfirm(trimmed) },
        subtitle = folder.path,
        errorText = errorText,
        canSave = canSave,
        showClear = true
    )
}

