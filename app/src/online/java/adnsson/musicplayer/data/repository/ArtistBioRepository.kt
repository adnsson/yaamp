package adnsson.musicplayer.data.repository

import android.content.Context
import android.net.Uri
import android.util.Base64
import adnsson.musicplayer.util.splitArtistNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class ArtistBio(
    val pageTitle: String,
    val extract: String,
    val pageUrl: String,
    val description: String? = null
)

data class ArtistPhoto(
    /** ~250px: Artists tab rows (shown at 50dp). */
    val thumbUrl: String,
    /** ~500px: Artist Detail hero (224dp). */
    val heroUrl: String,
    /** ~1000px: only loaded when the fullscreen viewer is opened or the photo is saved. */
    val fullUrl: String
)

object ArtistBioRepository {
    private const val PREFS_NAME = "artist_bio_cache"
    private const val CACHE_TTL_MS = 30L * 24L * 60L * 60L * 1000L
    // Bump this whenever matching rules change so old incorrect matches are not reused.
    private const val CACHE_VERSION = "v3_strict_artist_match"

    private const val PHOTO_PREFS_NAME = "artist_photo_cache"
    private const val PHOTO_HIT_TTL_MS = 30L * 24L * 60L * 60L * 1000L
    // Artists Deezer does not know are remembered for a shorter time, then retried.
    private const val PHOTO_MISS_TTL_MS = 7L * 24L * 60L * 60L * 1000L
    private const val PHOTO_CACHE_VERSION = "v2_sizes"
    private const val PHOTO_KEY_PREFIX = "photo_${PHOTO_CACHE_VERSION}_"

    // User-selected artist portraits are copied into app-private storage so they remain
    // available after the picker grants are gone and do not depend on SAF permissions.
    private const val CUSTOM_PHOTO_PREFS_NAME = "artist_custom_photo_cache"
    private const val CUSTOM_PHOTO_DIR = "artist_custom_photos"
    private const val CUSTOM_PHOTO_KEY_PREFIX = "custom_"

    private val _artistPhotoUrls = MutableStateFlow<Map<String, ArtistPhoto>>(emptyMap())

    /**
     * Known Deezer photos keyed by normalized artist name. Artist Detail and the Artists tab
     * both read this, so a photo fetched in Detail shows up in the tab without extra requests.
     * Look entries up with [photoFor].
     */
    val artistPhotoUrls: StateFlow<Map<String, ArtistPhoto>> = _artistPhotoUrls.asStateFlow()

    private val _customArtistPhotos = MutableStateFlow<Map<String, Uri>>(emptyMap())
    val customArtistPhotos: StateFlow<Map<String, Uri>> = _customArtistPhotos.asStateFlow()

    fun customPhotoFor(photos: Map<String, Uri>, artistName: String): Uri? =
        photos[normalize(artistName.trim())]

    suspend fun loadCustomArtistPhotos(context: Context) {
        withContext(Dispatchers.IO) {
            val prefs = context.applicationContext
                .getSharedPreferences(CUSTOM_PHOTO_PREFS_NAME, Context.MODE_PRIVATE)
            val loaded = HashMap<String, Uri>()
            for ((key, value) in prefs.all) {
                if (!key.startsWith(CUSTOM_PHOTO_KEY_PREFIX) || value !is String) continue
                val file = File(value)
                if (file.isFile && file.length() > 0L) {
                    loaded[key.removePrefix(CUSTOM_PHOTO_KEY_PREFIX)] = Uri.fromFile(file)
                } else {
                    prefs.edit().remove(key).apply()
                }
            }
            // Preserve any photo selected during a concurrent load; in-memory values win.
            _customArtistPhotos.update { loaded + it }
        }
    }

    suspend fun setCustomArtistPhoto(context: Context, artistName: String, source: Uri): Uri? =
        withContext(Dispatchers.IO) {
            val normalizedName = normalize(artistName.trim())
            if (normalizedName.isBlank()) return@withContext null

            val appContext = context.applicationContext
            val directory = File(appContext.filesDir, CUSTOM_PHOTO_DIR).apply { mkdirs() }
            val fileKey = Base64.encodeToString(
                normalizedName.toByteArray(Charsets.UTF_8),
                Base64.NO_WRAP or Base64.URL_SAFE
            )
            val destination = File(directory, "$fileKey.img")
            val temporary = File(directory, "$fileKey.tmp")
            val copied = runCatching {
                val input = appContext.contentResolver.openInputStream(source)
                    ?: error("Unable to open selected image")
                input.use { stream ->
                    FileOutputStream(temporary).use { output -> stream.copyTo(output) }
                }
                temporary.isFile && temporary.length() > 0L &&
                    (destination.delete() || !destination.exists()) && temporary.renameTo(destination)
            }.getOrDefault(false)
            if (!copied) {
                temporary.delete()
                return@withContext null
            }

            val uri = Uri.fromFile(destination)
            appContext.getSharedPreferences(CUSTOM_PHOTO_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(CUSTOM_PHOTO_KEY_PREFIX + normalizedName, destination.absolutePath)
                .apply()
            _customArtistPhotos.update { it + (normalizedName to uri) }
            uri
        }

    fun exportCaches(context: Context): JSONObject {
        fun dump(prefsName: String, prefix: String) = JSONObject().apply {
            context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE).all
                .forEach { (key, value) -> if (key.startsWith(prefix) && value is String) put(key, value) }
        }
        return JSONObject()
            .put("bios", dump(PREFS_NAME, "bio_"))
            .put("photos", dump(PHOTO_PREFS_NAME, PHOTO_KEY_PREFIX))
    }

    fun customPhotoFiles(context: Context): Map<String, File> =
        context.applicationContext
            .getSharedPreferences(CUSTOM_PHOTO_PREFS_NAME, Context.MODE_PRIVATE).all
            .mapNotNull { (key, value) ->
                if (!key.startsWith(CUSTOM_PHOTO_KEY_PREFIX) || value !is String) return@mapNotNull null
                val file = File(value)
                if (file.isFile && file.length() > 0L) key.removePrefix(CUSTOM_PHOTO_KEY_PREFIX) to file else null
            }
            .toMap()

    suspend fun restoreCaches(context: Context, data: JSONObject, customPhotos: Map<String, File>) {
        withContext(Dispatchers.IO) {
            fun load(prefsName: String, prefix: String, source: JSONObject?, refresh: Boolean) {
                if (source == null) return
                val editor = context.applicationContext
                    .getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit()
                for (key in source.keys()) {
                    if (!key.startsWith(prefix)) continue
                    runCatching {
                        val json = JSONObject(source.getString(key))
                        // Bio kedaluwarsa tidak tampil saat offline, jadi umurnya diperbarui.
                        if (refresh) json.put("cachedAt", System.currentTimeMillis())
                        editor.putString(key, json.toString())
                    }
                }
                editor.apply()
            }
            load(PREFS_NAME, "bio_", data.optJSONObject("bios"), refresh = true)
            load(PHOTO_PREFS_NAME, PHOTO_KEY_PREFIX, data.optJSONObject("photos"), refresh = false)
        }
        for ((name, file) in customPhotos) {
            setCustomArtistPhoto(context, name, Uri.fromFile(file))
        }
        photoCacheLoaded = false
        loadCachedArtistPhotos(context)
    }

    @Volatile
    private var photoCacheLoaded = false

    private val musicTerms = listOf(
        "band", "musician", "singer", "songwriter", "rapper", "dj", "record producer",
        "composer", "pianist", "guitarist", "drummer", "bassist", "violinist", "cellist",
        "vocalist", "duo", "trio", "quartet", "ensemble", "orchestra", "choir",
        "musical group", "music group", "musical artist", "music project",
        "penyanyi", "grup musik", "musisi", "komposer", "produser rekaman"
    )

    private val strongMusicTerms = listOf(
        "band", "musician", "singer", "songwriter", "rapper", "dj", "record producer",
        "composer", "vocalist", "musical group", "music group", "musical artist",
        "music project", "penyanyi", "grup musik", "musisi", "komposer"
    )

    private val nonArtistTerms = listOf(
        "disambiguation", "may refer to", "album", "song", "single", "record label",
        "company", "software", "film", "television", "video game", "novel",
        "municipality", "footballer", "politician", "actor", "actress",
        "architecture", "building", "arsitek", "perusahaan"
    )

    suspend fun getArtistBio(context: Context, artistName: String): ArtistBio? {
        val names = splitArtistNames(artistName)
        if (names.isEmpty()) return null

        val bios = names.mapNotNull { getSingleArtistBio(context, it) }
        if (bios.isEmpty()) return null
        if (bios.size == 1) return bios.first()

        return ArtistBio(
            pageTitle = bios.joinToString(" • ") { it.pageTitle },
            extract = bios.joinToString("\n\n") { bio ->
                val heading = bio.pageTitle
                "$heading\n${bio.extract}"
            },
            pageUrl = bios.first().pageUrl,
            description = bios.mapNotNull { it.description }.distinct().joinToString(" • ")
                .ifBlank { null }
        )
    }

    fun photoFor(photos: Map<String, ArtistPhoto>, artistName: String): ArtistPhoto? =
        photos[normalize(artistName.trim())]

    suspend fun loadCachedArtistPhotos(context: Context) {
        if (photoCacheLoaded) return
        withContext(Dispatchers.IO) {
            if (photoCacheLoaded) return@withContext
            val prefs = context.applicationContext
                .getSharedPreferences(PHOTO_PREFS_NAME, Context.MODE_PRIVATE)
            val all = prefs.all

            val outdatedKeys = all.keys.filter {
                it.startsWith("photo_") && !it.startsWith(PHOTO_KEY_PREFIX)
            }
            if (outdatedKeys.isNotEmpty()) {
                prefs.edit().apply { outdatedKeys.forEach { remove(it) } }.apply()
            }

            val loaded = HashMap<String, ArtistPhoto>()
            for ((key, value) in all) {
                if (!key.startsWith(PHOTO_KEY_PREFIX) || value !is String) continue
                runCatching {
                    val json = JSONObject(value)
                    // Expired entries are still shown (Detail refreshes them when opened).
                    json.toArtistPhotoOrNull()?.let { loaded[json.getString("name")] = it }
                }
            }
            // Entries already published in memory are newer than disk, so they win.
            _artistPhotoUrls.update { loaded + it }
            photoCacheLoaded = true
        }
    }

    /**
     * Deezer photo for an artist. Cached on disk (hit and miss), so it only hits the network
     * when there is no fresh cache entry. A network failure is never cached.
     */
    suspend fun getArtistPhoto(context: Context, artistName: String): ArtistPhoto? =
        withContext(Dispatchers.IO) {
            val name = artistName.trim().replace(Regex("\\s+"), " ")
            val normalizedName = normalize(name)
            if (normalizedName.isBlank()) return@withContext null

            val prefs = context.applicationContext
                .getSharedPreferences(PHOTO_PREFS_NAME, Context.MODE_PRIVATE)
            val key = PHOTO_KEY_PREFIX + Base64.encodeToString(
                normalizedName.toByteArray(Charsets.UTF_8),
                Base64.NO_WRAP or Base64.URL_SAFE
            )

            var stalePhoto: ArtistPhoto? = null
            prefs.getString(key, null)?.let { cached ->
                runCatching {
                    val json = JSONObject(cached)
                    val photo = json.toArtistPhotoOrNull()
                    val ttl = if (photo == null) PHOTO_MISS_TTL_MS else PHOTO_HIT_TTL_MS
                    if (System.currentTimeMillis() - json.optLong("cachedAt") < ttl) {
                        publishPhoto(normalizedName, photo)
                        return@withContext photo
                    }
                    stalePhoto = photo
                }
            }

            runCatching {
                val photo = fetchDeezerPhoto(name)
                prefs.edit().putString(
                    key,
                    JSONObject()
                        .put("name", normalizedName)
                        .put("thumb", photo?.thumbUrl ?: "")
                        .put("hero", photo?.heroUrl ?: "")
                        .put("full", photo?.fullUrl ?: "")
                        .put("cachedAt", System.currentTimeMillis())
                        .toString()
                ).apply()
                publishPhoto(normalizedName, photo)
                photo
            }.getOrElse { stalePhoto }
        }

    private fun JSONObject.toArtistPhotoOrNull(): ArtistPhoto? {
        val thumb = optString("thumb")
        val hero = optString("hero")
        val full = optString("full")
        if (thumb.isBlank() || hero.isBlank() || full.isBlank()) return null
        return ArtistPhoto(thumbUrl = thumb, heroUrl = hero, fullUrl = full)
    }

    private fun publishPhoto(normalizedName: String, photo: ArtistPhoto?) {
        _artistPhotoUrls.update { current ->
            when {
                photo == null -> current - normalizedName
                current[normalizedName] == photo -> current
                else -> current + (normalizedName to photo)
            }
        }
    }

    /** Exact (normalized) name match only; among duplicates the artist with most fans wins. */
    private fun fetchDeezerPhoto(artistName: String): ArtistPhoto? {
        for (candidate in splitArtistNames(artistName)) {
            val wanted = normalize(candidate)
            if (wanted.isBlank()) continue

            val response = getJson("https://api.deezer.com/search/artist?q=${encode(candidate)}&limit=10")
            // Deezer reports errors (e.g. quota) with HTTP 200 and an "error" object.
            if (response.has("error")) {
                error("Deezer: ${response.optJSONObject("error")?.optString("message")}")
            }
            val data = response.optJSONArray("data") ?: continue

            var best: Pair<Long, ArtistPhoto>? = null
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                if (normalize(item.optString("name")) != wanted) continue
                val photo = pickDeezerPhoto(item) ?: continue
                val fans = item.optLong("nb_fan")
                if (best == null || fans > best.first) best = fans to photo
            }
            best?.let { return it.second }
        }
        return null
    }

    /**
     * Deezer returns ".../artist//1000x1000..." (empty hash) for artists without a photo,
     * so those are treated as missing. Sizes: medium 250px, big 500px, xl 1000px.
     */
    private fun pickDeezerPhoto(item: JSONObject): ArtistPhoto? {
        fun valid(field: String): String? = item.optString(field)
            .takeIf { it.startsWith("http") && !it.contains("/artist//") }
            ?.replaceFirst("http://", "https://")

        val medium = valid("picture_medium")
        val big = valid("picture_big")
        val xl = valid("picture_xl")
        return ArtistPhoto(
            thumbUrl = medium ?: big ?: xl ?: return null,
            heroUrl = big ?: xl ?: medium ?: return null,
            fullUrl = xl ?: big ?: medium ?: return null
        )
    }

    /**
     * Common tag separators are handled, while commas are deliberately not
     * treated as separators because they can be part of a legitimate artist name.
     */

    private suspend fun getSingleArtistBio(context: Context, artistName: String): ArtistBio? =
        withContext(Dispatchers.IO) {
            val name = artistName.trim().replace(Regex("\\s+"), " ")
            if (name.isBlank()) return@withContext null

            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val normalizedName = normalize(name)
            val cacheId = Base64.encodeToString(
                "$CACHE_VERSION:$normalizedName".toByteArray(Charsets.UTF_8),
                Base64.NO_WRAP or Base64.URL_SAFE
            )
            val key = "bio_$cacheId"

            prefs.getString(key, null)?.let { cached ->
                runCatching {
                    val json = JSONObject(cached)
                    if (System.currentTimeMillis() - json.optLong("cachedAt") < CACHE_TTL_MS) {
                        return@withContext ArtistBio(
                            pageTitle = json.getString("title"),
                            extract = json.getString("extract"),
                            pageUrl = json.getString("url"),
                            description = json.optString("description").takeIf(String::isNotBlank)
                        )
                    }
                }
            }

            runCatching {
                val candidates = searchCandidates(name)
                val selected = selectExactArtistCandidate(name, candidates)
                    ?: return@runCatching null
                val bio = fetchArtistPage(selected) ?: return@runCatching null

                prefs.edit().putString(
                    key,
                    JSONObject()
                        .put("title", bio.pageTitle)
                        .put("extract", bio.extract)
                        .put("url", bio.pageUrl)
                        .put("description", bio.description ?: "")
                        .put("cachedAt", System.currentTimeMillis())
                        .toString()
                ).apply()
                bio
            }.getOrNull()
        }

    private data class Candidate(
        val title: String,
        val snippet: String
    )

    private data class PageInfo(
        val title: String,
        val description: String,
        val extract: String,
        val categories: List<String>
    )

    /**
     * Search broadly for candidates, but never trust the search ranking alone.
     * A candidate is accepted later only if its title identifies the requested artist.
     */
    private fun searchCandidates(name: String): List<Candidate> {
        val queries = listOf(
            "\"$name\"",
            "$name band musician singer",
            "$name music"
        )
        val merged = LinkedHashMap<String, Candidate>()

        for (query in queries) {
            val endpoint = "https://en.wikipedia.org/w/api.php" +
                "?action=query&list=search&srnamespace=0&srlimit=10&srprop=snippet" +
                "&srsearch=${encode(query)}&format=json&formatversion=2"
            val response = getJson(endpoint)
            val results = response.optJSONObject("query")?.optJSONArray("search") ?: continue
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val title = item.optString("title").trim()
                if (title.isNotBlank() && !merged.containsKey(title)) {
                    merged[title] = Candidate(title, stripHtml(item.optString("snippet")))
                }
            }
        }
        return merged.values.toList()
    }

    private fun selectExactArtistCandidate(name: String, candidates: List<Candidate>): PageInfo? {
        val wanted = normalize(name)
        val pages = fetchPageInfo(candidates.map { it.title })

        val matching = pages.mapNotNull { page ->
            val titleBase = normalize(page.title.substringBeforeLast(" (").takeIf {
                page.title.endsWith(")") && page.title.contains(" (")
            } ?: page.title)

            // Reject loosely related titles: "Name album", "Name (song)", etc.
            if (titleBase != wanted) return@mapNotNull null

            val identityText = normalize(
                listOf(page.description, page.categories.joinToString(" "), page.extract.take(1800))
                    .joinToString(" ")
            )
            val hasStrongMusicIdentity = strongMusicTerms.any(identityText::contains)
            val hasMusicSignal = hasStrongMusicIdentity || musicTerms.any(identityText::contains)
            if (!hasMusicSignal) return@mapNotNull null

            // A page whose identity is primarily a non-artist entity is not a biography.
            val description = normalize(page.description)
            val clearlyNonArtist = nonArtistTerms.any { term ->
                description.startsWith(term) || description.contains("$term ")
            }
            if (clearlyNonArtist && !hasStrongMusicIdentity) return@mapNotNull null

            val titleIsExact = !page.title.contains(" (") && normalize(page.title) == wanted
            val score = (if (titleIsExact) 100 else 80) +
                (if (strongMusicTerms.any(description::contains)) 30 else 0) +
                (if (page.extract.length > 250) 5 else 0)
            score to page
        }

        return matching.maxByOrNull { it.first }?.second
    }

    private fun fetchPageInfo(titles: List<String>): List<PageInfo> {
        if (titles.isEmpty()) return emptyList()
        // Keep the request bounded and use one query for the candidate set.
        val endpoint = "https://en.wikipedia.org/w/api.php" +
            "?action=query&titles=${encode(titles.take(30).joinToString("|"))}" +
            "&prop=extracts|description|categories&exintro=1&explaintext=1" +
            "&cllimit=40&format=json&formatversion=2"
        val response = getJson(endpoint)
        val pages = response.optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
        return buildList {
            for (i in 0 until pages.length()) {
                val page = pages.optJSONObject(i) ?: continue
                if (page.has("missing")) continue
                val title = page.optString("title").trim()
                if (title.isBlank()) continue
                val categoriesArray: JSONArray? = page.optJSONArray("categories")
                val categories = buildList {
                    if (categoriesArray != null) {
                        for (j in 0 until categoriesArray.length()) {
                            val category = categoriesArray.optJSONObject(j)
                                ?.optString("title").orEmpty()
                            if (category.isNotBlank()) add(category.removePrefix("Category:"))
                        }
                    }
                }
                add(
                    PageInfo(
                        title = title,
                        description = page.optString("description"),
                        extract = page.optString("extract").trim().take(12_000),
                        categories = categories
                    )
                )
            }
        }
    }

    private fun fetchArtistPage(page: PageInfo): ArtistBio? {
        val extract = page.extract.takeIf { it.isNotBlank() } ?: return null
        val description = page.description.takeIf { it.isNotBlank() }
        val identityText = normalize("$description ${page.categories.joinToString(" ")} ${extract.take(1800)}")
        if (strongMusicTerms.none(identityText::contains) &&
            musicTerms.none(identityText::contains)
        ) return null

        val pageUrl = "https://en.wikipedia.org/wiki/" +
            encode(page.title.replace(' ', '_')).replace("+", "%20")
        return ArtistBio(
            pageTitle = page.title,
            extract = extract,
            pageUrl = pageUrl,
            description = description
        )
    }

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT)
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun stripHtml(raw: String): String =
        raw.replace(Regex("<[^>]*>"), " ")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&amp;", "&")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun getJson(url: String): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "AdnssonMusicPlayer/1.0 (Android music player)")
        }
        return try {
            if (connection.responseCode !in 200..299) {
                error("HTTP ${connection.responseCode} from ${URL(url).host}")
            }
            JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }
}
