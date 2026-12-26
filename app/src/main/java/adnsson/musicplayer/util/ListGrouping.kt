package adnsson.musicplayer.util

import adnsson.musicplayer.model.Song
import adnsson.musicplayer.R
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.*
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class GroupPosition { SINGLE, TOP, MIDDLE, BOTTOM }

fun groupCardShape(position: GroupPosition): RoundedCornerShape = when (position) {
    GroupPosition.SINGLE -> RoundedCornerShape(Dimens.Space20)
    GroupPosition.TOP -> RoundedCornerShape(topStart = Dimens.Space20, topEnd = Dimens.Space20, bottomStart = Dimens.Space4, bottomEnd = Dimens.Space4)
    GroupPosition.MIDDLE -> RoundedCornerShape(Dimens.Space4)
    GroupPosition.BOTTOM -> RoundedCornerShape(topStart = Dimens.Space4, topEnd = Dimens.Space4, bottomStart = Dimens.Space20, bottomEnd = Dimens.Space20)
}

fun categoryKeyFor(text: String): String {
    val first = text.trim().firstOrNull()?.uppercaseChar()
    return if (first != null && first in 'A'..'Z') first.toString() else "#"
}

sealed interface CategorizedRow<out T> {
    data class Header(val letter: String) : CategorizedRow<Nothing>
    data class Item<T>(val data: T, val indexInFlatList: Int, val position: GroupPosition) : CategorizedRow<T>
}

fun <T> buildCategorizedRows(
    items: List<T>,
    sortAscending: Boolean = true,
    labelSelector: (T) -> String
): Pair<List<CategorizedRow<T>>, List<String>> {
    val grouped = items.groupBy { categoryKeyFor(labelSelector(it)) }
    val sortedKeys = if (sortAscending) {
        grouped.keys.sortedWith(compareBy({ it == "#" }, { it }))
    } else {
        grouped.keys.sortedWith(compareBy<String> { it == "#" }.thenByDescending { it })
    }
    val rows = mutableListOf<CategorizedRow<T>>()
    val scrollLabels = mutableListOf<String>()
    var flatIndex = 0

    sortedKeys.forEach { key ->
        val groupItems = grouped[key].orEmpty()
        rows.add(CategorizedRow.Header(key))
        scrollLabels.add(key)

        groupItems.forEachIndexed { idx, item ->
            val pos = when {
                groupItems.size == 1 -> GroupPosition.SINGLE
                idx == 0 -> GroupPosition.TOP
                idx == groupItems.lastIndex -> GroupPosition.BOTTOM
                else -> GroupPosition.MIDDLE
            }
            rows.add(CategorizedRow.Item(item, flatIndex, pos))
            scrollLabels.add(key)
            flatIndex++
        }
    }
    return rows to scrollLabels
}

fun dateAddedBucketLabel(dateAddedSeconds: Long): String {
    if (dateAddedSeconds <= 0L) return "Unknown"
    val addedMillis = dateAddedSeconds * 1000L
    val nowCal = Calendar.getInstance()
    val startOfToday = (nowCal.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val dayMs = 86_400_000L
    return when {
        addedMillis >= startOfToday -> "Today"
        addedMillis >= startOfToday - dayMs -> "Yesterday"
        addedMillis >= startOfToday - 7L * dayMs -> "This Week"
        addedMillis >= startOfToday - 30L * dayMs -> "This Month"
        else -> SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date(addedMillis))
    }
}

fun <T> buildDateAddedRows(
    items: List<T>,
    ascending: Boolean,
    dateAddedSelector: (T) -> Long
): Pair<List<CategorizedRow<T>>, List<String>> {
    val sorted = items.sortedBy { dateAddedSelector(it) }.let { if (ascending) it else it.reversed() }
    val rows = mutableListOf<CategorizedRow<T>>()
    val labels = mutableListOf<String>()
    var flatIndex = 0
    var start = 0
    while (start < sorted.size) {
        val key = dateAddedBucketLabel(dateAddedSelector(sorted[start]))
        var end = start
        while (end < sorted.size && dateAddedBucketLabel(dateAddedSelector(sorted[end])) == key) end++
        rows.add(CategorizedRow.Header(key))
        labels.add(key)
        for (k in start until end) {
            val size = end - start
            val idx = k - start
            val pos = when {
                size == 1 -> GroupPosition.SINGLE
                idx == 0 -> GroupPosition.TOP
                idx == size - 1 -> GroupPosition.BOTTOM
                else -> GroupPosition.MIDDLE
            }
            rows.add(CategorizedRow.Item(sorted[k], flatIndex, pos))
            labels.add(key)
            flatIndex++
        }
        start = end
    }
    return rows to labels
}

fun durationBucketLabel(durationMs: Long): String {
    val min = durationMs / 60_000L
    return when {
        min < 2 -> "< 2 min"
        min < 3 -> "2–3 min"
        min < 4 -> "3–4 min"
        min < 5 -> "4–5 min"
        min < 7 -> "5–7 min"
        min < 10 -> "7–10 min"
        else -> "10+ min"
    }
}

fun buildDurationRows(
    songs: List<Song>,
    ascending: Boolean
): Pair<List<CategorizedRow<Song>>, List<String>> {
    val sorted = songs.sortedBy { it.durationMs }.let { if (ascending) it else it.reversed() }
    val rows = mutableListOf<CategorizedRow<Song>>()
    val labels = mutableListOf<String>()
    var flatIndex = 0
    var start = 0
    while (start < sorted.size) {
        val key = durationBucketLabel(sorted[start].durationMs)
        var end = start
        while (end < sorted.size && durationBucketLabel(sorted[end].durationMs) == key) end++
        rows.add(CategorizedRow.Header(key))
        labels.add(key)
        for (k in start until end) {
            val size = end - start
            val idx = k - start
            val pos = when {
                size == 1 -> GroupPosition.SINGLE
                idx == 0 -> GroupPosition.TOP
                idx == size - 1 -> GroupPosition.BOTTOM
                else -> GroupPosition.MIDDLE
            }
            rows.add(CategorizedRow.Item(sorted[k], flatIndex, pos))
            labels.add(key)
            flatIndex++
        }
        start = end
    }
    return rows to labels
}

@Composable
fun localizedBucketLabel(label: String): String = when (label) {
    "Today" -> stringResource(R.string.bucket_today)
    "Yesterday" -> stringResource(R.string.bucket_yesterday)
    "This Week" -> stringResource(R.string.bucket_this_week)
    "This Month" -> stringResource(R.string.bucket_this_month)
    "Unknown" -> stringResource(R.string.bucket_unknown)
    "< 2 min" -> stringResource(R.string.dur_lt2)
    "2–3 min" -> stringResource(R.string.dur_2_3)
    "3–4 min" -> stringResource(R.string.dur_3_4)
    "4–5 min" -> stringResource(R.string.dur_4_5)
    "5–7 min" -> stringResource(R.string.dur_5_7)
    "7–10 min" -> stringResource(R.string.dur_7_10)
    "10+ min" -> stringResource(R.string.dur_10_plus)
    else -> label
}

@Composable
fun LocalizedCategoryHeader(label: String) {
    PreferenceCategoryHeader(localizedBucketLabel(label))
}

@Composable
fun PreferenceCategoryHeader(letter: String) {
    Text(
        text = letter,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Dimens.Space24, end = Dimens.Space24, top = Dimens.Space14, bottom = Dimens.Space6)
    )
}

fun groupPositionFor(index: Int, totalSize: Int): GroupPosition = when {
    totalSize <= 1 -> GroupPosition.SINGLE
    index == 0 -> GroupPosition.TOP
    index == totalSize - 1 -> GroupPosition.BOTTOM
    else -> GroupPosition.MIDDLE
}
