package adnsson.musicplayer.ui.components.detail

import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.AlbumSortOption
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.model.SongSortOption
import adnsson.musicplayer.util.AlbumTrackOrderComparator
import adnsson.musicplayer.util.GroupPosition
import adnsson.musicplayer.util.NaturalTitleComparator
import adnsson.musicplayer.util.dateAddedBucketLabel
import adnsson.musicplayer.util.durationBucketLabel
import adnsson.musicplayer.util.titleSectionLetter
import androidx.compose.foundation.layout.size

internal sealed interface ArtistSongRow {
    data class AlbumHeader(val albumTitle: String, val albumId: Long) : ArtistSongRow
    data class LetterHeader(val letter: String) : ArtistSongRow
    data class TrackItem(
        val song: Song,
        val flatIndex: Int,
        val positionInAlbum: GroupPosition,
        val trackNumber: Int?
    ) : ArtistSongRow
}

internal fun <T> List<T>.sortedDirected(comparator: Comparator<in T>, ascending: Boolean): List<T> =
    sortedWith(comparator).let { if (ascending) it else it.reversed() }

internal fun groupPositionOf(index: Int, size: Int): GroupPosition = when {
    size == 1 -> GroupPosition.SINGLE
    index == 0 -> GroupPosition.TOP
    index == size - 1 -> GroupPosition.BOTTOM
    else -> GroupPosition.MIDDLE
}

internal fun buildSortedArtistAlbums(
    songs: List<Song>,
    albumSort: AlbumSortOption,
    albumSortAscending: Boolean
): List<AlbumGroup> {
    val grouped = songs.groupBy { it.albumId }.map { (albumId, albumSongs) ->
        val ordered = albumSongs.sortedWith(AlbumTrackOrderComparator)
        val first = ordered.first()
        AlbumGroup(
            id = albumId,
            title = first.album,
            artist = first.artist,
            year = ordered.maxOf { it.year },
            coverUri = first.albumArtUri,
            songs = ordered
        )
    }
    val byTitle = Comparator<AlbumGroup> { x, y -> NaturalTitleComparator.compare(x.title, y.title) }
    return when (albumSort) {
        AlbumSortOption.TITLE -> grouped.sortedDirected(byTitle, albumSortAscending)
        AlbumSortOption.ARTIST -> {
            val byArtist = Comparator<AlbumGroup> { x, y -> NaturalTitleComparator.compare(x.artist, y.artist) }
                .then(byTitle)
            grouped.sortedDirected(byArtist, albumSortAscending)
        }
        AlbumSortOption.YEAR -> {
            val (known, unknown) = grouped.partition { it.year > 0 }
            val byYear = compareBy<AlbumGroup> { it.year }.thenComparator { x, y ->
                NaturalTitleComparator.compare(x.title, y.title)
            }
            known.sortedDirected(byYear, albumSortAscending) + unknown.sortedWith(byTitle)
        }
        AlbumSortOption.DATE_ADDED -> {
            val byDate = compareBy<AlbumGroup> { group ->
                group.songs.maxOfOrNull { it.dateAddedSeconds } ?: 0L
            }.thenComparator { x, y ->
                NaturalTitleComparator.compare(x.title, y.title)
            }
            grouped.sortedDirected(byDate, albumSortAscending)
        }
    }
}

internal fun buildCategorizedArtistSongs(
    songs: List<Song>,
    songSort: SongSortOption,
    songSortAscending: Boolean
): Pair<List<Song>, List<ArtistSongRow>> {
    val flatList = mutableListOf<Song>()
    val rows = mutableListOf<ArtistSongRow>()

    when (songSort) {
        SongSortOption.ALBUM -> {
            val groups = songs
                .groupBy { it.albumId }
                .values
                .map { it.sortedWith(AlbumTrackOrderComparator) }
                .sortedWith { x, y -> NaturalTitleComparator.compare(x.first().album, y.first().album) }
            val orderedGroups = if (songSortAscending) groups else groups.reversed().map { it.reversed() }

            orderedGroups.forEach { tracks ->
                val firstSong = tracks.firstOrNull() ?: return@forEach
                rows.add(ArtistSongRow.AlbumHeader(albumTitle = firstSong.album, albumId = firstSong.albumId))
                tracks.forEachIndexed { idx, s ->
                    rows.add(
                        ArtistSongRow.TrackItem(
                            song = s,
                            flatIndex = flatList.size,
                            positionInAlbum = groupPositionOf(idx, tracks.size),
                            trackNumber = s.trackNumber.takeIf { it > 0 } ?: (idx + 1)
                        )
                    )
                    flatList.add(s)
                }
            }
        }
        SongSortOption.DURATION -> {
            val sorted = songs.sortedBy { it.durationMs }.let { if (songSortAscending) it else it.reversed() }
            appendBucketedRows(sorted, flatList, rows) { durationBucketLabel(it.durationMs) }
        }
        SongSortOption.DATE_ADDED -> {
            val sorted = songs.sortedBy { it.dateAddedSeconds }.let { if (songSortAscending) it else it.reversed() }
            appendBucketedRows(sorted, flatList, rows) { dateAddedBucketLabel(it.dateAddedSeconds) }
        }
        SongSortOption.TITLE -> {
            val byTitle = Comparator<Song> { x, y -> NaturalTitleComparator.compare(x.title, y.title) }
            val sorted = songs.sortedDirected(byTitle, songSortAscending)
            appendBucketedRows(sorted, flatList, rows) { titleSectionLetter(it.title) }
        }
    }
    return flatList to rows
}

internal inline fun appendBucketedRows(
    sorted: List<Song>,
    flatList: MutableList<Song>,
    rows: MutableList<ArtistSongRow>,
    bucketOf: (Song) -> String
) {
    var start = 0
    while (start < sorted.size) {
        val bucket = bucketOf(sorted[start])
        var end = start
        while (end < sorted.size && bucketOf(sorted[end]) == bucket) end++
        rows.add(ArtistSongRow.LetterHeader(bucket))
        for (k in start until end) {
            rows.add(
                ArtistSongRow.TrackItem(
                    song = sorted[k],
                    flatIndex = flatList.size,
                    positionInAlbum = groupPositionOf(k - start, end - start),
                    trackNumber = null
                )
            )
            flatList.add(sorted[k])
        }
        start = end
    }
}
