package adnsson.musicplayer.ui.screens.library

import adnsson.musicplayer.ui.components.library.LocalHeaderEntersFromTop
import androidx.compose.runtime.CompositionLocalProvider
import adnsson.musicplayer.model.CategorySortOption
import adnsson.musicplayer.ui.tabs.CategoryTabContent
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.geometry.Offset
import adnsson.musicplayer.ui.components.library.LocalSelectionSheetHost
import adnsson.musicplayer.R
import adnsson.musicplayer.data.playlist.M3uPlaylistIo
import adnsson.musicplayer.data.repository.AudioRepository
import adnsson.musicplayer.data.repository.FolderRenameResult
import adnsson.musicplayer.util.openAllFilesAccessSettings
import adnsson.musicplayer.model.HomePinKey
import adnsson.musicplayer.model.LibraryTab
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.SearchFilter
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.state.AppController
import adnsson.musicplayer.state.AppData
import adnsson.musicplayer.ui.screens.search.SearchPage
import adnsson.musicplayer.ui.tabs.AlbumsTabContent
import adnsson.musicplayer.ui.tabs.ArtistsTabContent
import adnsson.musicplayer.ui.tabs.FoldersTabContent
import adnsson.musicplayer.ui.tabs.PlaylistsTabContent
import adnsson.musicplayer.ui.tabs.SongsTabContent
import adnsson.musicplayer.ui.theme.Dimens
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LibraryPage(
    app: AppController,
    data: AppData,
    innerPadding: PaddingValues,
    currentSong: Song? = data.currentSong,
    tabFilterOpenMap: MutableMap<LibraryTab, Boolean> = remember { mutableStateMapOf() }
) {
    val pagers = app.pagers
    val genreListState = rememberLazyListState()
    val yearListState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val isSelecting by rememberUpdatedState(LocalSelectionSheetHost.current?.isActive == true)
    // Menahan sisa gulir ke bawah agar tarik-untuk-segarkan tidak aktif saat memilih.
    val blockPullToRefresh = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (isSelecting && available.y > 0f) Offset(0f, available.y) else Offset.Zero
        }
    }

    Surface(
        shape = RoundedCornerShape(topStart = Dimens.Space28, topEnd = Dimens.Space28),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxSize()
            .padding(top = innerPadding.calculateTopPadding())
            .nestedScroll(blockPullToRefresh)
    ) {
        HorizontalPager(
            state = pagers.library,
            userScrollEnabled = !isSelecting,
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagers.library,
                snapPositionalThreshold = 0.22f
            ),
            modifier = Modifier
                .fillMaxSize()
                .padding(top = Dimens.Space14)
        ) { page ->
            val currentTab = pagers.libraryTabs.getOrElse(page) { LibraryTab.SONGS }
            val isHeaderRevealed by remember(pagers.library, page) {
                derivedStateOf {
                    val distance = abs(
                        (pagers.library.currentPage - page) + pagers.library.currentPageOffsetFraction
                    )
                    distance < 0.10f
                }
            }
            val isFilterOpen = tabFilterOpenMap[currentTab] == true
            val onCloseFilter = {
                focusManager.clearFocus(force = true)
                keyboardController?.hide()
                tabFilterOpenMap[currentTab] = false
            }

            val entersFromTop = remember(pagers.library, page) {
                {
                    (pagers.library.currentPage - page) + pagers.library.currentPageOffsetFraction <= 0f
                }
            }

            CompositionLocalProvider(LocalHeaderEntersFromTop provides entersFromTop) {
                when (currentTab) {
                    LibraryTab.SONGS -> SongsLibraryTab(app, data, currentSong, isFilterOpen, onCloseFilter, isHeaderRevealed)
                    LibraryTab.ARTISTS -> ArtistsLibraryTab(app, data, currentSong, isFilterOpen, onCloseFilter, isHeaderRevealed)
                    LibraryTab.ALBUMS -> AlbumsLibraryTab(app, data, currentSong, isFilterOpen, onCloseFilter, isHeaderRevealed)
                    LibraryTab.FOLDERS -> FoldersLibraryTab(app, data, currentSong, isFilterOpen, onCloseFilter, isHeaderRevealed)
                    LibraryTab.PLAYLISTS -> PlaylistsLibraryTab(app, data, isFilterOpen, onCloseFilter, isHeaderRevealed)
                    LibraryTab.GENRES -> CategoryTabContent(
                        categories = data.libraryLists.genres,
                        categoryIcon = Icons.Rounded.Category,
                        emptyMessage = stringResource(R.string.empty_genres_library),
                        isSortAscending = app.sorting.genres.ascending,
                        onToggleSort = { app.sorting.genres.select(CategorySortOption.NAME) },
                        onSelectCategory = { app.nav.selectedCategory = it },
                        listState = genreListState,
                        isFilterOpen = isFilterOpen,
                        onCloseFilter = onCloseFilter,
                        hasMiniPlayer = data.hasMiniPlayer,
                        isTabSelected = isHeaderRevealed
                    )
                    LibraryTab.YEARS -> CategoryTabContent(
                        categories = data.libraryLists.years,
                        categoryIcon = Icons.Rounded.CalendarMonth,
                        emptyMessage = stringResource(R.string.empty_years_library),
                        isSortAscending = app.sorting.years.ascending,
                        onToggleSort = { app.sorting.years.select(CategorySortOption.NAME) },
                        onSelectCategory = { app.nav.selectedCategory = it },
                        listState = yearListState,
                        isFilterOpen = isFilterOpen,
                        onCloseFilter = onCloseFilter,
                        hasMiniPlayer = data.hasMiniPlayer,
                        isTabSelected = isHeaderRevealed
                    )
                    LibraryTab.SEARCH -> SearchPage(app, data)
                }
            }
        }
    }
}

@Composable
private fun SongsLibraryTab(
    app: AppController,
    data: AppData,
    currentSong: Song?,
    isFilterOpen: Boolean,
    onCloseFilter: () -> Unit,
    isTabSelected: Boolean
) {
    val actions = app.actions
    val sort = app.sorting.songs
    SongsTabContent(
        songs = data.libraryLists.songs,
        playlists = data.playlists,
        allSongsMap = data.songsById,
        currentSongId = currentSong?.id,
        isPlaying = data.isPlaying,
        hasMiniPlayer = data.hasMiniPlayer,
        sortOption = sort.option,
        isSortAscending = sort.ascending,
        onChangeSort = { sort.select(it) },
        onPlayAll = { list -> actions.play(list, 0) },
        onShuffleAll = { list -> actions.shuffle(list) },
        onPlaySong = { list, idx -> actions.play(list, idx) },
        onTogglePlayPause = { app.player.togglePlayPause() },
        onPlayNext = { list -> actions.playNext(list) },
        onAddToQueue = { list -> actions.addToQueue(list) },
        onAddToPlaylist = { playlistId, list -> actions.addToPlaylist(playlistId, list) },
        onCreatePlaylistAndAdd = { name, list -> actions.createPlaylistAndAdd(name, list) },
        onDeleteSongsFromDevice = actions.deleteSongsFromDevice,
        favoriteSongIds = app.settings.favoriteSongIds,
        onToggleFavoriteSong = { song -> app.settings.toggleFavoriteSong(song.id) },
        onToggleFavoriteSongs = { list -> app.settings.toggleFavoriteSongs(list.map { it.id }) },
        listState = app.scrollStates.songs,
        songFilter = app.sorting.songFilter,
        onSongFilterChange = { app.sorting.songFilter = it },
        isFilterOpen = isFilterOpen,
        onCloseFilter = onCloseFilter,
        isTabSelected = isTabSelected
    )
}

@Composable
private fun ArtistsLibraryTab(
    app: AppController,
    data: AppData,
    currentSong: Song?,
    isFilterOpen: Boolean,
    onCloseFilter: () -> Unit,
    isTabSelected: Boolean
) {
    val actions = app.actions
    val sort = app.sorting.artists
    ArtistsTabContent(
        artists = data.libraryLists.artists,
        playlists = data.playlists,
        allSongsMap = data.songsById,
        currentSongId = currentSong?.id,
        sortOption = sort.option,
        isSortAscending = sort.ascending,
        onChangeSort = { sort.select(it) },
        onPlayAll = { list -> actions.play(list, 0) },
        onShuffleAll = { list -> actions.shuffle(list) },
        onPlayNext = { list -> actions.playNext(list) },
        onAddToQueue = { list -> actions.addToQueue(list) },
        onAddToPlaylist = { playlistId, list -> actions.addToPlaylist(playlistId, list) },
        onCreatePlaylistAndAdd = { name, list -> actions.createPlaylistAndAdd(name, list) },
        onDeleteSongsFromDevice = actions.deleteSongsFromDevice,
        pinnedArtistNames = app.settings.pinnedArtistNames,
        onPinArtistsToHome = { list ->
            app.settings.togglePinnedKeys(list.map { HomePinKey.artist(it.name) })
        },
        onSelectArtist = { app.nav.selectedArtist = it },
        listState = app.scrollStates.artists,
        isFilterOpen = isFilterOpen,
        onCloseFilter = onCloseFilter,
        hasMiniPlayer = data.hasMiniPlayer,
        isTabSelected = isTabSelected
    )
}

@Composable
private fun AlbumsLibraryTab(
    app: AppController,
    data: AppData,
    currentSong: Song?,
    isFilterOpen: Boolean,
    onCloseFilter: () -> Unit,
    isTabSelected: Boolean
) {
    val actions = app.actions
    val sort = app.sorting.albums
    AlbumsTabContent(
        albums = data.libraryLists.albums,
        playlists = data.playlists,
        allSongsMap = data.songsById,
        currentSongId = currentSong?.id,
        sortOption = sort.option,
        isSortAscending = sort.ascending,
        onChangeSort = { sort.select(it) },
        onPlayAll = { list -> actions.play(list, 0) },
        onShuffleAll = { list -> actions.shuffle(list) },
        onPlayNext = { list -> actions.playNext(list) },
        onAddToQueue = { list -> actions.addToQueue(list) },
        onAddToPlaylist = { playlistId, list -> actions.addToPlaylist(playlistId, list) },
        onCreatePlaylistAndAdd = { name, list -> actions.createPlaylistAndAdd(name, list) },
        onDeleteSongsFromDevice = actions.deleteSongsFromDevice,
        pinnedAlbumIds = app.settings.pinnedAlbumIds,
        onPinAlbumsToHome = { list ->
            app.settings.togglePinnedKeys(list.map { HomePinKey.album(it.id) })
        },
        onSelectAlbum = { app.nav.selectedAlbum = it },
        gridState = app.scrollStates.albums,
        isFilterOpen = isFilterOpen,
        onCloseFilter = onCloseFilter,
        hasMiniPlayer = data.hasMiniPlayer,
        isTabSelected = isTabSelected
    )
}

@Composable
private fun FoldersLibraryTab(
    app: AppController,
    data: AppData,
    currentSong: Song?,
    isFilterOpen: Boolean,
    onCloseFilter: () -> Unit,
    isTabSelected: Boolean
) {
    val context = LocalContext.current
    val scope = app.scope
    val actions = app.actions
    val sort = app.sorting.folders
    val audioRepository = remember(context) { AudioRepository(context.applicationContext) }

    FoldersTabContent(
        folders = data.libraryLists.folders,
        storageFilter = data.storageFilter,
        onShownFolderCountChange = { app.pagers.shownFolderCount = it },
        currentSongId = currentSong?.id,
        isPlaying = data.isPlaying,
        favoriteSongIds = app.settings.favoriteSongIds,
        onToggleFavoriteSong = { song -> app.settings.toggleFavoriteSong(song.id) },
        onTogglePlayPause = { app.player.togglePlayPause() },
        playlists = data.playlists,
        allSongsMap = data.songsById,
        sortOption = sort.option,
        isSortAscending = sort.ascending,
        onChangeSort = { sort.select(it) },
        onPlayAll = { list -> actions.play(list, 0) },
        onShuffleAll = { list -> actions.shuffle(list) },
        onPlayNext = { list -> actions.playNext(list) },
        onAddToQueue = { list -> actions.addToQueue(list) },
        onAddToPlaylist = { playlistId, list -> actions.addToPlaylist(playlistId, list) },
        onCreatePlaylistAndAdd = { name, list -> actions.createPlaylistAndAdd(name, list) },
        onDeleteSongsFromDevice = actions.deleteSongsFromDevice,
        onSelectFolder = { app.nav.selectedFolder = it },
        onRenameFolder = { folder, newName ->
            scope.launch {
                val result = audioRepository.renameFolder(folder.path, newName)
                val message = when (result) {
                    is FolderRenameResult.Success -> context.getString(R.string.folder_renamed, newName)
                    FolderRenameResult.NoAccess -> context.getString(R.string.folder_rename_no_access)
                    FolderRenameResult.InvalidName -> context.getString(R.string.folder_name_invalid)
                    FolderRenameResult.NotFound -> context.getString(R.string.folder_not_found)
                    FolderRenameResult.AlreadyExists -> context.getString(R.string.folder_name_exists)
                    FolderRenameResult.Failed -> context.getString(R.string.folder_rename_failed)
                }
                if (result == FolderRenameResult.NoAccess) openAllFilesAccessSettings(context)
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        },
        listState = app.scrollStates.folders,
        isFilterOpen = isFilterOpen,
        onCloseFilter = onCloseFilter,
        searchQuery = "",
        selectedFilter = SearchFilter.ALL,
        onSearchQueryChange = {},
        onSelectFilter = {},
        hasMiniPlayer = data.hasMiniPlayer,
        isTabSelected = isTabSelected
    )
}

@Composable
private fun PlaylistsLibraryTab(
    app: AppController,
    data: AppData,
    isFilterOpen: Boolean,
    onCloseFilter: () -> Unit,
    isTabSelected: Boolean
) {
    val context = LocalContext.current
    val scope = app.scope
    val dao = app.playlistDao
    var pendingMultiExport by remember { mutableStateOf<List<PlaylistEntity>>(emptyList()) }

    val multiImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult

        val songsList = data.lists.songs

        scope.launch {
            val importedCount = withContext(Dispatchers.IO) {
                val m3uIo = M3uPlaylistIo(context)
                var count = 0

                uris.forEach { uri ->
                    val (playlistName, trackIds) = runCatching {
                        m3uIo.importM3u(uri, songsList)
                    }.getOrNull() ?: return@forEach

                    dao.insertPlaylist(
                        PlaylistEntity(
                            name = playlistName,
                            trackIds = trackIds.distinct()
                        )
                    )
                    count++
                }
                count
            }

            Toast.makeText(
                context,
                context.getString(R.string.playlists_imported_count, importedCount),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val multiExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        val targets = pendingMultiExport
        pendingMultiExport = emptyList()
        if (treeUri == null || targets.isEmpty()) return@rememberLauncherForActivityResult

        val songsSnapshot = data.songsById

        scope.launch {
            val exportedCount = withContext(Dispatchers.IO) {
                val resolver = context.contentResolver
                val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                val m3uIo = M3uPlaylistIo(context)
                val usedNames = HashSet<String>()
                var count = 0

                targets.forEach { playlist ->
                    val safeBase = playlist.name
                        .replace(Regex("""[\\/:*?"<>|]"""), "_")
                        .trim()
                        .ifBlank { "Playlist" }

                    var fileName = "$safeBase.m3u8"
                    var suffix = 1
                    while (!usedNames.add(fileName.lowercase(Locale.ROOT))) {
                        fileName = "$safeBase ($suffix).m3u8"
                        suffix++
                    }

                    val docUri = DocumentsContract.createDocument(
                        resolver,
                        parentUri,
                        "audio/x-mpegurl",
                        fileName
                    ) ?: return@forEach

                    val songs = playlist.trackIds.mapNotNull { songsSnapshot[it] }
                    m3uIo.exportM3u8(docUri, songs)
                    count++
                }
                count
            }

            Toast.makeText(
                context,
                context.getString(R.string.playlists_exported_success, exportedCount),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    PlaylistsTabContent(
        playlists = data.playlists,
        allSongsMap = data.songsById,
        playlistProgressMap = data.playlistProgress,
        pinnedPlaylistIds = app.settings.pinnedPlaylistIds,
        onCreatePlaylist = { name ->
            scope.launch {
                dao.insertPlaylist(PlaylistEntity(name = name, trackIds = emptyList()))
                app.nav.newPlaylistForSongs = dao.observeAllPlaylists().first()
                    .filter { it.name == name }
                    .maxByOrNull { it.id }
            }
        },
        onRenamePlaylist = { playlist, newName ->
            scope.launch { dao.updatePlaylist(playlist.copy(name = newName)) }
        },
        onPinPlaylistsToHome = { chosen ->
            app.settings.togglePinnedKeys(chosen.map { HomePinKey.playlist(it.id) })
        },
        onImportM3u = {
            multiImportLauncher.launch(
                arrayOf("audio/x-mpegurl", "audio/mpegurl", "application/vnd.apple.mpegurl", "text/*", "*/*")
            )
        },
        onExportPlaylists = { chosen ->
            if (chosen.size > 1) {
                pendingMultiExport = chosen
                multiExportLauncher.launch(null)
            } else {
                app.files.export(chosen)
            }
        },
        onDeletePlaylists = { chosen ->
            scope.launch { chosen.forEach { dao.deletePlaylist(it) } }
        },
        onSelectPlaylist = { app.nav.selectedPlaylistId = it.id },
        isFilterOpen = isFilterOpen,
        onCloseFilter = onCloseFilter,
        hasMiniPlayer = data.hasMiniPlayer,
        gridState = app.scrollStates.playlists,
        isTabSelected = isTabSelected
    )
}
