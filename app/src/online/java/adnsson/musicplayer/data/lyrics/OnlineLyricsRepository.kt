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

    private data class Response(val code: Int, val body: String)

    private fun http(url: String, readTimeoutMs: Int = 15000): Response {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = readTimeoutMs
            requestMethod = "GET"
            setRequestProperty("User-Agent", "AdnssonMusicPlayer/1.0 (Android)")
            setRequestProperty("Accept", "application/json, text/plain, application/xml")
        }
        return try {
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) android.util.Log.w("OnlineLyrics", "HTTP $code: $url")
            Response(code, body)
        } finally { c.disconnect() }
    }

    private fun request(url: String): String? =
        http(url).takeIf { it.code in 200..299 }?.body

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
        val term = enc(song.title + " " + song.artist)
        val body = request("https://lrc.red/search.json?q=$term") ?: return null
        val hits = JSONObject(body).optJSONArray("hits") ?: return null
        val durationSec = song.durationMs / 1000.0
        val best = (0 until hits.length()).mapNotNull { hits.optJSONObject(it) }
            .filter {
                it.optString("isrc").isNotBlank() &&
                    matches(song, it.optString("title"), it.optString("artist"))
            }
            .map { it to if (durationSec > 0 && it.optDouble("duration", 0.0) > 0) {
                kotlin.math.abs(it.optDouble("duration") - durationSec)
            } else 0.0 }
            .filter { it.second <= MAX_DURATION_DIFF_SEC }
            .minByOrNull { it.second }?.first ?: return null

        val doc = JSONObject(request("https://lrc.red/s/${enc(best.optString("isrc"))}.song.json") ?: return null)
        val lrc = doc.optString("lyrics").takeIf { it.isNotBlank() && it != "null" }
        if (lrc != null && LRC_TIMESTAMP.containsMatchIn(lrc)) return lrc
        val ttml = doc.optString("source").takeIf { it.isNotBlank() && it != "null" }
        return ttml?.let { parseTtml(it) } ?: lrc
    }

    private fun normalize(value: String): String = value.lowercase(Locale.ROOT)
        .replace(Regex("[\\(\\[][^\\)\\]]*[\\)\\]]"), " ")
        .replace(Regex("\\b(feat|ft|featuring)\\b.*"), " ")
        .replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ")
        .trim()

    private fun matches(song: Song, title: String, artist: String): Boolean {
        val wantTitle = normalize(song.title)
        val wantArtist = normalize(song.artist)
        val gotArtist = normalize(artist)
        if (wantTitle.isEmpty() || normalize(title) != wantTitle) return false
        return gotArtist.isNotEmpty() && wantArtist.isNotEmpty() &&
            (gotArtist.contains(wantArtist) || wantArtist.contains(gotArtist))
    }

    private fun fetchLyricsPlus(song: Song, source: String?): String? {
        val query = "title=${enc(song.title)}&artist=${enc(song.artist)}" +
            (song.album.takeIf { it.isNotBlank() }?.let { "&album=${enc(it)}" } ?: "") +
            (song.durationMs.takeIf { it > 0 }?.let { "&duration=${it / 1000.0}" } ?: "") +
            (source?.let { "&source=$it" } ?: "")
        val body = requestLyricsPlus(query) ?: return null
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

    /** Mirrors are tried in order because individual LyricsPlus hosts go down often. */
    private fun requestLyricsPlus(query: String): String? {
        for (host in LYRICS_PLUS_HOSTS) {
            val response = runCatching { http("$host/v2/lyrics/get?$query", 10000) }
                .onFailure { android.util.Log.w("OnlineLyrics", "Mirror failed: $host", it) }
                .getOrNull() ?: continue
            if (response.code in 200..299 && response.body.trimStart().startsWith("{")) return response.body
            // A JSON 404 means the mirror works but has no lyrics for this song.
            if (response.code == 404 && response.body.trimStart().startsWith("{")) return null
        }
        return null
    }

    private fun fetchZarz(song: Song): String? {
        // Resolve the local track against Apple's public iTunes catalog, then use Zarz-LRC.
        val search = request("https://itunes.apple.com/search?term=${enc(song.artist + " " + song.title)}&entity=song&limit=8")
            ?: return null
        val results = JSONObject(search).optJSONArray("results") ?: return null
        val id = (0 until results.length()).asSequence().mapNotNull { results.optJSONObject(it) }
            .firstOrNull {
                matches(song, it.optString("trackName"), it.optString("artistName"))
            }?.optString("trackId")?.takeIf { it.isNotBlank() } ?: return null
        val body = request("https://api.zarz.moe/apple-music/lyrics?id=$id&v=1") ?: return null
        val ttml = JSONObject(body).optString("ttmlContent").takeIf { it.isNotBlank() } ?: return null
        return parseTtml(ttml)
    }

    private fun parseTtml(ttml: String): String? = runCatching {
        if (ttml.contains("<!DOCTYPE", ignoreCase = true)) return@runCatching null
        // Android's parser rejects these features with an exception, so each one is optional.
        val factory = DocumentBuilderFactory.newInstance().apply {
            listOf(
                "http://apache.org/xml/features/disallow-doctype-decl" to true,
                "http://xml.org/sax/features/external-general-entities" to false,
                "http://xml.org/sax/features/external-parameter-entities" to false
            ).forEach { (name, value) -> runCatching { setFeature(name, value) } }
            runCatching { isExpandEntityReferences = false }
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
                else -> (value.toDouble() * 1000).toLong()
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

    private companion object {
        const val MAX_DURATION_DIFF_SEC = 7.0
        val LRC_TIMESTAMP = Regex("\\[\\d{1,2}:\\d{2}")
        val LYRICS_PLUS_HOSTS = listOf(
            "https://lyricsplus.binimum.org",
            "https://lyricsplus.atomix.one",
            "https://lyricsplus-seven.vercel.app",
            "https://lyricsplus.prjktla.workers.dev",
            "https://lyricsplus.prjktla.my.id"
        )
    }
}
