package adnsson.musicplayer.app

import adnsson.musicplayer.data.storage.isInStorage
import adnsson.musicplayer.data.storage.rememberStorageRoots
import androidx.compose.runtime.rememberUpdatedState
import adnsson.musicplayer.R
import adnsson.musicplayer.data.audio.AudioQualityIndex
import adnsson.musicplayer.data.playlist.PlaylistDao
import adnsson.musicplayer.data.prefs.ViewPreferences
import adnsson.musicplayer.data.repository.AudioRepository
import adnsson.musicplayer.model.LibraryTab
import adnsson.musicplayer.model.RootTab
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.navigation.AppNavigator
import adnsson.musicplayer.player.PlayerController
import adnsson.musicplayer.state.AppController
import adnsson.musicplayer.state.AppData
import adnsson.musicplayer.state.LibrarySorting
import adnsson.musicplayer.state.MusicLibrary
import adnsson.musicplayer.state.rememberAppSettings
import adnsson.musicplayer.state.rememberHomeData
import adnsson.musicplayer.state.rememberLibraryLists
import adnsson.musicplayer.state.rememberPinnedAndFavoriteItems
import adnsson.musicplayer.state.rememberPlayStats
import adnsson.musicplayer.state.rememberPlaybackSnapshot
import adnsson.musicplayer.state.rememberPlaylistFileActions
import adnsson.musicplayer.state.rememberPlaylistProgress
import adnsson.musicplayer.state.rememberSearchResults
import adnsson.musicplayer.ui.components.feedback.ExpressiveAppNoteIcon
import adnsson.musicplayer.ui.components.artwork.LocalArtworkRevision
import adnsson.musicplayer.ui.components.artwork.LocalBlurEnabled
import adnsson.musicplayer.ui.components.library.LocalOpenSongDetail
import adnsson.musicplayer.ui.components.library.LocalSelectionSheetHost
import adnsson.musicplayer.ui.components.library.SelectionSheetHost
import adnsson.musicplayer.ui.components.library.SelectionSheetHostState
import adnsson.musicplayer.ui.overlays.DetailOverlays
import adnsson.musicplayer.ui.overlays.EditProfileRootOverlay
import adnsson.musicplayer.ui.overlays.PlayerOverlays
import adnsson.musicplayer.ui.overlays.SettingsAndEqOverlays
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.showToast
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MEDIA_CHANGE_DEBOUNCE_MS = 1500L
private const val STORAGE_SCAN_DELAY_MS = 1500L
private const val SCANNED_STORAGE_KEY = "scanned_storage"
private const val HOME_EXIT_BACK_INTERVAL_MS = 2000L
private const val MIN_INITIAL_SCAN_OVERLAY_MS = 850L
private const val MAX_INITIAL_SCAN_OVERLAY_MS = 8000L

@Composable
fun MusicPlayerRoot(
    repository: AudioRepository,
    playlistDao: PlaylistDao,
    playerController: PlayerController,
    showInitialLibraryUpdatingOverlay: Boolean = false,
    onDismissInitialLibraryUpdatingOverlay: () -> Unit = {},
    openNowPlayingTrigger: Boolean = false,
    onConsumedOpenNowPlayingTrigger: () -> Unit = {},
    externalAudioUri: Uri? = null,
    onConsumedExternalAudioUri: () -> Unit = {},
    pendingRestoreUri: Uri? = null,
    onConsumedPendingRestore: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = rememberAppSettings()
    val viewPrefs = remember(context) { ViewPreferences.get(context) }
    val nav = remember { AppNavigator(viewPrefs) }
    val pagers = rememberRootPagers(settings.hiddenLibraryTabs)
    val scrollStates = rememberLibraryScrollStates()
    val sorting = remember { LibrarySorting(viewPrefs) }
    val searchFocusRequester = remember { FocusRequester() }
    val tabFilterOpenMap = remember { mutableStateMapOf<LibraryTab, Boolean>() }

    val hasPermission by rememberHasAudioPermission(settings.prefs)
    var hasAllFilesAccess by remember { mutableStateOf(repository.hasAllFilesAccess()) }
    val library = remember(repository) { MusicLibrary(repository) { settings.scanFilter } }
    var isRefreshingLibrary by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        val owner = context as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAllFilesAccess = repository.hasAllFilesAccess()
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }

    val canReadLibrary = hasPermission || hasAllFilesAccess

    LaunchedEffect(canReadLibrary, hasAllFilesAccess) {
        if (canReadLibrary) library.reload()
    }

    // Terpisah dari reload supaya library sudah tampil selagi tahun dibaca.
    LaunchedEffect(library.yearFillRequest) {
        if (library.yearFillRequest > 0) library.fillMissingYears()
    }
    
    LaunchedEffect(showInitialLibraryUpdatingOverlay, canReadLibrary) {
        if (!showInitialLibraryUpdatingOverlay) return@LaunchedEffect
        val startMs = SystemClock.elapsedRealtime()
        if (!canReadLibrary) {
            delay(450L)
            onDismissInitialLibraryUpdatingOverlay()
            return@LaunchedEffect
        }
        try {
            library.reload(forceRescan = true)
            val elapsed = SystemClock.elapsedRealtime() - startMs
            if (elapsed < MIN_INITIAL_SCAN_OVERLAY_MS) {
                delay(MIN_INITIAL_SCAN_OVERLAY_MS - elapsed)
            }
        } finally {
            val remaining = MAX_INITIAL_SCAN_OVERLAY_MS - (SystemClock.elapsedRealtime() - startMs)
            if (remaining > 0L) {
                onDismissInitialLibraryUpdatingOverlay()
            } else {
                onDismissInitialLibraryUpdatingOverlay()
            }
        }
    }
    
    LaunchedEffect(canReadLibrary, repository) {
        if (!canReadLibrary) return@LaunchedEffect
        repository.observeMediaStoreChanges().collectLatest {
            delay(MEDIA_CHANGE_DEBOUNCE_MS)
            library.reload()
        }
    }

    val onRefreshLibrary: () -> Unit = {
        if (canReadLibrary && !isRefreshingLibrary) {
            scope.launch {
                isRefreshingLibrary = true
                val startMs = SystemClock.elapsedRealtime()
                try {
                    library.reload(forceRescan = true)
                    val elapsed = SystemClock.elapsedRealtime() - startMs
                    if (elapsed < 550L) {
                        delay(550L - elapsed)
                    }
                    context.showToast(R.string.library_refreshed_message)
                } finally {
                    isRefreshingLibrary = false
                }
            }
        }
    }

    // Cadangan yang dipilih di setup wizard baru bisa dipulihkan setelah library termuat (untuk mencocokkan lagu).
    LaunchedEffect(pendingRestoreUri, library.hasLoaded) {
        val uri = pendingRestoreUri ?: return@LaunchedEffect
        if (!library.hasLoaded) return@LaunchedEffect
        restoreBackupAndRestart(context, uri, settings, playlistDao, playerController, library.allSongs)
        onConsumedPendingRestore()
    }

    val allSongs = library.allSongs
    LaunchedEffect(allSongs) {
        if (allSongs.isNotEmpty()) {
            AudioQualityIndex.refine(context, allSongs)
        }
    }
    val songsById by produceState(initialValue = emptyMap<Long, Song>(), allSongs) {
        value = withContext(Dispatchers.Default) { allSongs.associateBy { it.id } }
    }
    val playlistsState = playlistDao.observeAllPlaylists().collectAsState(initial = emptyList())
    val playlists = playlistsState.value

    val playback = rememberPlaybackSnapshot(playerController)
    val currentSongId = playback.currentSong?.id
    LaunchedEffect(playback.isPlaying) {
        if (playback.isPlaying) nav.isMiniPlayerDismissed = false
    }

    val lists = rememberLibraryLists(allSongs, sorting)
    val storageRoots = rememberStorageRoots(context)
    // Disimpan di prefs supaya perubahan saat app tertutup juga terdeteksi.
    val storageSignature = storageRoots.map { it.path }.sorted().joinToString("|")
    LaunchedEffect(storageSignature, canReadLibrary) {
        if (!canReadLibrary) return@LaunchedEffect
        val scanned = settings.prefs.getString(SCANNED_STORAGE_KEY, null)
        if (scanned != null && scanned != storageSignature) {
            // Beri waktu sistem menyelesaikan pemasangan sebelum dipindai.
            delay(STORAGE_SCAN_DELAY_MS)
            library.onStorageChanged()
        }
        settings.prefs.edit().putString(SCANNED_STORAGE_KEY, storageSignature).apply()
    }
    val storageKinds = storageRoots.map { it.kind }.distinct()
    // Pilihan diabaikan selama penyimpanannya tidak terpasang.
    val storageFilter = settings.libraryStorage?.takeIf { storageKinds.size > 1 && it in storageKinds }
    val libraryLists = if (storageFilter == null) {
        lists
    } else {
        val storageSongs = remember(allSongs, storageRoots, storageFilter) {
            val paths = storageRoots.filter { it.kind == storageFilter }.map { it.path }
            allSongs.filter { song -> paths.any { song.filePath.isInStorage(it) } }
        }
        rememberLibraryLists(storageSongs, sorting)
    }
    val search = rememberSearchResults(lists, playlists, nav.search.query, nav.search.filter)
    val stats = rememberPlayStats(allSongs, currentSongId, playback.isPlaying)
    val home = rememberHomeData(allSongs, songsById, stats)
    val pinnedItems = rememberPinnedAndFavoriteItems(settings.pinnedHomeKeys, settings.favoriteSongIds, allSongs, songsById, playlists)
    val playlistProgress = rememberPlaylistProgress(playlists, songsById, currentSongId)

    val actions = rememberSongActions(playerController, nav, playlistDao, playlistsState, library)
    val files = rememberPlaylistFileActions(repository, playlistDao, allSongs, songsById)

    LaunchedEffect(settings.scanFilter) { library.onScanFilterChanged() }
    val latestRefreshLibrary by rememberUpdatedState(onRefreshLibrary)

    val app = remember(repository, playlistDao, playerController, settings, nav, pagers, actions, files) {
        AppController(
            repository = repository,
            playlistDao = playlistDao,
            player = playerController,
            settings = settings,
            nav = nav,
            pagers = pagers,
            scrollStates = scrollStates,
            sorting = sorting,
            actions = actions,
            files = files,
            scope = scope,
            searchFocusRequester = searchFocusRequester,
            library = library,
            scanNow = { latestRefreshLibrary() },
            isScanning = { isRefreshingLibrary }
        )
    }

    val isHiddenRootTab = nav.isOnMainTabs &&
        pagers.activeRootTab == RootTab.SETTINGS

    val hasActiveMiniPlayer = playback.currentSong != null &&
        !nav.isMiniPlayerDismissed &&
        !nav.showSettingsModal &&
        !nav.showStandaloneEqualizer &&
        nav.newPlaylistForSongs == null &&
        !isHiddenRootTab &&
        (!settings.miniPlayerRootOnly || nav.isOnMainTabs)

    val data = AppData(
        allSongs = allSongs,
        songsById = songsById,
        playlists = playlists,
        lists = lists,
        libraryLists = libraryLists,
        storageKinds = storageKinds,
        storageFilter = storageFilter,
        search = search,
        stats = stats,
        home = home,
        pinnedAndFavoriteItems = pinnedItems,
        playlistProgress = playlistProgress,
        playback = playback,
        hasMiniPlayer = hasActiveMiniPlayer
    )

    SessionEffects(
        repository = repository,
        player = playerController,
        nav = nav,
        allSongs = allSongs,
        songsById = songsById,
        hasPermission = hasPermission,
        externalAudioUri = externalAudioUri,
        onConsumedExternalAudioUri = onConsumedExternalAudioUri,
        openNowPlayingTrigger = openNowPlayingTrigger,
        onConsumedOpenNowPlayingTrigger = onConsumedOpenNowPlayingTrigger
    )
    AppBackHandler(app)
    SearchFocusEffects(app)

    val isAtHomeRoot = !nav.hasOverlayOnTop &&
        !nav.isHomeEditMode &&
        !nav.search.isActive &&
        nav.newPlaylistForSongs == null &&
        pagers.activeRootTab == RootTab.HOME &&
        pagers.root.targetPage == RootTab.HOME.ordinal

    var exitArmed by remember { mutableStateOf(false) }

    LaunchedEffect(exitArmed) {
        if (exitArmed) {
            delay(HOME_EXIT_BACK_INTERVAL_MS)
            exitArmed = false
        }
    }

    LaunchedEffect(isAtHomeRoot) {
        if (!isAtHomeRoot) {
            exitArmed = false
        }
    }

    BackHandler(enabled = isAtHomeRoot && !exitArmed) {
        exitArmed = true
        context.showToast(R.string.press_back_again_to_exit)
    }

    val isLibraryTabFilterOpen = nav.isOnMainTabs &&
        pagers.activeRootTab == RootTab.LIBRARY &&
        tabFilterOpenMap[pagers.activeLibraryTab] == true

    BackHandler(enabled = isLibraryTabFilterOpen) {
        tabFilterOpenMap[pagers.activeLibraryTab] = false
    }

    val selectionSheetHost = remember { SelectionSheetHostState() }

    CompositionLocalProvider(
        LocalSelectionSheetHost provides selectionSheetHost,
        LocalBlurEnabled provides settings.blurEffectsEnabled,
        LocalArtworkRevision provides library.artworkRevision,
        LocalOpenSongDetail provides { song -> nav.selectedSongDetail = song }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            RootScaffold(
                app = app,
                data = data,
                tabFilterOpenMap = tabFilterOpenMap,
                isRefreshingLibrary = isRefreshingLibrary,
                onRefreshLibrary = onRefreshLibrary
            )
            Box(modifier = Modifier.fillMaxSize().zIndex(10f)) {
                DetailOverlays(app, data)
            }
            // Di atas tab, miniplayer, dan halaman detail; di bawah Now Playing.
            SelectionSheetHost(selectionSheetHost, Modifier.zIndex(20f))
            Box(modifier = Modifier.fillMaxSize().zIndex(30f)) {
                PlayerOverlays(app, data)
            }
            Box(modifier = Modifier.fillMaxSize().zIndex(40f)) {
                SettingsAndEqOverlays(app, data)
            }
            
            Box(modifier = Modifier.fillMaxSize().zIndex(45f)) {
                EditProfileRootOverlay(
                    visible = nav.showEditProfileOverlay,
                    initialName = settings.userName,
                    initialAvatarUri = settings.userAvatarUri,
                    initialBannerUri = settings.userBannerUri,
                    fallbackBannerArtUri = data.currentSong?.albumArtUri
                        ?: data.home.historySongs.firstOrNull()?.albumArtUri
                        ?: data.allSongs.firstOrNull()?.albumArtUri,
                    onDismiss = { nav.showEditProfileOverlay = false },
                    onSave = { newName, newAvatarUri ->
                        settings.updateProfile(newName, newAvatarUri)
                        nav.showEditProfileOverlay = false
                    },
                    onSaveBanner = { settings.updateBanner(it) }
                )
            }
            AnimatedVisibility(
                visible = showInitialLibraryUpdatingOverlay,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(260)),
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(50f)
            ) {
                UpdatingLibraryOverlay(songCount = allSongs.size)
            }
        }
    }
}

@Composable
private fun UpdatingLibraryOverlay(songCount: Int) {
    val infiniteTransition = rememberInfiniteTransition(label = "updating_library_pulse")
    val cardPulse by infiniteTransition.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.015f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "updating_card_pulse"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
            .padding(horizontal = Dimens.Space28)
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 4.dp,
            modifier = Modifier
                .graphicsLayer {
                    scaleX = cardPulse
                    scaleY = cardPulse
                }
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Dimens.Space14),
                modifier = Modifier.padding(horizontal = Dimens.Space28, vertical = Dimens.Space28)
            ) {
                ExpressiveAppNoteIcon(
                    isPlaying = true,
                    containerSize = 84.dp,
                    badgeSize = 42.dp,
                    iconSize = 22.dp
                )

                Text(
                    text = stringResource(R.string.updating_library_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = if (songCount > 0) {
                        stringResource(R.string.updating_library_found_format, songCount)
                    } else {
                        stringResource(R.string.updating_library_subtitle)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                LinearProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .padding(top = Dimens.Space4)
                        .width(190.dp)
                        .height(6.dp)
                        .clip(CircleShape)
                )

                AnimatedVisibility(
                    visible = songCount > 0,
                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.9f),
                    exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.9f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.Space6),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                            .padding(horizontal = Dimens.Space12, vertical = Dimens.Space4)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = stringResource(R.string.songs_count_format, songCount),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}
