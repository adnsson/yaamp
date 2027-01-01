package adnsson.musicplayer.app

import adnsson.musicplayer.ui.components.library.LibraryMenuSheet
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import adnsson.musicplayer.ui.screens.settings.SettingsCategory
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import adnsson.musicplayer.data.audio.AudioQualityIndex
import adnsson.musicplayer.ui.components.library.LocalSelectionSheetHost
import adnsson.musicplayer.ui.components.feedback.lockTouches
import adnsson.musicplayer.R
import adnsson.musicplayer.model.LibraryTab
import adnsson.musicplayer.model.RootTab
import adnsson.musicplayer.state.AppController
import adnsson.musicplayer.state.AppData
import adnsson.musicplayer.ui.components.feedback.ExpressivePullToRefreshBox
import adnsson.musicplayer.ui.components.library.LibraryTopTabHeader
import adnsson.musicplayer.ui.components.buttons.StandaloneSearchPillButton
import adnsson.musicplayer.ui.screens.home.HomeMorphingTopBar
import adnsson.musicplayer.ui.screens.home.HomePage
import adnsson.musicplayer.ui.screens.library.LibraryPage
import adnsson.musicplayer.ui.screens.search.SearchPage
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private const val SWIPE_UP_RESTORE_MINI_PLAYER_DP = 28

@Composable
fun RootScaffold(
    app: AppController,
    data: AppData,
    tabFilterOpenMap: MutableMap<LibraryTab, Boolean> = remember { mutableStateMapOf() },
    isRefreshingLibrary: Boolean = false,
    onRefreshLibrary: () -> Unit = {}
) {
    val pagers = app.pagers
    val activeRootTab = pagers.activeRootTab
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val activeLibraryTab = pagers.activeLibraryTab
    val isLibraryFilterOpen = activeRootTab == RootTab.LIBRARY && tabFilterOpenMap[activeLibraryTab] == true

    BackHandler(enabled = isLibraryFilterOpen) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        tabFilterOpenMap[activeLibraryTab] = false
    }
    val shouldHandleLibraryBack = activeRootTab == RootTab.LIBRARY &&
        !pagers.isSearchActive &&
        !isLibraryFilterOpen &&
        !app.nav.returnToStatsOnBack &&
        app.nav.isOnMainTabs

    BackHandler(enabled = shouldHandleLibraryBack) {
        val currentPage = pagers.library.currentPage
        app.scope.launch {
            if (currentPage > 0) {
                pagers.library.animateScrollToPage(currentPage - 1)
            } else {
                pagers.root.animateScrollToPage(RootTab.HOME.ordinal)
            }
        }
    }

    // Mode edit beranda ditutup (perubahan dibuang) begitu pindah tab.
    LaunchedEffect(activeRootTab) {
        if (activeRootTab != RootTab.HOME) app.nav.isHomeEditMode = false
    }

    val isLibrarySelecting = activeRootTab == RootTab.LIBRARY &&
        LocalSelectionSheetHost.current?.isActive == true

    LaunchedEffect(activeRootTab) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        if (activeRootTab != RootTab.LIBRARY && tabFilterOpenMap.isNotEmpty()) {
            tabFilterOpenMap.clear()
        }
    }

    LaunchedEffect(pagers.activeLibraryTab) {
        val current = pagers.activeLibraryTab
        val hasOtherOpen = tabFilterOpenMap.any { (tab, open) -> tab != current && open }
        if (hasOtherOpen) {
            tabFilterOpenMap.clear()
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    Scaffold(
        containerColor = if (activeRootTab == RootTab.LIBRARY) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.background
        },
        topBar = {
            Box(modifier = Modifier.lockTouches(isLibrarySelecting)) {
                RootTopBar(app, data, tabFilterOpenMap)
            }
        },
        bottomBar = {
            Box(modifier = Modifier.lockTouches(isLibrarySelecting)) {
                RootBottomBar(app, data, tabFilterOpenMap)
            }
        }
    ) { innerPadding ->
        HorizontalPager(
            state = pagers.root,
            userScrollEnabled = !isLibrarySelecting,
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagers.root,
                snapPositionalThreshold = 0.18f
            ),
            modifier = Modifier.fillMaxSize()
        ) { rootPage ->
            when (pagers.rootTabs[rootPage]) {
                RootTab.HOME -> HomePage(app, data, innerPadding)
                RootTab.LIBRARY -> ExpressivePullToRefreshBox(
                    isRefreshing = isRefreshingLibrary,
                    onRefresh = onRefreshLibrary,
                    topInsetPadding = innerPadding.calculateTopPadding()
                ) {
                    LibraryPage(
                        app = app,
                        data = data,
                        innerPadding = innerPadding,
                        currentSong = data.currentSong,
                        tabFilterOpenMap = tabFilterOpenMap
                    )
                }
                RootTab.SETTINGS -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = innerPadding.calculateBottomPadding())
                    ) {
                        AppSettingsScreen(app, data) {
                            app.scope.launch { pagers.root.animateScrollToPage(RootTab.HOME.ordinal) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RootTopBar(
    app: AppController,
    data: AppData,
    tabFilterOpenMap: MutableMap<LibraryTab, Boolean>
) {
    val nav = app.nav
    val pagers = app.pagers
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    when (pagers.activeRootTab) {
        RootTab.HOME -> HomeMorphingTopBar(
            userName = app.settings.userName,
            userAvatarUri = app.settings.userAvatarUri,
            collapseProgress = nav.homeCollapseProgress,
            onAvatarClick = { nav.showEditProfileOverlay = true },
            isPlaying = data.isPlaying,
            isEditMode = nav.isHomeEditMode,
            onEnterEditMode = { nav.isHomeEditMode = true },
            onCancelEditMode = { nav.isHomeEditMode = false },
            onDoneEditMode = { nav.homeEditSaveSignal++ }
        )

        RootTab.LIBRARY -> {
            val activeLibraryTab = pagers.activeLibraryTab
            val isTabFilterOpen = tabFilterOpenMap[activeLibraryTab] == true

            LibraryTopTabHeader(
                selectedTab = activeLibraryTab,
                tabs = pagers.libraryTabs,
                storageKinds = data.storageKinds,
                storageFilter = data.storageFilter,
                onSelectStorage = app.settings::updateLibraryStorage,
                onOpenTabSettings = {
                    app.nav.openSettings(SettingsCategory.LIBRARY_TABS, returnToLyrics = false)
                },
                onSelectTab = { targetTab ->
                    val idx = pagers.libraryTabs.indexOf(targetTab)
                    if (idx >= 0) {
                        // Lepas fokus dulu agar kolom cari tidak menarik pager kembali.
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        app.scope.launch { pagers.library.animateScrollToPage(idx) }
                    }
                },
                trailingActions = {
                    val isSearchTab = activeLibraryTab == LibraryTab.SEARCH
                    val songFilter = app.sorting.songFilter
                    val refinedQualities = AudioQualityIndex.refined
                    val filteredSongCount = remember(data.libraryLists.songs, songFilter, refinedQualities) {
                        if (songFilter.isActive) data.libraryLists.songs.count(songFilter::matches)
                        else data.libraryLists.songs.size
                    }
                    StandaloneSearchPillButton(
                        isActive = isTabFilterOpen,
                        contentDescription = stringResource(R.string.nav_search),
                        count = when (activeLibraryTab) {
                            LibraryTab.SONGS -> filteredSongCount
                            LibraryTab.ARTISTS -> data.libraryLists.artists.size
                            LibraryTab.ALBUMS -> data.libraryLists.albums.size
                            LibraryTab.FOLDERS -> pagers.shownFolderCount
                            LibraryTab.PLAYLISTS -> data.playlists.size
                            LibraryTab.GENRES -> data.libraryLists.genres.size
                            LibraryTab.YEARS -> data.libraryLists.years.size
                            LibraryTab.SEARCH -> null
                        },
                        onClick = onClick@{
                            if (isSearchTab) {
                                nav.search.focusRequest++
                                return@onClick
                            }
                            val nextState = !isTabFilterOpen
                            if (!nextState) {
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                            }
                            tabFilterOpenMap[activeLibraryTab] = nextState
                        }
                    )
                }
            )
        }

        RootTab.SETTINGS -> Unit
    }
}

@Composable
private fun RootBottomBar(
    app: AppController,
    data: AppData,
    tabFilterOpenMap: MutableMap<LibraryTab, Boolean>
) {
    val nav = app.nav
    val pagers = app.pagers
    val hasSong = data.currentSong != null
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var showLibraryMenu by remember { mutableStateOf(false) }

    NavigationBar(
        modifier = Modifier.pointerInput(hasSong, nav.isMiniPlayerDismissed) {
            var totalDragY = 0f
            detectVerticalDragGestures(
                onDragStart = { totalDragY = 0f },
                onVerticalDrag = { change, dragAmount ->
                    if (hasSong && nav.isMiniPlayerDismissed) change.consume()
                    totalDragY += dragAmount
                },
                onDragEnd = {
                    if (totalDragY < -SWIPE_UP_RESTORE_MINI_PLAYER_DP.dp.toPx() && hasSong && nav.isMiniPlayerDismissed) {
                        nav.isMiniPlayerDismissed = false
                    }
                    totalDragY = 0f
                },
                onDragCancel = { totalDragY = 0f }
            )
        }
    ) {
        val navItems = listOf(
            Triple(RootTab.HOME, Icons.Rounded.Home, stringResource(R.string.tab_home)),
            Triple(RootTab.LIBRARY, Icons.Rounded.LibraryMusic, stringResource(R.string.nav_library)),
            Triple(null, Icons.Rounded.Search, stringResource(R.string.nav_search)),
            Triple(RootTab.SETTINGS, Icons.Rounded.Settings, stringResource(R.string.settings_title))
        )
        val searchPage = pagers.libraryTabs.indexOf(LibraryTab.SEARCH)
        navItems.forEach { (tab, icon, label) ->
            val iconScale = remember { Animatable(1f) }
            val isSelected = when (tab) {
                null -> pagers.isSearchActive
                RootTab.LIBRARY -> pagers.activeRootTab == tab && !pagers.isSearchActive
                else -> pagers.activeRootTab == tab
            }
            // Tekan lama tab Library membuka menu tujuan.
            val interaction = remember { MutableInteractionSource() }
            var isLongPress by remember { mutableStateOf(false) }
            val haptic = LocalHapticFeedback.current
            val longPressMillis = LocalViewConfiguration.current.longPressTimeoutMillis
            if (tab == RootTab.LIBRARY) {
                LaunchedEffect(interaction) {
                    interaction.interactions.collectLatest { event ->
                        if (event is PressInteraction.Press) {
                            isLongPress = false
                            delay(longPressMillis)
                            isLongPress = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            showLibraryMenu = true
                        }
                    }
                }
            }
            NavigationBarItem(
                selected = isSelected,
                interactionSource = interaction,
                onClick = onClick@{
                    // Lepas setelah tekan lama tidak dihitung sebagai ketukan.
                    if (isLongPress) {
                        isLongPress = false
                        return@onClick
                    }
                    // Ikon menciut lalu kembali ke bentuk semula.
                    app.scope.launch {
                        iconScale.animateTo(0.7f, tween(90))
                        iconScale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 500f))
                    }
                    // Ketuk lagi tab Search yang sudah aktif: fokus ke kolom cari dan buka keyboard.
                    if (tab == null && pagers.isSearchActive) {
                        nav.search.focusRequest++
                        return@onClick
                    }
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    if (tabFilterOpenMap.isNotEmpty()) {
                        tabFilterOpenMap.clear()
                    }
                    app.scope.launch {
                        val onLibrary = pagers.activeRootTab == RootTab.LIBRARY
                        when (tab) {
                            null -> {
                                pagers.library.requestScrollToPage(searchPage)
                                pagers.root.scrollToPage(RootTab.LIBRARY.ordinal)
                            }
                            RootTab.LIBRARY -> when {
                                pagers.library.currentPage == searchPage -> {
                                    val targetPage = (searchPage - 1).coerceAtLeast(0)
                                    pagers.library.scrollToPage(targetPage)
                                    pagers.root.scrollToPage(RootTab.LIBRARY.ordinal)
                                }
                                onLibrary -> pagers.library.animateScrollToPage(0)
                                else -> pagers.root.animateScrollToPage(tab.ordinal)
                            }
                            else -> pagers.root.animateScrollToPage(tab.ordinal)
                        }
                    }
                },
                icon = {
                    Icon(
                        icon,
                        contentDescription = label,
                        modifier = Modifier.graphicsLayer {
                            scaleX = iconScale.value
                            scaleY = iconScale.value
                        }
                    )
                },
                label = { Text(label, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) }
            )
        }
    }
    if (showLibraryMenu) {
        LibraryMenuSheet(
            selectedTab = pagers.activeLibraryTab.takeIf { pagers.activeRootTab == RootTab.LIBRARY },
            tabs = pagers.libraryTabs,
            onSelectTab = { target ->
                val index = pagers.libraryTabs.indexOf(target)
                if (index >= 0) {
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    tabFilterOpenMap.clear()
                    app.scope.launch {
                        pagers.library.requestScrollToPage(index)
                        pagers.root.animateScrollToPage(RootTab.LIBRARY.ordinal)
                    }
                }
            },
            onOpenTabSettings = { nav.openSettings(SettingsCategory.LIBRARY_TABS, returnToLyrics = false) },
            storageKinds = data.storageKinds,
            storageFilter = data.storageFilter,
            onSelectStorage = app.settings::updateLibraryStorage,
            onDismiss = { showLibraryMenu = false }
        )
    }
}
