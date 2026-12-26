package adnsson.musicplayer.ui.components.library

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.buttons.LibraryCoupledActionButtons
import adnsson.musicplayer.ui.components.buttons.LibrarySortCircleButton
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun PlaylistsToolbarHeader(
    isSelectionMode: Boolean,
    filteredCount: Int,
    isGridView: Boolean,
    toggleBtnScale: Float,
    headerOffsetDp: Float,
    headerAlpha: Float,
    sortOption: PlaylistSortOption,
    isSortAscending: Boolean,
    horizontalPadding: Dp,
    onOpenCreateDialog: () -> Unit,
    onImportM3u: () -> Unit,
    onToggleViewMode: () -> Unit,
    onSelectSort: (PlaylistSortOption) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = headerOffsetDp.dp.toPx()
                    alpha = headerAlpha
                }
                .padding(horizontal = horizontalPadding, vertical = Dimens.Space2)
        ) {
            if (!isSelectionMode) {
                LibraryCoupledActionButtons(
                    primaryLabel = stringResource(R.string.new_playlist_action),
                    primaryIcon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    onPrimaryClick = onOpenCreateDialog,
                    secondaryLabel = stringResource(R.string.import_m3u_action),
                    secondaryIcon = Icons.Rounded.FileOpen,
                    onSecondaryClick = onImportM3u
                )
                Spacer(modifier = Modifier.weight(1f))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.height(42.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onToggleViewMode)
                        ) {
                            AnimatedContent(
                                targetState = isGridView,
                                transitionSpec = {
                                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.7f))
                                        .togetherWith(fadeOut(tween(120)) + scaleOut(targetScale = 0.7f))
                                },
                                label = "PlaylistsViewToggle"
                            ) { grid ->
                                Icon(
                                    imageVector = if (grid) {
                                        Icons.AutoMirrored.Rounded.ViewList
                                    } else {
                                        Icons.Rounded.GridView
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(Dimens.Space20)
                                        .graphicsLayer {
                                            scaleX = toggleBtnScale
                                            scaleY = toggleBtnScale
                                        }
                                )
                            }
                        }

                        VerticalDivider(
                            modifier = Modifier.height(Dimens.Space20),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )

                        LibrarySortCircleButton(
                            sortOptions = listOf(
                                PlaylistSortOption.NAME to stringResource(R.string.sort_name),
                                PlaylistSortOption.SONG_COUNT to stringResource(R.string.sort_song_count),
                                PlaylistSortOption.DURATION to stringResource(R.string.sort_duration),
                                PlaylistSortOption.DATE_ADDED to stringResource(R.string.sort_date_added)
                            ),
                            selectedSort = sortOption,
                            isSortAscending = isSortAscending,
                            onSelectSort = onSelectSort
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.playlists_count_format, filteredCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
