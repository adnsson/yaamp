package adnsson.musicplayer.ui.components.home

import adnsson.musicplayer.R
import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.HomeSongCollection
import adnsson.musicplayer.model.LocalMix
import adnsson.musicplayer.model.TopAlbumItem
import adnsson.musicplayer.model.TopArtistItem
import adnsson.musicplayer.state.localizedMixTitle
import adnsson.musicplayer.ui.components.home.HomeEditableSection
import adnsson.musicplayer.ui.components.home.PinnedFavoriteMixCard
import adnsson.musicplayer.ui.components.home.TopAlbumCard
import adnsson.musicplayer.ui.components.home.TopArtistCard
import adnsson.musicplayer.ui.theme.Dimens
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
internal fun HomePinnedFavoritesSection(
    pinnedCount: Int,
    pinnedCoverUris: List<Uri>,
    favoriteCount: Int,
    favoriteCoverUris: List<Uri>,
    isEditMode: Boolean,
    draftEnabled: Boolean,
    onDraftChange: (Boolean) -> Unit,
    visible: Boolean,
    onOpenPinnedOverlay: () -> Unit,
    onOpenFavoriteOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        HomeEditableSection(
            title = stringResource(R.string.home_pinned_favorites),
            icon = Icons.Rounded.PushPin,
            headerTop = 22.dp,
            headerBottom = Dimens.Space12,
            isEditMode = isEditMode,
            draftEnabled = draftEnabled,
            onDraftChange = onDraftChange,
            visible = visible
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.Space14),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.Space16)
            ) {
                PinnedFavoriteMixCard(
                    title = stringResource(R.string.pinned_section_title),
                    count = pinnedCount,
                    emptySubtitle = stringResource(R.string.pinned_empty_desc),
                    coverUris = pinnedCoverUris,
                    onClick = onOpenPinnedOverlay,
                    modifier = Modifier.weight(1f)
                )
                PinnedFavoriteMixCard(
                    title = stringResource(R.string.favorites_section_title),
                    count = favoriteCount,
                    emptySubtitle = stringResource(R.string.favorites_empty_desc),
                    coverUris = favoriteCoverUris,
                    onClick = onOpenFavoriteOverlay,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
internal fun HomeTopArtistsSection(
    artists: List<TopArtistItem>,
    isEditMode: Boolean,
    draftEnabled: Boolean,
    onDraftChange: (Boolean) -> Unit,
    visible: Boolean,
    onOpenAllTopArtists: () -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        HomeEditableSection(
            title = stringResource(R.string.home_top_artists),
            icon = Icons.Rounded.Person,
            headerTop = 22.dp,
            headerBottom = Dimens.Space12,
            isEditMode = isEditMode,
            draftEnabled = draftEnabled,
            onDraftChange = onDraftChange,
            visible = visible,
            onHeaderClick = if (!isEditMode && artists.isNotEmpty()) {
                onOpenAllTopArtists
            } else null,
            viewModeTrailing = {
                FilledTonalIconButton(
                    onClick = onOpenAllTopArtists,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = stringResource(R.string.home_top_artists),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Dimens.Space16),
                horizontalArrangement = Arrangement.spacedBy(Dimens.Space14),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(artists, key = { it.name }) { artistItem ->
                    TopArtistCard(artistItem, onClick = { onOpenArtist(artistItem.name) })
                }
            }
        }
    }
}

@Composable
internal fun HomeTopAlbumsSection(
    albums: List<TopAlbumItem>,
    isEditMode: Boolean,
    draftEnabled: Boolean,
    onDraftChange: (Boolean) -> Unit,
    visible: Boolean,
    onOpenAllTopAlbums: () -> Unit,
    onOpenAlbum: (AlbumGroup) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        HomeEditableSection(
            title = stringResource(R.string.home_top_albums),
            icon = Icons.Rounded.Album,
            headerTop = 22.dp,
            headerBottom = Dimens.Space12,
            isEditMode = isEditMode,
            draftEnabled = draftEnabled,
            onDraftChange = onDraftChange,
            visible = visible,
            onHeaderClick = if (!isEditMode && albums.isNotEmpty()) {
                onOpenAllTopAlbums
            } else null,
            viewModeTrailing = {
                FilledTonalIconButton(
                    onClick = onOpenAllTopAlbums,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = stringResource(R.string.home_top_albums),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Dimens.Space16),
                horizontalArrangement = Arrangement.spacedBy(Dimens.Space14),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(albums, key = { it.album.id }) { item ->
                    TopAlbumCard(item, onClick = { onOpenAlbum(item.album) })
                }
            }
        }
    }
}

@Composable
internal fun HomeMixesSection(
    mixes: List<LocalMix>,
    isEditMode: Boolean,
    draftEnabled: Boolean,
    onDraftChange: (Boolean) -> Unit,
    visible: Boolean,
    onOpenCollection: (HomeSongCollection) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        HomeEditableSection(
            title = stringResource(R.string.home_mixes_for_you),
            icon = Icons.AutoMirrored.Rounded.QueueMusic,
            headerTop = 22.dp,
            headerBottom = Dimens.Space12,
            isEditMode = isEditMode,
            draftEnabled = draftEnabled,
            onDraftChange = onDraftChange,
            visible = visible
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Dimens.Space16),
                horizontalArrangement = Arrangement.spacedBy(Dimens.Space14),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(mixes, key = { it.id }) { rawMix ->
                    val mix = rawMix.copy(title = localizedMixTitle(rawMix))
                    MixCollageCard(
                        mix = mix,
                        onClick = {
                            onOpenCollection(
                                HomeSongCollection(
                                    title = mix.title,
                                    subtitle = mix.subtitle,
                                    songs = mix.songs,
                                    coverUris = mix.coverUris
                                )
                            )
                        }
                    )
                }
            }
        }
    }
}
