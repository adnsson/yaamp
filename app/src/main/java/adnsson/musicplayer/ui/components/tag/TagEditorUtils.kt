package adnsson.musicplayer.ui.components.tag

import adnsson.musicplayer.R
import adnsson.musicplayer.data.audio.TagEntry
import adnsson.musicplayer.data.audio.TagKeys
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.res.stringResource

internal const val ARTWORK_UI_KEY = "COVER_ART"

internal val SINGLE_KEYS = listOf(
    TagKeys.TITLE,
    TagKeys.ARTIST,
    TagKeys.ALBUM,
    TagKeys.ALBUMARTIST,
    TagKeys.COMPOSER,
    TagKeys.GENRE,
    TagKeys.DATE,
    TagKeys.TRACKNUMBER,
    TagKeys.TRACKTOTAL,
    TagKeys.DISCNUMBER,
    TagKeys.DISCTOTAL
)

internal val BATCH_KEYS = listOf(
    TagKeys.ARTIST,
    TagKeys.ALBUM,
    TagKeys.ALBUMARTIST,
    TagKeys.COMPOSER,
    TagKeys.GENRE,
    TagKeys.DATE
)

internal fun groupEntries(entries: List<TagEntry>): Map<String, String> {
    val map = LinkedHashMap<String, MutableList<String>>()
    for (e in entries) {
        val list = map.getOrPut(e.key) { mutableListOf() }
        if (e.value.isNotBlank() && e.value !in list) list.add(e.value)
    }
    val out = LinkedHashMap<String, String>()
    for ((k, v) in map) out[k] = v.joinToString(if (k == TagKeys.LYRICS) "\n\n" else "; ")
    return out
}

@Composable
internal fun tagLabel(key: String): String {
    TagKeys.labelRes(key)?.let { return stringResource(it) }
    if (key.startsWith("COMMENT:")) {
        return stringResource(R.string.tag_key_comment_desc, key.removePrefix("COMMENT:"))
    }
    if (key.startsWith("URL:")) {
        return stringResource(R.string.tag_key_url_desc, key.removePrefix("URL:"))
    }
    if (key.startsWith("URL_")) {
        return stringResource(R.string.tag_key_url_desc, key.removePrefix("URL_"))
    }
    return key
}
