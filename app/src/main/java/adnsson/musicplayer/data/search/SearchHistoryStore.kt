package adnsson.musicplayer.data.search

import android.content.SharedPreferences
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import adnsson.musicplayer.model.SearchHistoryEntry
import adnsson.musicplayer.model.SearchHistoryItemType
import org.json.JSONArray
import org.json.JSONObject

private const val MAX_HISTORY_ITEMS = 12
private const val KEY_QUERIES = "search_history"
private const val KEY_ENTRIES = "search_history_entries"

/**
 * Riwayat pencarian (kueri teks + item yang pernah dibuka), disimpan sebagai JSON
 * di SharedPreferences. Format lama (teks ber-escape) tetap bisa dibaca dan otomatis
 * dikonversi saat riwayat berikutnya disimpan.
 */
@Stable
class SearchHistoryStore(private val prefs: SharedPreferences) {

    var queries: List<String> by mutableStateOf(loadQueries())
        private set

    var entries: List<SearchHistoryEntry> by mutableStateOf(loadEntries())
        private set

    fun recordQuery(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        queries = (listOf(clean) + queries.filterNot { it.equals(clean, ignoreCase = true) })
            .take(MAX_HISTORY_ITEMS)
        saveQueries()
    }

    fun recordEntry(entry: SearchHistoryEntry) {
        val cleanQuery = entry.query.trim()
        val cleanTitle = entry.title.trim()
        if (cleanQuery.isEmpty() && cleanTitle.isEmpty()) return
        val normalized = entry.copy(
            query = cleanQuery.ifEmpty { cleanTitle },
            title = cleanTitle.ifEmpty { cleanQuery }
        )
        entries = (listOf(normalized) + entries.filterNot { it.isSameItem(normalized) })
            .take(MAX_HISTORY_ITEMS)
        saveEntries()
    }

    fun removeQuery(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        queries = queries.filterNot { it.equals(clean, ignoreCase = true) }
        entries = entries.filterNot {
            it.query.equals(clean, ignoreCase = true) || it.title.equals(clean, ignoreCase = true)
        }
        saveQueries()
        saveEntries()
    }

    fun removeEntry(entry: SearchHistoryEntry) {
        entries = entries.filterNot {
            it.type == entry.type &&
                it.title.equals(entry.title, ignoreCase = true) &&
                it.query.equals(entry.query, ignoreCase = true)
        }
        saveEntries()
    }

    fun clear() {
        queries = emptyList()
        entries = emptyList()
        prefs.edit().remove(KEY_QUERIES).remove(KEY_ENTRIES).apply()
    }

    private fun SearchHistoryEntry.isSameItem(other: SearchHistoryEntry) =
        type == other.type &&
            title.equals(other.title, ignoreCase = true) &&
            subtitle.equals(other.subtitle, ignoreCase = true)

    private fun saveQueries() {
        val editor = prefs.edit()
        if (queries.isEmpty()) {
            editor.remove(KEY_QUERIES)
        } else {
            editor.putString(KEY_QUERIES, JSONArray(queries).toString())
        }
        editor.apply()
    }

    private fun saveEntries() {
        val editor = prefs.edit()
        if (entries.isEmpty()) {
            editor.remove(KEY_ENTRIES)
        } else {
            val array = JSONArray()
            entries.forEach { entry ->
                array.put(
                    JSONObject()
                        .put("type", entry.type.name)
                        .put("query", entry.query)
                        .put("title", entry.title)
                        .put("subtitle", entry.subtitle)
                        .put("cover", entry.coverUri.orEmpty())
                )
            }
            editor.putString(KEY_ENTRIES, array.toString())
        }
        editor.apply()
    }

    private fun loadQueries(): List<String> {
        val raw = prefs.getString(KEY_QUERIES, null) ?: return emptyList()
        val parsed = if (raw.startsWith("[")) {
            runCatching {
                val array = JSONArray(raw)
                List(array.length()) { array.getString(it) }
            }.getOrDefault(emptyList())
        } else {
            raw.split("\n").map { unescapeLegacy(it).trim() }
        }
        return parsed.filter { it.isNotEmpty() }.distinct().take(MAX_HISTORY_ITEMS)
    }

    private fun loadEntries(): List<SearchHistoryEntry> {
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return emptyList()
        val parsed = if (raw.startsWith("[")) {
            runCatching {
                val array = JSONArray(raw)
                List(array.length()) { index ->
                    val item = array.getJSONObject(index)
                    SearchHistoryEntry(
                        query = item.optString("query"),
                        title = item.optString("title"),
                        subtitle = item.optString("subtitle"),
                        coverUri = item.optString("cover").takeIf { it.isNotBlank() },
                        type = parseType(item.optString("type"))
                    )
                }
            }.getOrDefault(emptyList())
        } else {
            raw.split("\n").mapNotNull { line ->
                val parts = line.split("\t").map { unescapeLegacy(it) }
                if (parts.size < 4) {
                    null
                } else {
                    SearchHistoryEntry(
                        query = parts[1],
                        title = parts[2],
                        subtitle = parts[3],
                        coverUri = parts.getOrNull(4)?.takeIf { it.isNotBlank() },
                        type = parseType(parts[0])
                    )
                }
            }
        }
        return parsed.take(MAX_HISTORY_ITEMS)
    }

    private fun parseType(name: String): SearchHistoryItemType =
        runCatching { SearchHistoryItemType.valueOf(name) }.getOrDefault(SearchHistoryItemType.SONG)

    /** Membalik escape format lama (`\\`, `\n`, `\t`) dalam satu lintasan agar urutannya benar. */
    private fun unescapeLegacy(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '\\' && i + 1 < text.length) {
                when (text[i + 1]) {
                    'n' -> { out.append('\n'); i += 2; continue }
                    't' -> { out.append('\t'); i += 2; continue }
                    '\\' -> { out.append('\\'); i += 2; continue }
                }
            }
            out.append(c)
            i++
        }
        return out.toString()
    }
}
