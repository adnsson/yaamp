package adnsson.musicplayer.data.metadata

import androidx.compose.foundation.layout.size
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class EditableMetadata(
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val genre: String,
    val year: String,
    val trackNumber: String,
    val sourceLabel: String? = null,
    val artworkUrl: String? = null,
    val similarity: Float = 0f
)

private fun normalizeForMatch(s: String): String =
    s.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

private fun computeSimilarity(
    targetTitle: String,
    targetArtist: String,
    candidateTitle: String,
    candidateArtist: String
): Float {
    val tA = normalizeForMatch(targetArtist)
    val cA = normalizeForMatch(candidateArtist)
    val tT = normalizeForMatch(targetTitle)
    val cT = normalizeForMatch(candidateTitle)
    fun tokenScore(a: String, b: String): Float {
        if (a.isBlank() || b.isBlank()) return 0f
        if (a == b) return 1f
        if (a.contains(b) || b.contains(a)) return 0.85f
        val tokA = a.split(' ').filter { it.isNotBlank() }.toSet()
        val tokB = b.split(' ').filter { it.isNotBlank() }.toSet()
        if (tokA.isEmpty() || tokB.isEmpty()) return 0f
        val inter = tokA.intersect(tokB).size.toFloat()
        val union = tokA.union(tokB).size.toFloat()
        return if (union > 0f) inter / union else 0f
    }
    val artistScore = tokenScore(tA, cA)
    val titleScore = if (tT.isBlank()) artistScore else tokenScore(tT, cT)
    return ((artistScore * 0.45f) + (titleScore * 0.55f)).coerceIn(0f, 1f)
}

suspend fun fetchAllProvidersMetadata(
    query: String,
    targetTitle: String,
    targetArtist: String,
    isAlbum: Boolean
): List<EditableMetadata> = withContext(Dispatchers.IO) {
    if (query.isBlank()) return@withContext emptyList()
    val encoded = URLEncoder.encode(query, "UTF-8")
    val deezerJob = async {
        runCatching {
            val endpoint = if (isAlbum) {
                "https://api.deezer.com/search/album?q=$encoded&limit=8"
            } else {
                "https://api.deezer.com/search/track?q=$encoded&limit=8"
            }
            val json = httpGetJson(endpoint) ?: return@runCatching emptyList()
            val data = json.optJSONArray("data") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val artistName = item.optJSONObject("artist")?.optString("name").orEmpty()
                    val albumObj = item.optJSONObject("album")
                    val albumTitle = if (isAlbum) item.optString("title") else albumObj?.optString("title").orEmpty()
                    val title = if (isAlbum) "" else item.optString("title")
                    val year = item.optString("release_date").take(4).filter { it.isDigit() }
                    val cover = if (isAlbum) item.optString("cover_xl") else albumObj?.optString("cover_xl").orEmpty()
                    val sim = computeSimilarity(
                        targetTitle,
                        targetArtist,
                        title.ifBlank { albumTitle },
                        artistName
                    )
                    add(
                        EditableMetadata(
                            title = title,
                            artist = artistName,
                            album = albumTitle,
                            albumArtist = artistName,
                            genre = "",
                            year = year,
                            trackNumber = "",
                            sourceLabel = "Deezer",
                            artworkUrl = cover.ifBlank { null },
                            similarity = sim
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }
    val itunesJob = async {
        runCatching {
            val entity = if (isAlbum) "album" else "song"
            val endpoint = "https://itunes.apple.com/search?term=$encoded&entity=$entity&limit=8"
            val json = httpGetJson(endpoint) ?: return@runCatching emptyList()
            val results = json.optJSONArray("results") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val artistName = item.optString("artistName")
                    val albumTitle = item.optString("collectionName")
                    val genre = item.optString("primaryGenreName")
                    val year = item.optString("releaseDate").take(4).filter { it.isDigit() }
                    val trackNum = item.optInt("trackNumber", 0).takeIf { it > 0 }?.toString().orEmpty()
                    val title = if (isAlbum) "" else item.optString("trackName")
                    val artwork = item.optString("artworkUrl100").replace("100x100bb", "600x600bb")
                    val sim = computeSimilarity(
                        targetTitle,
                        targetArtist,
                        title.ifBlank { albumTitle },
                        artistName
                    )
                    add(
                        EditableMetadata(
                            title = title,
                            artist = artistName,
                            album = albumTitle,
                            albumArtist = artistName,
                            genre = genre,
                            year = year,
                            trackNumber = trackNum,
                            sourceLabel = "Apple Music",
                            artworkUrl = artwork.ifBlank { null },
                            similarity = sim
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }
    listOf(deezerJob, itunesJob)
        .awaitAll()
        .flatten()
        .filter { it.artist.isNotBlank() || it.album.isNotBlank() || it.title.isNotBlank() }
        .sortedByDescending { it.similarity }
}

private fun httpGetJson(url: String): JSONObject? {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 8_000
        readTimeout = 10_000
        setRequestProperty("Accept", "application/json")
        setRequestProperty("User-Agent", "AdnssonMusicPlayer/1.0")
    }
    return try {
        if (conn.responseCode !in 200..299) null
        else JSONObject(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
    } finally {
        conn.disconnect()
    }
}
