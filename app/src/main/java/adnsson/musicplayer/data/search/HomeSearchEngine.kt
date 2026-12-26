package adnsson.musicplayer.data.search

import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.ArtistGroup
import adnsson.musicplayer.model.FolderGroup
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.Song
import java.text.Normalizer

private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}]+")

private const val QUALITY_FIELD_PREFIX = 6
private const val QUALITY_WORD_PREFIX = 4
private const val QUALITY_CONTAINS = 1

// Field pertama (judul/nama) lebih penting dari field pendukung (artis, album, dst).
private const val WEIGHT_PRIMARY = 3
private const val WEIGHT_SECONDARY = 1

private const val BONUS_EXACT = 20
private const val BONUS_STARTS_WITH = 8

internal fun normalizeSearchText(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(DIACRITICS_REGEX, "")
        .lowercase()
        .replace(NON_ALNUM_REGEX, " ")
        .trim()

internal fun searchTokens(query: String): List<String> =
    normalizeSearchText(query).split(' ').filter { it.isNotEmpty() }.distinct()

private fun tokenQuality(field: String, token: String): Int = when {
    field.isEmpty() -> 0
    field.startsWith(token) -> QUALITY_FIELD_PREFIX
    field.contains(" $token") -> QUALITY_WORD_PREFIX
    field.contains(token) -> QUALITY_CONTAINS
    else -> 0
}

/**
 * Urutkan (dan opsional saring) list berdasarkan relevansi terhadap [query].
 *
 * - Query dipecah jadi token; SEMUA token harus cocok, tapi boleh di field berbeda
 *   (mis. "adele hello" cocok dengan judul "Hello" + artis "Adele").
 * - Cocok di awal field > awal kata > di tengah kata. Field pertama ([fields]) berbobot lebih besar.
 * - Judul persis sama / diawali query mendapat bonus.
 * - Urutan asli dipertahankan untuk skor yang sama (stable sort).
 * - [dropNonMatching] = false: item yang tidak cocok tidak dibuang, hanya diletakkan paling bawah.
 *   Dipakai saat list sudah difilter di tempat lain dengan aturan yang mungkin lebih luas.
 */
internal fun <T> List<T>.rankedBySearch(
    query: String,
    dropNonMatching: Boolean = true,
    fields: (T) -> List<String>
): List<T> {
    val tokens = searchTokens(query)
    if (tokens.isEmpty()) {
        // Query hanya simbol (mis. "&" atau "("): normalisasi menghasilkan teks kosong,
        // jadi pakai pencocokan substring mentah seperti perilaku lama.
        val raw = query.trim().lowercase()
        if (raw.isEmpty() || !dropNonMatching) return this
        return filter { item -> fields(item).any { it.lowercase().contains(raw) } }
    }
    val phrase = normalizeSearchText(query)

    val scored = ArrayList<Pair<T, Int>>(size)
    for (item in this) {
        val normalized = fields(item).map(::normalizeSearchText)
        var total = 0
        var matchedAll = true
        for (token in tokens) {
            var best = 0
            normalized.forEachIndexed { index, field ->
                val weight = if (index == 0) WEIGHT_PRIMARY else WEIGHT_SECONDARY
                best = maxOf(best, tokenQuality(field, token) * weight)
            }
            if (best == 0) {
                matchedAll = false
                break
            }
            total += best
        }
        if (matchedAll) {
            val primary = normalized.firstOrNull().orEmpty()
            if (primary == phrase) total += BONUS_EXACT
            else if (primary.startsWith(phrase)) total += BONUS_STARTS_WITH
            scored += item to total
        } else if (!dropNonMatching) {
            scored += item to 0
        }
    }
    return scored.sortedByDescending { it.second }.map { it.first }
}

internal fun List<Song>.searchSongs(query: String, dropNonMatching: Boolean = true): List<Song> =
    rankedBySearch(query, dropNonMatching) { listOf(it.title, it.artist, it.album) }

internal fun List<ArtistGroup>.searchArtists(query: String, dropNonMatching: Boolean = true): List<ArtistGroup> =
    rankedBySearch(query, dropNonMatching) { listOf(it.name) }

internal fun List<AlbumGroup>.searchAlbums(query: String, dropNonMatching: Boolean = true): List<AlbumGroup> =
    rankedBySearch(query, dropNonMatching) { listOf(it.title, it.artist) }

internal fun List<FolderGroup>.searchFolders(query: String, dropNonMatching: Boolean = true): List<FolderGroup> =
    rankedBySearch(query, dropNonMatching) { listOf(it.name, it.path) }

internal fun List<PlaylistEntity>.searchPlaylists(query: String, dropNonMatching: Boolean = true): List<PlaylistEntity> =
    rankedBySearch(query, dropNonMatching) { listOf(it.name) }
