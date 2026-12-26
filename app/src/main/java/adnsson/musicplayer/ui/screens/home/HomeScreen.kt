package adnsson.musicplayer.ui.screens.home

import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.HomePinnedFavoriteItem
import adnsson.musicplayer.model.HomeSongCollection
import adnsson.musicplayer.model.HomeTopLists
import adnsson.musicplayer.model.LocalMix
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.home.HomeGreetingSection
import adnsson.musicplayer.ui.components.home.HomeMixesSection
import adnsson.musicplayer.ui.components.home.HomePinnedFavoritesSection
import adnsson.musicplayer.ui.components.home.HomeSectionDrafts
import adnsson.musicplayer.ui.components.home.HomeShortcutsSection
import adnsson.musicplayer.ui.components.home.HomeSuggestionsSection
import adnsson.musicplayer.ui.components.home.HomeTopAlbumsSection
import adnsson.musicplayer.ui.components.home.HomeTopArtistsSection
import adnsson.musicplayer.ui.components.home.rememberHomeSuggestions
import adnsson.musicplayer.ui.screens.settings.HomeSectionType
import adnsson.musicplayer.ui.theme.Dimens
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

@Composable
fun HomeScreen(
    songs: List<Song>,
    lastAddedSongs: List<Song>,
    mostPlayedSongs: List<Song>,
    historySongs: List<Song>,
    playCounts: Map<Long, Int> = emptyMap(),
    topLists: HomeTopLists = HomeTopLists.Empty,
    localMixes: List<LocalMix> = emptyList(),
    pinnedAndFavoriteItems: List<HomePinnedFavoriteItem> = emptyList(),
    currentSong: Song? = null,
    isPlaying: Boolean = false,
    hasMiniPlayer: Boolean = (currentSong != null),
    bottomPadding: Dp = 80.dp,
    showGreeting: Boolean = true,
    showShortcuts: Boolean = true,
    showPinnedFavorites: Boolean = true,
    showSuggestions: Boolean = true,
    showTopArtists: Boolean = true,
    showTopAlbums: Boolean = true,
    showMixes: Boolean = true,
    isEditMode: Boolean = false,
    editSaveSignal: Int = 0,
    onApplyHomeSections: (Set<HomeSectionType>) -> Unit = {},
    userName: String = "Buddy",
    userAvatarUri: Uri? = null,
    userBannerUri: Uri? = null,
    onOpenCollection: (HomeSongCollection) -> Unit,
    onOpenPinnedOverlay: () -> Unit = {},
    onOpenFavoriteOverlay: () -> Unit = {},
    onOpenAllTopArtists: () -> Unit = {},
    onOpenAllTopAlbums: () -> Unit = {},
    onPlaySongs: (List<Song>, Int) -> Unit,
    onTogglePlayPause: (() -> Unit)? = null,
    onShuffleAll: () -> Unit,
    onOpenArtist: (String) -> Unit = {},
    onOpenAlbum: (AlbumGroup) -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    onToggleEqualizer: (Boolean) -> Unit = {},
    isBitPerfectEnabled: Boolean = false,
    onToggleBitPerfect: () -> Unit = {},
    onOpenBitPerfectSettings: () -> Unit = {},
    canOpenLyrics: Boolean = false,
    onOpenLyrics: () -> Unit = {},
    isEqEnabled: Boolean = false,
    activeEqPreset: String? = null,
    onOpenListeningStats: () -> Unit = {},
    onCollapseProgressChanged: (Float) -> Unit = {},
    onOpenEditProfile: () -> Unit = {}
) {
    val density = LocalDensity.current
    val listState = rememberLazyListState()

    val drafts = remember {
        HomeSectionDrafts(showGreeting, showShortcuts, showPinnedFavorites, showSuggestions, showTopArtists, showTopAlbums, showMixes)
    }

    LaunchedEffect(isEditMode, showGreeting, showShortcuts, showPinnedFavorites, showSuggestions, showTopArtists, showTopAlbums, showMixes) {
        if (!isEditMode) {
            drafts.reset(showGreeting, showShortcuts, showPinnedFavorites, showSuggestions, showTopArtists, showTopAlbums, showMixes)
        }
    }

    LaunchedEffect(editSaveSignal) {
        if (editSaveSignal > 0) {
            onApplyHomeSections(drafts.enabledSections())
        }
    }

    val effectiveGreeting = if (isEditMode) drafts.greeting else showGreeting
    val effectiveShortcuts = if (isEditMode) drafts.shortcuts else showShortcuts
    val effectivePinnedFavorites = if (isEditMode) drafts.pinnedFavorites else showPinnedFavorites
    val effectiveSuggestions = if (isEditMode) drafts.suggestions else showSuggestions
    val effectiveTopArtists = if (isEditMode) drafts.topArtists else showTopArtists
    val effectiveTopAlbums = if (isEditMode) drafts.topAlbums else showTopAlbums
    val effectiveMixes = if (isEditMode) drafts.mixes else showMixes

    val suggestionsData = rememberHomeSuggestions(songs)
    val totalPlayCount = remember(playCounts) { playCounts.values.sum() }

    val collapseThresholdPx = remember(density) { with(density) { 150.dp.toPx() } }
    val rawCollapseProgress by remember(effectiveGreeting, collapseThresholdPx) {
        derivedStateOf {
            if (!effectiveGreeting) {
                if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 20) 1f else 0f
            } else {
                when {
                    listState.firstVisibleItemIndex > 0 -> 1f
                    else -> (listState.firstVisibleItemScrollOffset / collapseThresholdPx).coerceIn(0f, 1f)
                }
            }
        }
    }

    LaunchedEffect(rawCollapseProgress) {
        onCollapseProgressChanged(rawCollapseProgress)
    }

    val pinnedItems = remember(pinnedAndFavoriteItems) {
        pinnedAndFavoriteItems.filter { it.isPinned }
    }
    val favoriteItems = remember(pinnedAndFavoriteItems) {
        pinnedAndFavoriteItems.filter { it.isFavorite }
    }
    val pinnedCoverUris = remember(pinnedItems) {
        pinnedItems.mapNotNull { it.coverUri }.distinct().take(4)
    }
    val favoriteCoverUris = remember(favoriteItems) {
        favoriteItems.mapNotNull { it.coverUri }.distinct().take(4)
    }

    val top10Artists = topLists.artists
    val top10Albums = topLists.albums
    val topArtistsRow = remember(top10Artists) { top10Artists.take(8) }
    val topAlbumsRow = remember(top10Albums) { top10Albums.take(8) }

    val fallbackArtUri = remember(
        currentSong?.albumArtUri,
        historySongs.firstOrNull()?.albumArtUri,
        songs.firstOrNull()?.albumArtUri
    ) {
        currentSong?.albumArtUri
            ?: historySongs.firstOrNull()?.albumArtUri
            ?: songs.firstOrNull()?.albumArtUri
    }
    val effectiveBannerArtUri = userBannerUri ?: fallbackArtUri

    val resolvedBottomPadding = bottomPadding + if (hasMiniPlayer) 96.dp else Dimens.Space20

    val itemPlacementSpec = remember {
        spring<IntOffset>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        )
    }
    val editSectionEnter = remember {
        expandVertically(
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            expandFrom = Alignment.Top
        ) + fadeIn(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing))
    }
    val editSectionExit = remember {
        shrinkVertically(
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            shrinkTowards = Alignment.Top
        ) + fadeOut(animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing))
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = resolvedBottomPadding),
            modifier = Modifier.fillMaxSize()
        ) {
            if (effectiveGreeting || isEditMode) {
                item(key = "greeting_banner") {
                    HomeGreetingSection(
                        isEditMode = isEditMode,
                        draftEnabled = drafts.greeting,
                        onDraftChange = { drafts.greeting = it },
                        visible = effectiveGreeting,
                        enter = editSectionEnter,
                        exit = editSectionExit,
                        userName = userName,
                        avatarUri = userAvatarUri,
                        bannerArtUri = effectiveBannerArtUri,
                        hasCustomBanner = userBannerUri != null,
                        collapseProgress = rawCollapseProgress,
                        onEditProfile = onOpenEditProfile,
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(180, easing = FastOutSlowInEasing),
                            placementSpec = itemPlacementSpec,
                            fadeOutSpec = tween(140, easing = FastOutSlowInEasing)
                        )
                    )
                }
            }

            if (effectiveShortcuts || isEditMode) {
                item(key = "qs_tiles") {
                    HomeShortcutsSection(
                        songs = songs,
                        historySongs = historySongs,
                        lastAddedSongs = lastAddedSongs,
                        mostPlayedSongs = mostPlayedSongs,
                        totalPlayCount = totalPlayCount,
                        isEqEnabled = isEqEnabled,
                        activeEqPreset = activeEqPreset,
                        isEditMode = isEditMode,
                        draftEnabled = drafts.shortcuts,
                        onDraftChange = { drafts.shortcuts = it },
                        visible = effectiveShortcuts,
                        onOpenCollection = onOpenCollection,
                        onShuffleAll = onShuffleAll,
                        onOpenListeningStats = onOpenListeningStats,
                        onOpenEqualizer = onOpenEqualizer,
                        onToggleEqualizer = onToggleEqualizer,
                        isBitPerfectEnabled = isBitPerfectEnabled,
                        onToggleBitPerfect = onToggleBitPerfect,
                        onOpenBitPerfectSettings = onOpenBitPerfectSettings,
                        canOpenLyrics = canOpenLyrics,
                        onOpenLyrics = onOpenLyrics,
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(180, easing = FastOutSlowInEasing),
                            placementSpec = itemPlacementSpec,
                            fadeOutSpec = tween(140, easing = FastOutSlowInEasing)
                        )
                    )
                }
            }

            if ((effectivePinnedFavorites && (pinnedItems.isNotEmpty() || favoriteItems.isNotEmpty())) || isEditMode) {
                item(key = "pinned_favorites_section") {
                    HomePinnedFavoritesSection(
                        pinnedCount = pinnedItems.size,
                        pinnedCoverUris = pinnedCoverUris,
                        favoriteCount = favoriteItems.size,
                        favoriteCoverUris = favoriteCoverUris,
                        isEditMode = isEditMode,
                        draftEnabled = drafts.pinnedFavorites,
                        onDraftChange = { drafts.pinnedFavorites = it },
                        visible = effectivePinnedFavorites,
                        onOpenPinnedOverlay = onOpenPinnedOverlay,
                        onOpenFavoriteOverlay = onOpenFavoriteOverlay,
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(180, easing = FastOutSlowInEasing),
                            placementSpec = itemPlacementSpec,
                            fadeOutSpec = tween(140, easing = FastOutSlowInEasing)
                        )
                    )
                }
            }

            if (effectiveSuggestions || isEditMode) {
                item(key = "suggestions_section") {
                    HomeSuggestionsSection(
                        suggestionsData = suggestionsData,
                        songs = songs,
                        historySongs = historySongs,
                        mostPlayedSongs = mostPlayedSongs,
                        lastAddedSongs = lastAddedSongs,
                        isEditMode = isEditMode,
                        draftEnabled = drafts.suggestions,
                        onDraftChange = { drafts.suggestions = it },
                        visible = effectiveSuggestions,
                        onPlaySongs = onPlaySongs,
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(180, easing = FastOutSlowInEasing),
                            placementSpec = itemPlacementSpec,
                            fadeOutSpec = tween(140, easing = FastOutSlowInEasing)
                        )
                    )
                }
            }

            if ((effectiveTopArtists && topArtistsRow.isNotEmpty()) || isEditMode) {
                item(key = "top_artists_section") {
                    HomeTopArtistsSection(
                        artists = topArtistsRow,
                        isEditMode = isEditMode,
                        draftEnabled = drafts.topArtists,
                        onDraftChange = { drafts.topArtists = it },
                        visible = effectiveTopArtists && topArtistsRow.isNotEmpty(),
                        onOpenAllTopArtists = onOpenAllTopArtists,
                        onOpenArtist = onOpenArtist,
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(180, easing = FastOutSlowInEasing),
                            placementSpec = itemPlacementSpec,
                            fadeOutSpec = tween(140, easing = FastOutSlowInEasing)
                        )
                    )
                }
            }

            if ((effectiveTopAlbums && topAlbumsRow.isNotEmpty()) || isEditMode) {
                item(key = "top_albums_section") {
                    HomeTopAlbumsSection(
                        albums = topAlbumsRow,
                        isEditMode = isEditMode,
                        draftEnabled = drafts.topAlbums,
                        onDraftChange = { drafts.topAlbums = it },
                        visible = effectiveTopAlbums && topAlbumsRow.isNotEmpty(),
                        onOpenAllTopAlbums = onOpenAllTopAlbums,
                        onOpenAlbum = onOpenAlbum,
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(180, easing = FastOutSlowInEasing),
                            placementSpec = itemPlacementSpec,
                            fadeOutSpec = tween(140, easing = FastOutSlowInEasing)
                        )
                    )
                }
            }

            if ((effectiveMixes && localMixes.isNotEmpty()) || isEditMode) {
                item(key = "mixes_section") {
                    HomeMixesSection(
                        mixes = localMixes,
                        isEditMode = isEditMode,
                        draftEnabled = drafts.mixes,
                        onDraftChange = { drafts.mixes = it },
                        visible = effectiveMixes && localMixes.isNotEmpty(),
                        onOpenCollection = onOpenCollection,
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(180, easing = FastOutSlowInEasing),
                            placementSpec = itemPlacementSpec,
                            fadeOutSpec = tween(140, easing = FastOutSlowInEasing)
                        )
                    )
                }
            }
        }
    }
}
