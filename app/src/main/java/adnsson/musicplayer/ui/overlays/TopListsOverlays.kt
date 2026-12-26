package adnsson.musicplayer.ui.overlays

import adnsson.musicplayer.R
import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.TopAlbumItem
import adnsson.musicplayer.model.TopArtistItem
import adnsson.musicplayer.ui.components.stats.TopListRowCard
import adnsson.musicplayer.ui.components.stats.TopListsTopBar
import adnsson.musicplayer.ui.components.stats.TopSpotlightCard
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopArtistsFullscreenGridOverlay(
    artists: List<TopArtistItem>,
    onSelectArtist: (String) -> Unit,
    onClose: () -> Unit,
    hasMiniPlayer: Boolean = true
) {
    val context = LocalContext.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopListsTopBar(
                title = stringResource(R.string.home_top_artists),
                count = artists.size,
                onClose = onClose
            )
        }
    ) { innerPadding ->
        val restArtists = remember(artists) { artists.drop(1) }
        LazyColumn(
            contentPadding = PaddingValues(
                start = Dimens.Space16,
                end = Dimens.Space16,
                top = innerPadding.calculateTopPadding() + Dimens.Space8,
                bottom = innerPadding.calculateBottomPadding() + if (hasMiniPlayer) 104.dp else Dimens.Space32
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            val topArtist = artists.firstOrNull()
            if (topArtist != null) {
                item(key = "spotlight_${topArtist.name}") {
                    val artUri = topArtist.songs.firstOrNull()?.albumArtUri
                    val subtitleText = if (topArtist.totalPlays > 0) {
                        stringResource(R.string.plays_songs_format, topArtist.totalPlays, topArtist.songs.size)
                    } else {
                        stringResource(R.string.songs_count_format, topArtist.songs.size)
                    }
                    Column {
                        TopSpotlightCard(
                            title = topArtist.name,
                            subtitle = subtitleText,
                            artUri = artUri,
                            artShape = CircleShape,
                            fallbackIcon = Icons.Rounded.Person,
                            onClick = { onSelectArtist(topArtist.name) }
                        )
                        if (restArtists.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(Dimens.Space14))
                        }
                    }
                }
            }

            itemsIndexed(
                items = restArtists,
                key = { _, item -> item.name }
            ) { idx, artistItem ->
                val rank = idx + 2
                val pos = when {
                    restArtists.size == 1 -> GroupPosition.SINGLE
                    idx == 0 -> GroupPosition.TOP
                    idx == restArtists.lastIndex -> GroupPosition.BOTTOM
                    else -> GroupPosition.MIDDLE
                }
                val artUri = artistItem.songs.firstOrNull()?.albumArtUri
                val subtitleText = if (artistItem.totalPlays > 0) {
                    stringResource(R.string.plays_songs_format, artistItem.totalPlays, artistItem.songs.size)
                } else {
                    stringResource(R.string.songs_count_format, artistItem.songs.size)
                }

                TopListRowCard(
                    rank = rank,
                    title = artistItem.name,
                    subtitle = subtitleText,
                    artUri = artUri,
                    artShape = CircleShape,
                    fallbackIcon = Icons.Rounded.Person,
                    position = pos,
                    context = context,
                    onClick = { onSelectArtist(artistItem.name) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopAlbumsFullscreenGridOverlay(
    albums: List<TopAlbumItem>,
    onSelectAlbum: (AlbumGroup) -> Unit,
    onClose: () -> Unit,
    hasMiniPlayer: Boolean = true
) {
    val context = LocalContext.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopListsTopBar(
                title = stringResource(R.string.home_top_albums),
                count = albums.size,
                onClose = onClose
            )
        }
    ) { innerPadding ->
        val restAlbums = remember(albums) { albums.drop(1) }
        LazyColumn(
            contentPadding = PaddingValues(
                start = Dimens.Space16,
                end = Dimens.Space16,
                top = innerPadding.calculateTopPadding() + Dimens.Space8,
                bottom = innerPadding.calculateBottomPadding() + if (hasMiniPlayer) 104.dp else Dimens.Space32
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            val topAlbum = albums.firstOrNull()
            if (topAlbum != null) {
                item(key = "spotlight_${topAlbum.album.id}") {
                    val album = topAlbum.album
                    val subLabel = if (topAlbum.totalPlays > 0) {
                        stringResource(R.string.album_artist_plays_format, album.artist, topAlbum.totalPlays)
                    } else {
                        album.artist
                    }
                    Column {
                        TopSpotlightCard(
                            title = album.title,
                            subtitle = subLabel,
                            artUri = album.coverUri,
                            artShape = RoundedCornerShape(Dimens.Space18),
                            fallbackIcon = Icons.Rounded.Album,
                            onClick = { onSelectAlbum(album) }
                        )
                        if (restAlbums.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(Dimens.Space14))
                        }
                    }
                }
            }

            itemsIndexed(
                items = restAlbums,
                key = { _, item -> item.album.id }
            ) { idx, item ->
                val rank = idx + 2
                val pos = when {
                    restAlbums.size == 1 -> GroupPosition.SINGLE
                    idx == 0 -> GroupPosition.TOP
                    idx == restAlbums.lastIndex -> GroupPosition.BOTTOM
                    else -> GroupPosition.MIDDLE
                }
                val album = item.album
                val subLabel = if (item.totalPlays > 0) {
                    stringResource(R.string.album_artist_plays_format, album.artist, item.totalPlays)
                } else {
                    album.artist
                }

                TopListRowCard(
                    rank = rank,
                    title = album.title,
                    subtitle = subLabel,
                    artUri = album.coverUri,
                    artShape = RoundedCornerShape(Dimens.Space14),
                    fallbackIcon = Icons.Rounded.Album,
                    position = pos,
                    context = context,
                    onClick = { onSelectAlbum(album) }
                )
            }
        }
    }
}
