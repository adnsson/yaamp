package adnsson.musicplayer.data.lyrics

import adnsson.musicplayer.model.Song
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource
import java.io.StringReader

/**
 * Online lyric adapters. Requests are deliberately user-triggered (never part of library scan).
 */
internal class OnlineLyricsRepository {
    enum class Provider(val label: String) {
        APPLE_MUSIC("Apple Music"),
        LRC_RED("lrc.red"),
        ZARZ_LRC("Zarz-LRC"),
        LYRICS_PLUS("LyricsPlus"),
        LRCLIB("LRCLIB")
    }

    fun fetch(song: Song, provider: Provider): String? {
        val title = song.title.trim()
        val artist = song.artist.trim()
        if (title.isEmpty() || artist.isEmpty()) return null
        return runCatching {
            when (provider) {
                Provider.LRCLIB -> fetchLrclib(song)
                Provider.LRC_RED -> fetchLrcRed(song)
                Provider.LYRICS_PLUS -> fetchLyricsPlus(song, null)
                Provider.APPLE_MUSIC -> fetchLyricsPlus(song, "apple")
                Provider.ZARZ_LRC -> fetchZarz(song)
            }?.takeIf { it.isNotBlank() }
        }.onFailure {
            android.util.Log.w("OnlineLyrics", "Fetch ${provider.label} failed", it)
        }.getOrNull()
    }

    private fun request(url: String): String? {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 15000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "AdnssonMusicPlayer/1.0 (Android)")
            setRequestProperty("Accept", "application/json, text/plain, application/xml")
        }
        return try {
            if (c.responseCode !in 200..299) null
            else c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { c.disconnect() }
    }

    private fun enc(v: String) = URLEncoder.encode(v, "UTF-8")
    private fun fetchLrclib(song: Song): String? {
        val url = "https://lrclib.net/api/get?track_name=${enc(song.title)}&artist_name=${enc(song.artist)}" +
            (song.album.takeIf { it.isNotBlank() }?.let { "&album_name=${enc(it)}" } ?: "") +
            (song.durationMs.takeIf { it > 0 }?.let { "&duration=${it / 1000}" } ?: "")
        val o = JSONObject(request(url) ?: return null)
        return o.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
            ?: o.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
    }

    private fun fetchLrcRed(song: Song): String? {
        val body = request("https://lrc.red/search.json?q=${enc(song.title + " " + song.artist)}") ?: return null
        val root = runCatching { JSONObject(body) }.getOrNull()
        val arr = if (root != null) {
            root.optJSONArray("results") ?: root.optJSONArray("data") ?: root.optJSONArray("songs")
        } else runCatching { JSONArray(body) }.getOrNull()
        val candidates = if (arr != null) {
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
        } else listOfNotNull(root)
        for (o in candidates) {
            val value = sequenceOf("lrc", "lyrics", "text", "content", "lyric").map { o.optString(it) }
                .firstOrNull { it.isNotBlank() && it != "null" }
            if (value != null) return value
        }
        return null
    }

    private fun fetchLyricsPlus(song: Song, source: String?): String? {
        val base = "https://lyricsplus.prjktla.my.id/v2/lyrics/get"
        val query = "title=${enc(song.title)}&artist=${enc(song.artist)}" +
            (song.album.takeIf { it.isNotBlank() }?.let { "&album=${enc(it)}" } ?: "") +
            (song.durationMs.takeIf { it > 0 }?.let { "&duration=${it / 1000.0}" } ?: "") +
            (source?.let { "&source=$it" } ?: "")
        val body = request("$base?$query") ?: return null
        val o = JSONObject(body)
        val lines = o.optJSONArray("lyrics") ?: return null
        val out = StringBuilder()
        for (i in 0 until lines.length()) {
            val line = lines.optJSONObject(i) ?: continue
            val words = line.optJSONArray("syllabus")
            val text = if (words != null && words.length() > 0) {
                buildString {
                    for (j in 0 until words.length()) {
                        val word = words.optJSONObject(j) ?: continue
                        val wordText = word.optString("text")
                        if (wordText.isNotEmpty()) {
                            append('<').append(lrcInlineTime(word.optDouble("time", 0.0).toLong())).append('>')
                            append(wordText)
                        }
                    }
                }
            } else line.optString("text")
            if (text.isBlank()) continue
            val ms = line.optDouble("time", 0.0).toLong()
            out.append(lrcTime(ms)).append(text.trim()).append('\n')
        }
        return out.toString().takeIf { it.isNotBlank() }
    }

    private fun fetchZarz(song: Song): String? {
        // Resolve the local track against Apple's public iTunes catalog, then use Zarz-LRC.
        val search = request("https://itunes.apple.com/search?term=${enc(song.artist + " " + song.title)}&entity=song&limit=8")
            ?: return null
        val results = JSONObject(search).optJSONArray("results") ?: return null
        val id = (0 until results.length()).asSequence().mapNotNull { results.optJSONObject(it) }
            .firstOrNull {
                it.optString("trackName").equals(song.title, true) &&
                    it.optString("artistName").contains(song.artist, true)
            }?.optString("trackId")?.takeIf { it.isNotBlank() } ?: return null
        val body = request("https://api.zarz.moe/apple-music/lyrics?id=$id&v=1") ?: return null
        val ttml = JSONObject(body).optString("ttmlContent").takeIf { it.isNotBlank() } ?: return null
        return parseTtml(ttml)
    }

    private fun parseTtml(ttml: String): String? = runCatching {
        val factory = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            isExpandEntityReferences = false
        }
        val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(ttml)))
        val nodes = doc.getElementsByTagName("p")
        buildString {
            for (i in 0 until nodes.length) {
                val node = nodes.item(i)
                val begin = node.attributes?.getNamedItem("begin")?.nodeValue ?: continue
                val ms = parseTtmlTime(begin) ?: continue
                val text = node.textContent.orEmpty().replace(Regex("\\s+"), " ").trim()
                if (text.isNotBlank()) append(lrcTime(ms)).append(text).append('\n')
            }
        }.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun parseTtmlTime(value: String): Long? {
        val parts = value.removeSuffix("s").split(':')
        return runCatching {
            if (value.endsWith("s")) (value.dropLast(1).toDouble() * 1000).toLong()
            else when (parts.size) {
                3 -> ((parts[0].toDouble() * 3600 + parts[1].toDouble() * 60 + parts[2].toDouble()) * 1000).toLong()
                2 -> ((parts[0].toDouble() * 60 + parts[1].toDouble()) * 1000).toLong()
                else -> value.toDouble().toLong()
            }
        }.getOrNull()
    }

    private fun lrcTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0)
        return "[%02d:%02d.%02d] ".format(Locale.US, safe / 60000, (safe / 1000) % 60, (safe % 1000) / 10)
    }

    private fun lrcInlineTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0)
        return "%02d:%02d.%02d".format(Locale.US, safe / 60000, (safe / 1000) % 60, (safe % 1000) / 10)
    }
}
