package adnsson.musicplayer.util

import java.util.Locale

private val protectedArtists = setOf(
    "of mice & men",
    "of mice and men",
    "tyler, the creator",
    "earth, wind & fire",
    "earth, wind and fire",
    "crosby, stills & nash",
    "crosby, stills, nash & young",
    "blood, sweat & tears",
    "peter, paul and mary",
    "emerson, lake & palmer",
    "beck, bogert & appice",
    "keith, emerson, lake & palmer",
    "achille, luigi",
    "simon & garfunkel",
    "hall & oates",
    "daryl hall & john oates",
    "florence + the machine",
    "nick cave & the bad seeds",
    "bob marley & the wailers",
    "tom petty and the heartbreakers",
    "huey lewis and the news",
    "kc and the sunshine band",
    "brooks & dunn",
    "tears for fears",
    "alt-j",
    "mgmt",
    "sleeping with sirens"
)

/**
 * Memecah tag multi-artis (misalnya "A, B, C", "A & B", "A feat. B", "A; B") menjadi nama-nama
 * artis individual, sambil melindungi nama tunggal/band yang memang memakai "&" atau koma.
 */
fun splitArtistNames(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    val trimmedRaw = raw.trim().trim('\'', '"')
    val lowerTrimmed = trimmedRaw.lowercase(Locale.ROOT)
    if (lowerTrimmed in protectedArtists) {
        return listOf(trimmedRaw)
    }

    // Jika ada pemisah eksplisit (feat., ft., ;, |, koma, x, /), pecah dulu lalu cek tiap bagian
    val explicitSeparators = Regex(
        "(?i)\\s*(?:,|;|\\||\\s+feat\\.?\\s+|\\s+featuring\\s+|\\s+ft\\.?\\s+|\\s+with\\s+|\\s+x\\s+|\\s+/\\s+)\\s*"
    )
    val stage1 = raw.split(explicitSeparators)
        .map { it.trim().trim('\'', '"') }
        .filter { it.isNotBlank() }

    val ampSeparator = Regex("\\s+&\\s+")
    val parts = buildList {
        for (part in stage1) {
            val lowerPart = part.lowercase(Locale.ROOT)
            if (lowerPart in protectedArtists) {
                add(part)
            } else if (ampSeparator.containsMatchIn(part)) {
                val ampParts = part.split(ampSeparator)
                    .map { it.trim().trim('\'', '"') }
                    .filter { it.isNotBlank() }
                val mergedAmp = ampParts.joinToString(" & ").lowercase(Locale.ROOT)
                if (mergedAmp in protectedArtists) {
                    add(part)
                } else {
                    addAll(ampParts)
                }
            } else {
                add(part)
            }
        }
    }

    if (parts.size <= 1) return parts

    val mergedComma = parts.joinToString(", ").lowercase(Locale.ROOT)
    if (mergedComma in protectedArtists) {
        return listOf(trimmedRaw)
    }

    return parts
        .distinctBy { normalizeArtistKey(it) }
        .take(8)
}

fun normalizeArtistKey(value: String): String =
    value.lowercase(Locale.ROOT)
        .replace(Regex("\\([^)]*\\)"), " ")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")
