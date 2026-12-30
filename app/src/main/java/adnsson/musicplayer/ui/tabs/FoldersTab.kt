package adnsson.musicplayer.ui.tabs

import adnsson.musicplayer.R
import adnsson.musicplayer.model.FolderGroup
import adnsson.musicplayer.model.FolderSortOption
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.SearchFilter
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.animation.appSlideContentTransform
import adnsson.musicplayer.ui.components.detail.SongActionDialogs
import adnsson.musicplayer.ui.components.feedback.lockTouches
import adnsson.musicplayer.ui.components.library.DirectoryExplorerList
import adnsson.musicplayer.ui.components.library.FoldersPathBar
import adnsson.musicplayer.ui.components.library.FoldersSelectionBar
import adnsson.musicplayer.ui.components.library.InlineLibrarySearchBar
import adnsson.musicplayer.ui.components.library.SearchReveal
import adnsson.musicplayer.ui.components.library.SongPreferenceCard
import adnsson.musicplayer.ui.components.library.StorageVolumeEntry
import adnsson.musicplayer.ui.components.library.VIRTUAL_STORAGE_ROOT
import adnsson.musicplayer.ui.components.library.buildDirectoryContent
import adnsson.musicplayer.ui.components.library.filterByKeyword
import adnsson.musicplayer.ui.components.library.rememberHeaderEntrance
import adnsson.musicplayer.ui.components.scroll.PillScrollbar
import adnsson.musicplayer.ui.components.sheet.LibraryItemOptionsSheet
import adnsson.musicplayer.ui.components.sheet.NameInputSheet
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.dateAddedBucketLabel
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlinx.coroutines.launch

private val INVALID_FOLDER_NAME_REGEX = Regex("""[\\/:*?"<>|\u0000]""")
private val EXTERNAL_MOUNT_PREFIX_REGEX = Regex("""^/(?:storage|mnt/media_rw)/([^/]+)""")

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
    onRenameFolder: ((FolderGroup, String) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val header = rememberHeaderEntrance(isTabSelected)
    val headerOffsetDp = header.offsetDp
    val headerAlpha = header.alpha

    val internalRootPath = remember {
        @Suppress("DEPRECATION")
        Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
    }
    val internalLabel = stringResource(R.string.internal_storage)
    val externalFallbackLabel = stringResource(R.string.external_storage)

    val normalizedFolders = remember(folders) {
        folders.map { it.copy(path = it.path.trimEnd('/')) }
    }

    // Deteksi Internal Storage, SD Card, dan USB OTG yang tersedia & berisi lagu
    val storageVolumes = remember(context, normalizedFolders, internalRootPath, internalLabel, externalFallbackLabel) {
        detectAvailableStorageVolumes(
            context = context,
            folders = normalizedFolders,
            internalRootPath = internalRootPath,
            internalLabel = internalLabel,
            externalFallbackLabel = externalFallbackLabel
        )
    }

    val isMultiStorage = storageVolumes.size > 1
    val effectiveRootPath = remember(storageVolumes, isMultiStorage, internalRootPath) {
        if (isMultiStorage) {
            VIRTUAL_STORAGE_ROOT
        } else {
            storageVolumes.firstOrNull()?.realPath ?: internalRootPath
        }
    }

    val storageFolders = remember(normalizedFolders, storageVolumes) {
        normalizedFolders.filter { folder ->
            storageVolumes.any { vol ->
                folder.path.equals(vol.realPath, ignoreCase = true) ||
                    folder.path.startsWith("${vol.realPath}/", ignoreCase = true)
            }
        }
    }

    // Representasi virtual tiap storage saat berada di root multi-storage
    val virtualVolumeFolders = remember(storageVolumes, storageFolders) {
        if (storageVolumes.size <= 1) {
            emptyList()
        } else {
            storageVolumes.map { vol ->
                val volSongs = storageFolders
                    .filter { f ->
                        f.path.equals(vol.realPath, ignoreCase = true) ||
                            f.path.startsWith("${vol.realPath}/", ignoreCase = true)
                    }
                    .flatMap { it.songs }
                FolderGroup(
                    name = vol.label,
                    path = "$VIRTUAL_STORAGE_ROOT/${vol.label}",
                    songs = volSongs,
                    songCount = volSongs.size,
                    coverUri = volSongs.firstOrNull { it.albumArtUri != null }?.albumArtUri
                )
            }
        }
    }


    val virtualToRealRootMap = remember(storageVolumes) {
        if (storageVolumes.size <= 1) {
            emptyMap()
        } else {
            storageVolumes.associate { vol ->
                "$VIRTUAL_STORAGE_ROOT/${vol.label}" to vol.realPath
            }
        }
    }

    var currentPath by rememberSaveable("folders_explorer_current_path") {
        mutableStateOf(effectiveRootPath)
    }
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
        mutableStateMapOf<String, LazyListState>().apply { this[effectiveRootPath] = listState }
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

    fun resolveParentPath(path: String): String {
        if (!isMultiStorage) {
            return path.substringBeforeLast('/').ifEmpty { effectiveRootPath }
        }
        val activeVol = storageVolumes.firstOrNull { vol ->
            path.equals(vol.realPath, ignoreCase = true) ||
                path.startsWith("${vol.realPath}/", ignoreCase = true)
        } ?: return VIRTUAL_STORAGE_ROOT

        return if (path.equals(activeVol.realPath, ignoreCase = true)) {
            VIRTUAL_STORAGE_ROOT
        } else {
            path.substringBeforeLast('/').ifEmpty { activeVol.realPath }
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

    // Sinkronisasi saat SD card / USB OTG dipasang atau dilepas
    LaunchedEffect(effectiveRootPath, storageVolumes) {
        val isAtVirtualRoot = currentPath == VIRTUAL_STORAGE_ROOT
        val isInsideAnyVolume = storageVolumes.any { vol ->
            currentPath.equals(vol.realPath, ignoreCase = true) ||
                currentPath.startsWith("${vol.realPath}/", ignoreCase = true)
        }

        val shouldResetToRoot = when {
            isMultiStorage && currentPath.equals(internalRootPath, ignoreCase = true) -> true
            !isMultiStorage && isAtVirtualRoot -> true
            !isAtVirtualRoot && !isInsideAnyVolume -> true
            else -> false
        }

        if (shouldResetToRoot) {
            pathStates.clear()
            scrollPositions.clear()
            pathStates[effectiveRootPath] = listState
            currentPath = effectiveRootPath
        } else if (pathStates[effectiveRootPath] == null) {
            pathStates[effectiveRootPath] = listState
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

    val canNavigateUp = currentPath != effectiveRootPath

    BackHandler(enabled = isSelectionMode) {
        selectedFolderPaths.clear()
        selectedSongIds.clear()
    }

    BackHandler(enabled = isFilterOpen && !isSelectionMode) {
        localFilterQuery = ""
        onCloseFilter()
    }

    BackHandler(enabled = canNavigateUp && !isSelectionMode && !isFilterOpen) {
        navigateBack(resolveParentPath(currentPath))
    }

    var songsForPlaylist by remember { mutableStateOf<List<Song>?>(null) }
    var songsToDelete by remember { mutableStateOf<List<Song>?>(null) }
    var optionsFolder by remember { mutableStateOf<FolderGroup?>(null) }
    var folderToRename by remember { mutableStateOf<FolderGroup?>(null) }

    val directoryContent = remember(
        storageFolders,
        virtualVolumeFolders,
        currentPath,
        sortOption,
        isSortAscending,
        localFilterQuery
    ) {
        val sourceList = if (currentPath == VIRTUAL_STORAGE_ROOT) virtualVolumeFolders else storageFolders
        buildDirectoryContent(sourceList, currentPath, sortOption, isSortAscending)
            .filterByKeyword(localFilterQuery)
    }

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
                    rootPath = effectiveRootPath,
                    currentPath = currentPath,
                    storageVolumes = storageVolumes,
                    isSelectionMode = isSelectionMode,
                    songCount = directoryContent.allRecursiveSongs.size,
                    sortOption = sortOption,
                    isSortAscending = isSortAscending,
                    onChangeSort = onChangeSort,
                    onNavigateBack = { navigateBack(it) },
                    onResolveParentPath = ::resolveParentPath,
                    headerOffsetDp = headerOffsetDp,
                    headerAlpha = headerAlpha
                )
            }

            Spacer(modifier = Modifier.height(Dimens.Space12))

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
                val pathContent = remember(
                    storageFolders,
                    virtualVolumeFolders,
                    path,
                    sortOption,
                    isSortAscending,
                    activeQuery
                ) {
                    val sourceList = if (path == VIRTUAL_STORAGE_ROOT) virtualVolumeFolders else storageFolders
                    buildDirectoryContent(sourceList, path, sortOption, isSortAscending)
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
                        foldersIsEmpty = folders.isEmpty() || (pathContent.subFolders.isEmpty() && pathContent.directSongs.isEmpty()),
                        directoryContent = pathContent,
                        listState = pathState,
                        hasMiniPlayer = hasMiniPlayer,
                        searchQuery = activeQuery,
                        sortOption = sortOption,
                        isSortAscending = isSortAscending,
                        isSelectionMode = isSelectionMode && isActive,
                        selectedFolderPaths = if (isActive) selectedFolderPaths else emptyList(),
                        selectedSongIds = if (isActive) selectedSongIds else emptyList(),
                        onNavigateToPath = { target ->
                            if (isActive) {
                                val resolvedTarget = virtualToRealRootMap[target] ?: target
                                navigateForward(resolvedTarget)
                            }
                        },
                        onOpenLeafFolder = { folder ->
                            if (isActive) {
                                val resolvedTarget = virtualToRealRootMap[folder.path]
                                if (resolvedTarget != null) {
                                    navigateForward(resolvedTarget)
                                } else {
                                    saveCurrentScroll()
                                    onSelectFolder(folder)
                                }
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
        val isStorageVolumeRoot = folder.path in virtualToRealRootMap ||
            storageVolumes.any { it.realPath.equals(folder.path, ignoreCase = true) }

        LibraryItemOptionsSheet(
            title = folder.name,
            onSelect = { selectedFolderPaths.add(folder.path) },
            onPlayNext = { onPlayNext(folder.songs) },
            onAddToQueue = { onAddToQueue(folder.songs) },
            onAddToPlaylist = { songsForPlaylist = folder.songs },
            onRename = if (onRenameFolder != null && !isStorageVolumeRoot) {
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

private fun detectAvailableStorageVolumes(
    context: Context,
    folders: List<FolderGroup>,
    internalRootPath: String,
    internalLabel: String,
    externalFallbackLabel: String
): List<StorageVolumeEntry> {
    val discovered = LinkedHashMap<String, StorageVolumeEntry>()

    // 1. Selalu daftarkan Internal Storage sebagai urutan pertama
    discovered[internalRootPath] = StorageVolumeEntry(
        realPath = internalRootPath,
        label = internalLabel,
        isPrimary = true
    )

    // 2. Deteksi SD Card & USB OTG dari StorageManager
    val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
    storageManager?.storageVolumes?.forEach { volume ->
        val dirPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            volume.directory?.absolutePath?.trimEnd('/')
        } else {
            null
        }
        if (!dirPath.isNullOrEmpty() && !dirPath.equals(internalRootPath, ignoreCase = true)) {
            val desc = volume.getDescription(context)?.trim().orEmpty()
            discovered[dirPath] = StorageVolumeEntry(
                realPath = dirPath,
                label = desc.ifEmpty { externalFallbackLabel },
                isPrimary = volume.isPrimary
            )
        }
    }

    // 3. Fallback API < 30 melalui getExternalFilesDirs
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
        context.getExternalFilesDirs(null).orEmpty().forEach { dir ->
            val path = dir?.absolutePath ?: return@forEach
            val root = path.substringBefore("/Android/", missingDelimiterValue = "").trimEnd('/')
            if (root.isNotEmpty() &&
                !root.equals(internalRootPath, ignoreCase = true) &&
                discovered.keys.none { it.equals(root, ignoreCase = true) }
            ) {
                val uuid = root.substringAfterLast('/')
                discovered[root] = StorageVolumeEntry(
                    realPath = root,
                    label = "$externalFallbackLabel ($uuid)",
                    isPrimary = false
                )
            }
        }
    }

    // 4. Tangkap mount point eksternal (SD Card / USB OTG) yang terindeks di daftar folder lagu
    folders.forEach { folder ->
        val isCovered = discovered.keys.any { root ->
            folder.path.equals(root, ignoreCase = true) ||
                folder.path.startsWith("$root/", ignoreCase = true)
        }
        if (!isCovered) {
            val match = EXTERNAL_MOUNT_PREFIX_REGEX.find(folder.path)
            val mountRoot = match?.value?.trimEnd('/')
            val uuid = match?.groupValues?.getOrNull(1)
            if (!mountRoot.isNullOrEmpty() &&
                !mountRoot.equals("/storage/emulated", ignoreCase = true) &&
                !mountRoot.equals("/storage/self", ignoreCase = true)
            ) {
                discovered[mountRoot] = StorageVolumeEntry(
                    realPath = mountRoot,
                    label = if (!uuid.isNullOrEmpty()) "$externalFallbackLabel ($uuid)" else externalFallbackLabel,
                    isPrimary = false
                )
            }
        }
    }

    // Pastikan nama label unik jika ada dua USB drive dengan label sistem yang sama
    val usedLabels = mutableMapOf<String, Int>()
    val result = discovered.values.filter { vol ->
        vol.isPrimary || folders.any { f ->
            f.path.equals(vol.realPath, ignoreCase = true) ||
                f.path.startsWith("${vol.realPath}/", ignoreCase = true)
        }
    }.map { vol ->
        val count = usedLabels.getOrDefault(vol.label, 0) + 1
        usedLabels[vol.label] = count
        if (count > 1) vol.copy(label = "${vol.label} ($count)") else vol
    }

    return result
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
