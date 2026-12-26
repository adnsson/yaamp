package adnsson.musicplayer.ui.components.tag

import adnsson.musicplayer.data.audio.SongTagData
import adnsson.musicplayer.data.audio.TagKeys
import adnsson.musicplayer.ui.components.tag.TagFieldState
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.key

internal fun fillTagFields(
    datas: List<SongTagData>,
    isBatch: Boolean,
    allWritable: Boolean,
    mainFields: MutableMap<String, TagFieldState>,
    extraFields: MutableList<TagFieldState>
) {
    val grouped = datas.map { groupEntries(it.entries) }
    mainFields.clear()
    extraFields.clear()
    val mainKeys = if (isBatch) BATCH_KEYS else SINGLE_KEYS
    for (k in mainKeys) {
        val values = grouped.map { it[k].orEmpty() }
        val same = values.distinct().size == 1
        mainFields[k] = TagFieldState(
            key = k,
            original = if (same) values[0] else "",
            readOnly = !allWritable && k !in TagKeys.MEDIASTORE_KEYS,
            mixed = !same
        )
    }
    if (allWritable) {
        val artOriginal = grouped.firstOrNull()?.get(ARTWORK_UI_KEY).orEmpty()
        mainFields[ARTWORK_UI_KEY] = TagFieldState(
            key = ARTWORK_UI_KEY,
            original = artOriginal,
            readOnly = false,
            mixed = false
        )
    }
    val order = TagKeys.SUGGESTED_EXTRA
    val orderComparator = compareBy<String>(
        { order.indexOf(it).let { i -> if (i < 0) Int.MAX_VALUE else i } },
        { it }
    )
    val extraKeys: List<String> = if (isBatch) {
        order.filter { it != TagKeys.LYRICS && it != "ISRC" }
    } else {
        val existing = grouped[0].keys.filter { it !in SINGLE_KEYS && it != ARTWORK_UI_KEY }
        (existing + order.filter { it !in existing }).distinct().sortedWith(orderComparator)
    }
    for (k in extraKeys) {
        val values = grouped.map { it[k].orEmpty() }
        val same = values.distinct().size == 1
        extraFields.add(
            TagFieldState(
                key = k,
                original = if (same) values[0] else "",
                readOnly = !allWritable || k.startsWith("URL_"),
                mixed = !same
            )
        )
    }
}

internal fun collectTagChanges(
    mainFields: Map<String, TagFieldState>,
    extraFields: List<TagFieldState>
): Map<String, String> {
    val out = LinkedHashMap<String, String>()
    mainFields.forEach { (key, field) ->
        if (key != ARTWORK_UI_KEY && field.dirty && !field.readOnly) {
            out[key] = field.value.trim()
        }
    }
    extraFields.forEach { if (it.dirty && !it.readOnly) out[it.key] = it.value.trim() }
    fun pair(a: String, b: String) {
        if (out.containsKey(a) || out.containsKey(b)) {
            mainFields[a]?.let { if (!it.readOnly) out[a] = it.value.trim() }
            mainFields[b]?.let { if (!it.readOnly) out[b] = it.value.trim() }
        }
    }
    pair(TagKeys.TRACKNUMBER, TagKeys.TRACKTOTAL)
    pair(TagKeys.DISCNUMBER, TagKeys.DISCTOTAL)
    return out
}
