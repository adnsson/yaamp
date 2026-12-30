package adnsson.musicplayer.ui.screens.detail

import adnsson.musicplayer.ui.components.sheet.LibraryItemOptionsSheet
import adnsson.musicplayer.ui.components.feedback.TapLock
import adnsson.musicplayer.R
import adnsson.musicplayer.data.prefs.rememberPersistedBoolean
import adnsson.musicplayer.data.prefs.rememberPersistedEnum
import adnsson.musicplayer.data.repository.ArtistBio
import adnsson.musicplayer.data.repository.ArtistBioRepository
import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.AlbumSortOption
import adnsson.musicplayer.model.ArtistGroup
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.model.SongSortOption
import adnsson.musicplayer.ui.components.artwork.ArtistPhotoViewer
import adnsson.musicplayer.ui.components.detail.ArtistAlbumsAndSongsHeader
import adnsson.musicplayer.ui.components.detail.ArtistBioSheet
import adnsson.musicplayer.ui.components.detail.ArtistDetailHero
import adnsson.musicplayer.ui.components.detail.ArtistOptionsSheet
import adnsson.musicplayer.ui.components.detail.ArtistSelectionBars
import adnsson.musicplayer.ui.components.detail.ArtistSongRow
import adnsson.musicplayer.ui.components.detail.DetailBackdrop
import adnsson.musicplayer.ui.components.detail.DetailBarButton
import adnsson.musicplayer.ui.components.detail.DetailTopBar
import adnsson.musicplayer.ui.components.detail.SongActionDialogs
import adnsson.musicplayer.ui.components.detail.artistSongRows
import adnsson.musicplayer.ui.components.detail.buildCategorizedArtistSongs
import adnsson.musicplayer.ui.components.detail.buildSortedArtistAlbums
import adnsson.musicplayer.ui.components.detail.rememberArtistPhotoState
import adnsson.musicplayer.ui.components.detail.rememberDetailCollapse
import adnsson.musicplayer.ui.components.scroll.PillScrollbar
import adnsson.musicplayer.ui.components.scroll.scrollableRoundedPanel
import adnsson.musicplayer.util.dateAddedBucketLabel
import adnsson.musicplayer.util.durationBucketLabel
import adnsson.musicplayer.util.formatDuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
fun ArtistDetailScreen(
    artist: ArtistGroup,
    playlists: List<PlaylistEntity>,
    allSongsMap: Map<Long, Song> = emptyMap(),
    currentSongId: Long?,
    isPlaying: Boolean = true,
    hasMiniPlayer: Boolean = false,
    isPinnedToHome: Boolean = false,
    onTogglePinArtistToHome: (() -> Unit)? = null,
    pinnedAlbumIds: Set<Long> = emptySet(),
    onTogglePinAlbumToHome: ((AlbumGroup) -> Unit)? = null,
    favoriteSongIds: Set<Long> = emptySet(),
    onToggleFavoriteSongs: ((List<Song>) -> Unit)? = null,
    onTogglePlayPause: (() -> Unit)? = null,
    onBack: () -> Unit,
    onSelectAlbum: (AlbumGroup) -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onShuffleSongs: (List<Song>) -> Unit,
    onPlayNext: (List<Song>) -> Unit,
    onAddToQueue: (List<Song>) -> Unit,
    onAddToPlaylist: (Long, List<Song>) -> Unit,
    onCreatePlaylistAndAdd: (String, List<Song>) -> Unit = { _, _ -> },
    onDeleteSongsFromDevice: (List<Song>) -> Unit
) {
    val context = LocalContext.current
    var artistBio by remember(artist.name) { mutableStateOf<ArtistBio?>(null) }
    var showBioBottomSheet by remember(artist.name) { mutableStateOf(false) }

    LaunchedEffect(artist.name) {
        artistBio = ArtistBioRepository.getArtistBio(context.applicationContext, artist.name)
    }

    val photo = rememberArtistPhotoState(artist.name, artist.coverUri)
    var showPhotoViewer by remember(artist.name) { mutableStateOf(false) }
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
    val heroPhotoModel = photo.heroModel

    var albumSort by rememberPersistedEnum(
        "artist_detail_album_sort", AlbumSortOption.TITLE, AlbumSortOption.entries.toTypedArray()
    )
    var albumSortAscending by rememberPersistedBoolean("artist_detail_album_sort_asc", true)

    var songSort by rememberPersistedEnum(
        "artist_detail_song_sort", SongSortOption.ALBUM, SongSortOption.entries.toTypedArray()
    )
    var songSortAscending by rememberPersistedBoolean("artist_detail_song_sort_asc", true)
    var isSongListCollapsed by remember { mutableStateOf(false) }

    var showOptionsSheet by remember { mutableStateOf(false) }
    var optionsAlbum by remember { mutableStateOf<AlbumGroup?>(null) }
    var targetSongsForPlaylist by remember { mutableStateOf<List<Song>?>(null) }
    var targetSongsToDelete by remember { mutableStateOf<List<Song>?>(null) }

    val selectedAlbumIds = remember { mutableStateListOf<Long>() }
    val isAlbumSelectionMode = selectedAlbumIds.isNotEmpty()

    val selectedSongIds = remember { mutableStateListOf<Long>() }
    val isSelectionMode = selectedSongIds.isNotEmpty()

    BackHandler(enabled = showBioBottomSheet) {
        showBioBottomSheet = false
    }

    BackHandler(enabled = isSelectionMode || isAlbumSelectionMode) {
        selectedAlbumIds.clear()
        selectedSongIds.clear()
    }

    val albumRowState = rememberLazyListState()
    val mainListState = rememberLazyListState()

    val collapse = rememberDetailCollapse(mainListState)
    val collapseFraction by collapse.fraction
    val topBarAlpha by collapse.topBarAlpha

    val artistAlbums = remember(artist.songs, albumSort, albumSortAscending) {
        buildSortedArtistAlbums(artist.songs, albumSort, albumSortAscending)
    }

    val (artistSongs, categorizedSongRows) = remember(artist.songs, artistAlbums, songSort, songSortAscending) {
        buildCategorizedArtistSongs(artist.songs, artistAlbums, songSort, songSortAscending)
    }

    val scrollbarLabels = remember(artist.name, categorizedSongRows, isSongListCollapsed, songSort) {
        buildList {
            add(artist.name)
            add(artist.name)
            if (!isSongListCollapsed) {
                categorizedSongRows.forEach { row ->
                    when (row) {
                        is ArtistSongRow.AlbumHeader -> add(row.albumTitle)
                        is ArtistSongRow.LetterHeader -> add(row.letter)
                        is ArtistSongRow.TrackItem -> add(
                            when (songSort) {
                                SongSortOption.TITLE -> row.song.title
                                SongSortOption.ALBUM -> row.song.album
                                SongSortOption.DURATION -> durationBucketLabel(row.song.durationMs)
                                SongSortOption.DATE_ADDED -> dateAddedBucketLabel(row.song.dateAddedSeconds)
                            }
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(albumSort, albumSortAscending) {
        albumRowState.scrollToItem(0)
    }

    val totalDurationMs = remember(artist.songs) { artist.songs.sumOf { it.durationMs } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceColor)
    ) {
        DetailBackdrop(heroPhotoModel) { collapseFraction }

        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = mainListState,
                contentPadding = PaddingValues(top = 64.dp, bottom = 160.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .scrollableRoundedPanel(mainListState)
            ) {
                item(key = "hero") {
                    val heroScale = 1f - 0.10f * collapseFraction
                    val heroAlpha = (1f - collapseFraction * 0.90f).coerceIn(0f, 1f)
                    val heroTranslationY = collapseFraction * 36f

                    TapLock(locked = isSelectionMode || isAlbumSelectionMode) {
                        ArtistDetailHero(
                            artist = artist,
                            totalDurationMs = totalDurationMs,
                            bio = artistBio,
                            photoModel = heroPhotoModel,
                            onPhotoError = photo.onLoadError,
                            onPhotoClick = { if (heroPhotoModel != null) showPhotoViewer = true },
                            onEditPhoto = photo.pickFromGallery,
                            onOpenBioSheet = { showBioBottomSheet = true },
                            titleColor = onSurfaceColor,
                            subtitleColor = onSurfaceVariantColor,
                            onShuffleAll = { onShuffleSongs(artistSongs) },
                            onPlayAll = { onPlaySongs(artistSongs, 0) },
                            modifier = Modifier.graphicsLayer {
                                scaleX = heroScale
                                scaleY = heroScale
                                alpha = heroAlpha
                                translationY = heroTranslationY
                            }
                        )
                    }
                }

                item(key = "panel_start") {
                    ArtistAlbumsAndSongsHeader(
                        albums = artistAlbums,
                        albumRowState = albumRowState,
                        albumSort = albumSort,
                        albumSortAscending = albumSortAscending,
                        onAlbumSortChange = { sort, asc ->
                            albumSort = sort
                            albumSortAscending = asc
                        },
                        selectedAlbumIds = selectedAlbumIds,
                        isAlbumSelectionMode = isAlbumSelectionMode,
                        onSelectAlbum = onSelectAlbum,
                        onAlbumOptions = { optionsAlbum = it },
                        isSongListCollapsed = isSongListCollapsed,
                        onToggleSongListCollapsed = { isSongListCollapsed = !isSongListCollapsed },
                        isSongSelectionMode = isSelectionMode,
                        songSort = songSort,
                        songSortAscending = songSortAscending,
                        onSongSortChange = { sort, asc ->
                            songSort = sort
                            songSortAscending = asc
                        },
                        sectionTitleColor = onSurfaceColor,
                        albumTitleColor = onSurfaceColor,
                        albumSubtitleColor = onSurfaceVariantColor
                    )
                }

                if (!isSongListCollapsed) {
                    artistSongRows(
                        rows = categorizedSongRows,
                        artistSongs = artistSongs,
                        songSort = songSort,
                        songSortAscending = songSortAscending,
                        currentSongId = currentSongId,
                        isPlaying = isPlaying,
                        isSelectionMode = isSelectionMode,
                        isLocked = isAlbumSelectionMode,
                        selectedSongIds = selectedSongIds,
                        favoriteSongIds = favoriteSongIds,
                        onStartSelection = { songId ->
                            selectedAlbumIds.clear()
                            selectedSongIds.add(songId)
                        },
                        onTogglePlayPause = onTogglePlayPause,
                        onPlaySongs = onPlaySongs,
                        onPlayNext = onPlayNext,
                        onAddToQueue = onAddToQueue,
                        onToggleFavoriteSongs = onToggleFavoriteSongs,
                        onRequestPlaylist = { targetSongsForPlaylist = it },
                        onRequestDelete = { targetSongsToDelete = it }
                    )
                }
            }

            PillScrollbar(
                listState = mainListState,
                itemLabels = scrollbarLabels,
                hasMiniPlayer = hasMiniPlayer,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .statusBarsPadding()
                    .padding(top = 60.dp)
            )
        }

        DetailTopBar(
            title = artist.name,
            subtitle = stringResource(
                            R.string.artist_meta_format,
                            artist.albumCount,
                            artist.songCount,
                            formatDuration(totalDurationMs)
                        ),
            alpha = topBarAlpha,
            locked = isSelectionMode || isAlbumSelectionMode,
            navigation = {
                DetailBarButton(
                    Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back_desc), topBarAlpha,
                    onClick = onBack
                )
            },
            actions = {
                DetailBarButton(
                    Icons.Rounded.MoreVert, stringResource(R.string.more_options_desc), topBarAlpha
                ) { showOptionsSheet = true }
            }
        )

        ArtistSelectionBars(
            artistAlbums = artistAlbums,
            artistSongs = artistSongs,
            selectedAlbumIds = selectedAlbumIds,
            selectedSongIds = selectedSongIds,
            favoriteSongIds = favoriteSongIds,
            hasMiniPlayer = hasMiniPlayer,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onToggleFavoriteSongs = onToggleFavoriteSongs,
            onRequestPlaylist = { targetSongsForPlaylist = it },
            onRequestDelete = { targetSongsToDelete = it }
        )
    }

    optionsAlbum?.let { album ->
        LibraryItemOptionsSheet(
            title = album.title,
            onSelect = {
                selectedSongIds.clear()
                selectedAlbumIds.add(album.id)
            },
            onPlayNext = { onPlayNext(album.songs) },
            onAddToQueue = { onAddToQueue(album.songs) },
            onAddToPlaylist = { targetSongsForPlaylist = album.songs },
            onDelete = { targetSongsToDelete = album.songs },
            onDismiss = { optionsAlbum = null },
            isPinnedToHome = album.id in pinnedAlbumIds,
            onTogglePin = onTogglePinAlbumToHome?.let { toggle -> { toggle(album) } }
        )
    }

    if (showOptionsSheet) {
        ArtistOptionsSheet(
            artistName = artist.name,
            artistSongs = artistSongs,
            isPinnedToHome = isPinnedToHome,
            onTogglePinArtistToHome = onTogglePinArtistToHome,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onRequestPlaylist = { targetSongsForPlaylist = it },
            onRequestDelete = { targetSongsToDelete = it },
            onDismiss = { showOptionsSheet = false }
        )
    }

    if (showPhotoViewer && heroPhotoModel != null) {
        ArtistPhotoViewer(
            artistName = artist.name,
            previewModel = heroPhotoModel,
            fullModel = photo.fullModel,
            onDismiss = { showPhotoViewer = false }
        )
    }

    val bio = artistBio
    if (showBioBottomSheet && bio != null) {
        ArtistBioSheet(bio = bio, onDismiss = { showBioBottomSheet = false })
    }

    SongActionDialogs(
        songsForPlaylist = targetSongsForPlaylist,
        songsToDelete = targetSongsToDelete,
        playlists = playlists,
        allSongsMap = allSongsMap,
        onDismissPlaylist = { targetSongsForPlaylist = null },
        onDismissDelete = { targetSongsToDelete = null },
        onAddToPlaylist = onAddToPlaylist,
        onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
        onFinished = {
            selectedAlbumIds.clear()
            selectedSongIds.clear()
        },
        onDeleteSongsFromDevice = onDeleteSongsFromDevice
    )
}
