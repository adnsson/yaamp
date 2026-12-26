package adnsson.musicplayer.ui.components.home

import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Usb
import adnsson.musicplayer.R
import adnsson.musicplayer.model.HomeSongCollection
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.home.CoupledQsRow
import adnsson.musicplayer.ui.components.home.HomeEditableSection
import adnsson.musicplayer.ui.components.home.QsActionTile
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource

@Composable
internal fun HomeShortcutsSection(
    songs: List<Song>,
    historySongs: List<Song>,
    lastAddedSongs: List<Song>,
    mostPlayedSongs: List<Song>,
    totalPlayCount: Int,
    isEqEnabled: Boolean,
    activeEqPreset: String?,
    isEditMode: Boolean,
    draftEnabled: Boolean,
    onDraftChange: (Boolean) -> Unit,
    visible: Boolean,
    onOpenCollection: (HomeSongCollection) -> Unit,
    onShuffleAll: () -> Unit,
    onOpenListeningStats: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onToggleEqualizer: (Boolean) -> Unit,
    isBitPerfectEnabled: Boolean,
    onToggleBitPerfect: () -> Unit,
    onOpenBitPerfectSettings: () -> Unit,
    canOpenLyrics: Boolean,
    onOpenLyrics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val historyTitle = stringResource(R.string.home_qs_history)
    val historySubtitle = stringResource(R.string.home_qs_history_subtitle_format, historySongs.size)
    val lastAddedTitle = stringResource(R.string.home_qs_last_added)
    val lastAddedSubtitle = stringResource(R.string.home_qs_last_added_subtitle)
    val mostPlayedTitle = stringResource(R.string.home_qs_most_played)
    val mostPlayedSubtitle = stringResource(R.string.home_qs_most_played_subtitle)

    Box(modifier = modifier) {
        HomeEditableSection(
            title = stringResource(R.string.home_shortcuts),
            icon = Icons.Rounded.Bolt,
            headerTop = Dimens.Space12,
            headerBottom = Dimens.Space8,
            isEditMode = isEditMode,
            draftEnabled = draftEnabled,
            onDraftChange = onDraftChange,
            visible = visible
        ) {
            val colors = MaterialTheme.colorScheme
            val isDark = colors.surface.luminance() < 0.5f

            Column(
                modifier = Modifier.padding(horizontal = Dimens.Space16, vertical = Dimens.Space2),
                verticalArrangement = Arrangement.spacedBy(Dimens.Space10)
            ) {
                CoupledQsRow(
                    leftEnabled = historySongs.isNotEmpty(),
                    rightEnabled = lastAddedSongs.isNotEmpty(),
                    onLeftAction = {
                        onOpenCollection(
                            HomeSongCollection(
                                title = historyTitle,
                                subtitle = historySubtitle,
                                songs = historySongs
                            )
                        )
                    },
                    onRightAction = {
                        onOpenCollection(
                            HomeSongCollection(
                                title = lastAddedTitle,
                                subtitle = lastAddedSubtitle,
                                songs = lastAddedSongs
                            )
                        )
                    },
                    leftContent = { mod, interaction, onClick ->
                        QsActionTile(
                            label = historyTitle,
                            subtitle = if (historySongs.isEmpty()) stringResource(R.string.home_qs_no_history) else stringResource(R.string.home_qs_played_format, historySongs.size),
                            icon = Icons.Rounded.History,
                            enabled = historySongs.isNotEmpty(),
                            interactionSource = interaction,
                            modifier = mod,
                            onClick = onClick
                        )
                    },
                    rightContent = { mod, interaction, onClick ->
                        QsActionTile(
                            label = lastAddedTitle,
                            subtitle = if (lastAddedSongs.isEmpty()) stringResource(R.string.home_qs_empty) else stringResource(R.string.home_qs_tracks_format, lastAddedSongs.size),
                            icon = Icons.Rounded.LibraryAdd,
                            enabled = lastAddedSongs.isNotEmpty(),
                            interactionSource = interaction,
                            modifier = mod,
                            onClick = onClick
                        )
                    }
                )

                CoupledQsRow(
                    leftEnabled = mostPlayedSongs.isNotEmpty(),
                    rightEnabled = songs.isNotEmpty() || totalPlayCount > 0,
                    onLeftAction = {
                        onOpenCollection(
                            HomeSongCollection(
                                title = mostPlayedTitle,
                                subtitle = mostPlayedSubtitle,
                                songs = mostPlayedSongs
                            )
                        )
                    },
                    onRightAction = onOpenListeningStats,
                    leftContent = { mod, interaction, onClick ->
                        QsActionTile(
                            label = mostPlayedTitle,
                            subtitle = if (mostPlayedSongs.isEmpty()) stringResource(R.string.home_qs_empty) else stringResource(R.string.home_qs_tracks_format, mostPlayedSongs.size),
                            icon = Icons.Rounded.LocalFireDepartment,
                            enabled = mostPlayedSongs.isNotEmpty(),
                            interactionSource = interaction,
                            modifier = mod,
                            onClick = onClick
                        )
                    },
                    rightContent = { mod, interaction, onClick ->
                        QsActionTile(
                            label = stringResource(R.string.home_qs_listening_stats),
                            subtitle = if (totalPlayCount > 0) {
                                stringResource(R.string.plays_count_format, totalPlayCount)
                            } else {
                                stringResource(R.string.songs_count_format, songs.size)
                            },
                            icon = Icons.AutoMirrored.Rounded.TrendingUp,
                            enabled = songs.isNotEmpty() || totalPlayCount > 0,
                            interactionSource = interaction,
                            modifier = mod,
                            onClick = onClick
                        )
                    }
                )

                CompactQsRow(
                    listOf(
                        CompactQsItem(
                            icon = Icons.Rounded.Shuffle,
                            contentDescription = stringResource(R.string.home_qs_shuffle_all),
                            isHighlighted = true,
                            enabled = songs.isNotEmpty(),
                            onClick = onShuffleAll
                        ),
                        CompactQsItem(
                            icon = Icons.Rounded.Usb,
                            contentDescription = stringResource(R.string.cd_bit_perfect),
                            isHighlighted = isBitPerfectEnabled,
                            onClick = onToggleBitPerfect,
                            onLongClick = onOpenBitPerfectSettings
                        ),
                        CompactQsItem(
                            icon = Icons.Rounded.Equalizer,
                            contentDescription = stringResource(R.string.eq_screen_title),
                            isHighlighted = isEqEnabled,
                            onClick = { onToggleEqualizer(!isEqEnabled) },
                            onLongClick = onOpenEqualizer
                        ),
                        CompactQsItem(
                            icon = Icons.Rounded.Lyrics,
                            contentDescription = stringResource(R.string.cd_open_lyrics),
                            enabled = canOpenLyrics,
                            onClick = onOpenLyrics
                        )
                    )
                )
            }
        }
    }
}
