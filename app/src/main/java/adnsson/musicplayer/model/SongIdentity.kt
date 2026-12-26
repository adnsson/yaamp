package adnsson.musicplayer.model

import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * Stable local identity for a track.
 *
 * MediaStore row IDs are database-local and can change after rescans. File paths (including
 * removable-volume UUID paths) and persisted document URIs are stable across MediaStore reindexing.
 * SHA-256 avoids the 32-bit hash collisions of String.hashCode(); the 63-bit projection has
 * negligible collision probability for a music library.
 */
fun stableSongId(filePath: String, uri: String = ""): Long {
    val identity = filePath.trim().ifBlank { uri.trim() }
        .replace('\\', '/')
        .takeIf { it.isNotBlank() }
        ?: uri.trim()
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(identity.toByteArray(Charsets.UTF_8))
    val value = ByteBuffer.wrap(digest, 0, 8).long and Long.MAX_VALUE
    return value.coerceAtLeast(1L)
}
