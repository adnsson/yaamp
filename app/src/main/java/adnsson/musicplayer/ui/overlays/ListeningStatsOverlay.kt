package adnsson.musicplayer.ui.overlays

import adnsson.musicplayer.R
import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.HomeTopLists
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.buttons.TopBarActionButton
import adnsson.musicplayer.ui.components.home.ExpressiveSectionHeader
import adnsson.musicplayer.ui.components.library.SongPreferenceCard
import adnsson.musicplayer.ui.components.stats.StatMetricCard
import adnsson.musicplayer.ui.components.stats.StatsGroupedEntityCard
import adnsson.musicplayer.ui.components.stats.StatsPlayCountBadge
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.formatDuration
import adnsson.musicplayer.util.groupPositionFor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

private data class FormatStatItem(
    val format: String,
    val count: Int,
    val ratio: Float
)

private data class ComputedListeningStats(
    val totalPlays: Int = 0,
    val totalListenedMs: Long = 0L,
    val totalTracks: Int = 0,
    val totalLibraryMs: Long = 0L,
    val uniqueArtistsCount: Int = 0,
    val uniqueAlbumsCount: Int = 0,
    val formatBreakdown: List<FormatStatItem> = emptyList()
)



@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListeningStatsFullscreenOverlay(
    songs: List<Song>,
    mostPlayedSongs: List<Song>,
    playCounts: Map<Long, Int>,
    topLists: HomeTopLists,
    isTopMost: Boolean = true,
    hasMiniPlayer: Boolean = false,
    currentSongId: Long? = null,
    isPlaying: Boolean = false,
    onTogglePlayPause: (() -> Unit)? = null,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (AlbumGroup) -> Unit,
    onOpenSongsTab: () -> Unit = {},
    onOpenArtistsTab: () -> Unit = {},
    onOpenAlbumsTab: () -> Unit = {},
    onClose: () -> Unit
) {
    val stats = remember(songs, playCounts) {
        val totalPlays = playCounts.values.sum()
        var totalListenedMs = 0L
        var totalLibraryMs = 0L
        val artistSet = HashSet<String>(songs.size)
        val albumSet = HashSet<Long>(songs.size)
        val formatCounts = LinkedHashMap<String, Int>()

        for (song in songs) {
            val plays = playCounts[song.id] ?: 0
            if (plays > 0) {
                totalListenedMs += song.durationMs * plays
            }
            totalLibraryMs += song.durationMs
            song.artistNames.filter { it.isNotBlank() }.forEach(artistSet::add)
            albumSet.add(song.albumId)
            val fmt = song.formatLabel.trim().uppercase(Locale.ROOT).ifEmpty { "AUDIO" }
            formatCounts[fmt] = (formatCounts[fmt] ?: 0) + 1
        }

        val totalCount = songs.size.coerceAtLeast(1)
        val formats = formatCounts
            .map { (fmt, count) ->
                FormatStatItem(
                    format = fmt,
                    count = count,
                    ratio = count.toFloat() / totalCount.toFloat()
                )
            }
            .sortedByDescending { it.count }

        ComputedListeningStats(
            totalPlays = totalPlays,
            totalListenedMs = totalListenedMs,
            totalTracks = songs.size,
            totalLibraryMs = totalLibraryMs,
            uniqueArtistsCount = artistSet.size,
            uniqueAlbumsCount = albumSet.size,
            formatBreakdown = formats
        )
    }

    val topSongsPreview = remember(mostPlayedSongs) { mostPlayedSongs.take(5) }
    val topArtistsPreview = remember(topLists.artists) { topLists.artists.take(5) }
    val topAlbumsPreview = remember(topLists.albums) { topLists.albums.take(5) }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.stats_screen_title),
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    Box(modifier = Modifier.padding(start = Dimens.Space12, end = Dimens.Space8)) {
                        TopBarActionButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back_desc),
                            onClick = onClose,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        val bottomClearance = innerPadding.calculateBottomPadding() +
            if (hasMiniPlayer) 104.dp else Dimens.Space32

        LazyColumn(
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + Dimens.Space8,
                bottom = bottomClearance
            ),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "stats_overview") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(Dimens.Space10),
                    modifier = Modifier.padding(horizontal = Dimens.Space16)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space10)) {
                        StatMetricCard(
                            title = stringResource(R.string.stats_total_plays),
                            value = stats.totalPlays.toString(),
                            subtitle = stringResource(
                                R.string.stats_listened_duration_format,
                                formatDurationWithUnit(stats.totalListenedMs)
                            ),
                            icon = Icons.Rounded.Headphones,
                            highlighted = true,
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricCard(
                            title = stringResource(R.string.stats_total_tracks),
                            value = stats.totalTracks.toString(),
                            subtitle = formatDurationWithUnit(stats.totalLibraryMs),
                            icon = Icons.Rounded.LibraryMusic,
                            highlighted = false,
                            onClick = onOpenSongsTab,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space10)) {
                        StatMetricCard(
                            title = stringResource(R.string.stats_unique_artists),
                            value = stats.uniqueArtistsCount.toString(),
                            subtitle = stringResource(R.string.home_top_artists),
                            icon = Icons.Rounded.Person,
                            highlighted = false,
                            onClick = onOpenArtistsTab,
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricCard(
                            title = stringResource(R.string.stats_unique_albums),
                            value = stats.uniqueAlbumsCount.toString(),
                            subtitle = stringResource(R.string.home_top_albums),
                            icon = Icons.Rounded.Album,
                            highlighted = false,
                            onClick = onOpenAlbumsTab,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (stats.formatBreakdown.isNotEmpty()) {
                item(key = "stats_formats") {
                    Surface(
                        shape = RoundedCornerShape(Dimens.Space20),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = Dimens.Space16,
                                end = Dimens.Space16,
                                top = Dimens.Space14
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(Dimens.Space16),
                            verticalArrangement = Arrangement.spacedBy(Dimens.Space12)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(Dimens.Space20)
                                )
                                Spacer(modifier = Modifier.width(Dimens.Space8))
                                Text(
                                    text = stringResource(R.string.stats_audio_formats),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            stats.formatBreakdown.forEach { item ->
                                Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space4)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = item.format,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "${item.count} (${(item.ratio * 100).toInt()}%)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { item.ratio.coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(CircleShape),
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (topArtistsPreview.isNotEmpty()) {
                item(key = "stats_top_artists_header") {
                    ExpressiveSectionHeader(
                        title = stringResource(R.string.home_top_artists),
                        icon = Icons.Rounded.Person,
                        modifier = Modifier.padding(
                            start = Dimens.Space16,
                            end = Dimens.Space16,
                            top = Dimens.Space20,
                            bottom = Dimens.Space10
                        )
                    )
                }
                itemsIndexed(topArtistsPreview, key = { _, item -> "stat_artist_${item.name}" }) { index, artistItem ->
                    val artUri = artistItem.songs.firstOrNull()?.albumArtUri
                    val badgeText = if (artistItem.totalPlays > 0) {
                        stringResource(R.string.plays_count_format, artistItem.totalPlays)
                    } else {
                        stringResource(R.string.songs_count_format, artistItem.songs.size)
                    }
                    StatsGroupedEntityCard(
                        rank = index + 1,
                        position = groupPositionFor(index, topArtistsPreview.size),
                        title = artistItem.name,
                        subtitle = stringResource(R.string.songs_count_format, artistItem.songs.size),
                        badgeText = badgeText,
                        artUri = artUri,
                        placeholderIcon = Icons.Rounded.Person,
                        artShape = CircleShape,
                        onClick = { onOpenArtist(artistItem.name) }
                    )
                }
            }

            if (topAlbumsPreview.isNotEmpty()) {
                item(key = "stats_top_albums_header") {
                    ExpressiveSectionHeader(
                        title = stringResource(R.string.home_top_albums),
                        icon = Icons.Rounded.Album,
                        modifier = Modifier.padding(
                            start = Dimens.Space16,
                            end = Dimens.Space16,
                            top = Dimens.Space20,
                            bottom = Dimens.Space10
                        )
                    )
                }
                itemsIndexed(topAlbumsPreview, key = { _, item -> "stat_album_${item.album.id}" }) { index, item ->
                    val album = item.album
                    val badgeText = if (item.totalPlays > 0) {
                        stringResource(R.string.plays_count_format, item.totalPlays)
                    } else {
                        stringResource(R.string.songs_count_format, album.songs.size)
                    }
                    StatsGroupedEntityCard(
                        rank = index + 1,
                        position = groupPositionFor(index, topAlbumsPreview.size),
                        title = album.title,
                        subtitle = "${album.artist} • ${stringResource(R.string.songs_count_format, album.songs.size)}",
                        badgeText = badgeText,
                        artUri = album.coverUri,
                        placeholderIcon = Icons.Rounded.Album,
                        artShape = RoundedCornerShape(Dimens.Space10),
                        onClick = { onOpenAlbum(album) }
                    )
                }
            }

            if (topSongsPreview.isNotEmpty()) {
                item(key = "stats_top_songs_header") {
                    ExpressiveSectionHeader(
                        title = stringResource(R.string.home_qs_most_played),
                        icon = Icons.Rounded.LocalFireDepartment,
                        modifier = Modifier.padding(
                            start = Dimens.Space16,
                            end = Dimens.Space16,
                            top = Dimens.Space20,
                            bottom = Dimens.Space10
                        )
                    )
                }
                itemsIndexed(topSongsPreview, key = { _, song -> "stat_song_${song.id}" }) { index, song ->
                    val count = playCounts[song.id] ?: 0
                    val isSongCurrent = song.id == currentSongId
                    SongPreferenceCard(
                        song = song,
                        position = groupPositionFor(index, topSongsPreview.size),
                        trackNumber = index + 1,
                        isCurrent = isSongCurrent,
                        isPlaying = isPlaying,
                        onTogglePlayPause = if (isSongCurrent) onTogglePlayPause else null,
                        trailingContent = {
                            StatsPlayCountBadge(
                                text = stringResource(R.string.plays_count_format, count),
                                isHighlighted = index == 0,
                                modifier = Modifier.padding(end = Dimens.Space8)
                            )
                        },
                        onClick = { onPlaySongs(mostPlayedSongs, index) }
                    )
                }
            }
        }
    }
}

@Composable
private fun formatDurationWithUnit(durationMs: Long): String {
    val formatted = formatDuration(durationMs)
    val hasHours = (durationMs / 1000L) >= 3600L
    return if (hasHours) {
        stringResource(R.string.duration_with_hours_unit, formatted)
    } else {
        stringResource(R.string.duration_with_minutes_unit, formatted)
    }
}
