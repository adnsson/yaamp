package adnsson.musicplayer.ui.components.search

import adnsson.musicplayer.R
import adnsson.musicplayer.data.search.HistoryCategorySection
import adnsson.musicplayer.model.SearchHistoryEntry
import adnsson.musicplayer.model.SearchHistoryItemType
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.feedback.ScallopEmptyStateBadge
import adnsson.musicplayer.ui.components.library.SongPreferenceCard
import adnsson.musicplayer.ui.components.search.BrowseSectionHeader
import adnsson.musicplayer.ui.components.search.HomeSearchCard
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.PreferenceCategoryHeader
import adnsson.musicplayer.util.groupPositionFor
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

internal fun LazyListScope.searchHistoryList(
    historySections: List<HistoryCategorySection>,
    hasStoredEntries: Boolean,
    librarySongs: List<Song>,
    onOpen: (SearchHistoryEntry) -> Unit,
    onRemoveEntry: (SearchHistoryEntry) -> Unit,
    onRemoveQuery: (String) -> Unit,
    onClear: () -> Unit
) {
    item(key = "search_results_header") {
        BrowseSectionHeader(
            title = stringResource(R.string.search_history_title),
            trailingContent = if (historySections.isNotEmpty()) {
                {
                    Surface(
                        onClick = onClear,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.errorContainer,
                        tonalElevation = Dimens.Space1,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = stringResource(R.string.search_history_clear),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(Dimens.Space18)
                            )
                        }
                    }
                }
            } else null,
            modifier = Modifier.padding(
                start = Dimens.Space16,
                end = Dimens.Space16,
                top = Dimens.Space16,
                bottom = Dimens.Space8
            )
        )
    }

    if (historySections.isNotEmpty()) {
        historySections.forEach { section ->
            item(key = "search_hist_hdr_${section.type.name}") {
                PreferenceCategoryHeader(stringResource(section.titleRes))
            }

            itemsIndexed(
                items = section.entries,
                key = { idx, entry ->
                    "search_hist_${section.type.name}_${entry.title}_${entry.subtitle}_$idx"
                }
            ) { idx, entry ->
                val pos = groupPositionFor(idx, section.entries.size)
                val removeButton: @Composable RowScope.() -> Unit = {
                    IconButton(
                        onClick = {
                            if (hasStoredEntries) {
                                onRemoveEntry(entry)
                            } else {
                                onRemoveQuery(entry.query)
                            }
                        },
                        modifier = Modifier.size(Dimens.Space32)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(
                                R.string.search_history_remove_desc,
                                entry.title
                            ),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(Dimens.Space18)
                        )
                    }
                }

                if (section.type == SearchHistoryItemType.SONG) {
                    val historySong = remember(entry, section.type, idx, librarySongs) {
                        librarySongs.firstOrNull {
                            it.title.trim().equals(entry.title.trim(), ignoreCase = true) &&
                                (entry.subtitle.isBlank() ||
                                    it.artist.trim().equals(entry.subtitle.trim(), ignoreCase = true))
                        } ?: Song(
                            id = -(section.type.ordinal * 10_000L + idx.toLong() + 1L),
                            title = entry.title,
                            artist = entry.subtitle.ifBlank { entry.title },
                            album = "",
                            albumId = -1L,
                            durationMs = 0L,
                            sizeBytes = 0L,
                            mimeType = "",
                            formatLabel = "",
                            uri = Uri.EMPTY,
                            filePath = "",
                            albumArtUri = entry.coverUri
                            ?.takeIf { it.isNotBlank() }
                            ?.let(Uri::parse) ?: Uri.EMPTY
                        )
                    }
                    SongPreferenceCard(
                        song = historySong,
                        position = pos,
                        trailingContent = removeButton,
                        onClick = { onOpen(entry) }
                    )
                } else {
                    val placeholderIcon = when (section.type) {
                        SearchHistoryItemType.ARTIST -> Icons.Rounded.Person
                        SearchHistoryItemType.ALBUM -> Icons.Rounded.Album
                        SearchHistoryItemType.PLAYLIST -> Icons.AutoMirrored.Rounded.QueueMusic
                        SearchHistoryItemType.FOLDER -> Icons.Rounded.Folder
                        else -> Icons.Rounded.MusicNote
                    }
                    HomeSearchCard(
                        title = entry.title,
                        subtitle = entry.subtitle.ifBlank { entry.title },
                        coverUri = entry.coverUri?.takeIf { it.isNotBlank() },
                        circleCover = section.type == SearchHistoryItemType.ARTIST,
                        position = pos,
                        placeholderIcon = placeholderIcon,
                        trailingContent = removeButton,
                        onClick = { onOpen(entry) }
                    )
                }
            }
        }
    } else {
        item(key = "search_history_empty") {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillParentMaxHeight(0.78f)
                    .fillMaxWidth()
            ) {
                ScallopEmptyStateBadge(
                    message = stringResource(R.string.search_history_empty),
                    icon = Icons.Rounded.History
                )
            }
        }
    }
}
