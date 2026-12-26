package adnsson.musicplayer.ui.components.home

import adnsson.musicplayer.R
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.feedback.ScallopEmptyStateBadge
import adnsson.musicplayer.ui.components.home.HomeEditableSection
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
internal fun HomeSuggestionsSection(
    suggestionsData: HomeSuggestions,
    songs: List<Song>,
    historySongs: List<Song>,
    mostPlayedSongs: List<Song>,
    lastAddedSongs: List<Song>,
    isEditMode: Boolean,
    draftEnabled: Boolean,
    onDraftChange: (Boolean) -> Unit,
    visible: Boolean,
    onPlaySongs: (List<Song>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val suggestionsState = suggestionsData.batch.value
    val suggestions = suggestionsState.third
    Box(modifier = modifier) {
        HomeEditableSection(
            title = stringResource(R.string.home_suggestions),
            icon = Icons.Rounded.AutoAwesome,
            headerTop = Dimens.Space18,
            headerBottom = Dimens.Space10,
            isEditMode = isEditMode,
            draftEnabled = draftEnabled,
            onDraftChange = onDraftChange,
            visible = visible,
            viewModeTrailing = {
                if (songs.isNotEmpty()) {
                    FilledTonalIconButton(
                        onClick = suggestionsData.refresh,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.home_refresh_suggestions),
                            modifier = Modifier
                                .size(Dimens.Space20)
                                .graphicsLayer { rotationZ = suggestionsData.refreshRotation.value }
                        )
                    }
                }
            }
        ) {
            if (suggestions.isNotEmpty()) {
                AnimatedContent(
                    targetState = suggestionsState,
                    contentKey = { it.first },
                    transitionSpec = {
                        (fadeIn(
                            animationSpec = tween(
                                durationMillis = 220,
                                easing = FastOutSlowInEasing
                            )
                        ) + scaleIn(
                            initialScale = 0.94f,
                            animationSpec = spring(
                                dampingRatio = 0.72f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )).togetherWith(
                            fadeOut(
                                animationSpec = tween(
                                    durationMillis = 150,
                                    easing = FastOutSlowInEasing
                                )
                            ) + scaleOut(
                                targetScale = 0.96f,
                                animationSpec = tween(
                                    durationMillis = 150,
                                    easing = FastOutSlowInEasing
                                )
                            )
                        ).using(SizeTransform(clip = false))
                    },
                    label = "suggestions_refresh_transition"
                ) { (_, slotsForBatch, songsForBatch) ->
                    BentoSuggestionsGrid5x5(
                        songs = songsForBatch,
                        slots = slotsForBatch,
                        onSongClick = { idx -> onPlaySongs(songsForBatch, idx) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.Space16)
                    )
                }
            } else if (historySongs.isNotEmpty() || mostPlayedSongs.isNotEmpty() || lastAddedSongs.isNotEmpty()) {
                val fallbackSuggestions = remember(historySongs, mostPlayedSongs, lastAddedSongs) {
                    (historySongs + mostPlayedSongs + lastAddedSongs)
                        .distinctBy { it.id }
                        .take(suggestionsData.pattern.size)
                }
                if (fallbackSuggestions.isNotEmpty()) {
                    BentoSuggestionsGrid5x5(
                        songs = fallbackSuggestions,
                        slots = suggestionsData.pattern,
                        onSongClick = { idx -> onPlaySongs(fallbackSuggestions, idx) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.Space16)
                    )
                } else {
                    ScallopEmptyStateBadge(
                        message = stringResource(R.string.home_no_suggestions),
                        icon = Icons.Rounded.AutoAwesome
                    )
                }
            } else {
                ScallopEmptyStateBadge(
                    message = stringResource(R.string.home_no_music),
                    icon = Icons.Rounded.MusicNote
                )
            }
        }
    }
}
