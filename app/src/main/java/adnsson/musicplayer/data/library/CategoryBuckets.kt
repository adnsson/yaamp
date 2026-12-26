package adnsson.musicplayer.data.library

import adnsson.musicplayer.model.CategoryBucket
import adnsson.musicplayer.model.Song
import java.util.Locale

private fun sanitizeGenreLabel(rawGenre: String, unknownLabel: String): Pair<String, Boolean> {
    val trimmed = rawGenre.trim()
    if (trimmed.isEmpty() || trimmed.equals("<unknown>", ignoreCase = true) || trimmed.equals("unknown", ignoreCase = true)) {
        return unknownLabel to true
    }
    return trimmed to false
}

fun buildGenreBuckets(librarySongs: List<Song>, genreAscending: Boolean, unknownGenreLabel: String): List<CategoryBucket> {
    val grouped = LinkedHashMap<String, MutableList<Song>>()
    var hasUnknown = false
    for (song in librarySongs) {
        val (label, isUnknown) = sanitizeGenreLabel(song.genre, unknownGenreLabel)
        if (isUnknown) hasUnknown = true
        val normKey = if (isUnknown) "__unknown_genre__" else label.lowercase(Locale.ROOT)
        grouped.getOrPut(normKey) { ArrayList() }.add(song)
    }
    val knownBuckets = grouped
        .filterKeys { it != "__unknown_genre__" }
        .values
        .mapNotNull { list ->
            val first = list.firstOrNull() ?: return@mapNotNull null
            val (label, _) = sanitizeGenreLabel(first.genre, unknownGenreLabel)
            CategoryBucket(
                key = "genre_${label.lowercase(Locale.ROOT)}",
                label = label,
                songs = list.toList(),
                isUnknown = false
            )
        }
        .sortedBy { it.label.lowercase(Locale.ROOT) }
        .let { if (genreAscending) it else it.reversed() }

    return if (hasUnknown) {
        val unknownSongs = grouped["__unknown_genre__"].orEmpty().toList()
        knownBuckets + CategoryBucket(
            key = "genre_unknown",
            label = unknownGenreLabel,
            songs = unknownSongs,
            isUnknown = true
        )
    } else {
        knownBuckets
    }
}

fun buildYearBuckets(
    librarySongs: List<Song>,
    yearAscending: Boolean,
    unknownGenreLabel: String
): List<CategoryBucket> {
    val validYearMap = HashMap<Int, MutableList<Song>>()
    val unknownYearSongs = ArrayList<Song>()
    for (song in librarySongs) {
        if (song.year > 0) {
            validYearMap.getOrPut(song.year) { ArrayList() }.add(song)
        } else {
            unknownYearSongs.add(song)
        }
    }
    val sortedYears = if (yearAscending) {
        validYearMap.keys.sorted()
    } else {
        validYearMap.keys.sortedDescending()
    }
    val yearList = sortedYears.map { yr ->
        CategoryBucket(
            key = "year_$yr",
            label = yr.toString(),
            songs = validYearMap[yr].orEmpty().toList(),
            isUnknown = false
        )
    }
    return if (unknownYearSongs.isNotEmpty()) {
        yearList + CategoryBucket(
            key = "year_unknown",
            label = unknownGenreLabel,
            songs = unknownYearSongs.toList(),
            isUnknown = true
        )
    } else {
        yearList
    }
}
