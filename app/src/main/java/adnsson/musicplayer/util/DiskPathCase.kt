package adnsson.musicplayer.util

import java.io.File

/**
 * Menyamakan huruf besar/kecil path dengan nama asli di disk. Penyimpanan Android tidak membedakan
 * huruf besar/kecil, sehingga MediaStore bisa mencatat "/music/..." untuk folder yang bernama "Music".
 * Buat instance baru tiap pemindaian, karena isi direktori di-cache.
 */
internal class DiskPathCase {
    private val directories = HashMap<String, String>()
    private val listings = HashMap<String, Array<String>>()

    fun resolve(path: String): String {
        val separator = path.lastIndexOf('/')
        if (separator <= 0) return path
        return resolveDirectory(path.substring(0, separator)) + path.substring(separator)
    }

    private fun resolveDirectory(directory: String): String = directories.getOrPut(directory) {
        val separator = directory.lastIndexOf('/')
        if (separator <= 0) return@getOrPut directory
        val parent = resolveDirectory(directory.substring(0, separator))
        val name = directory.substring(separator + 1)
        val siblings = listings.getOrPut(parent) { File(parent).list() ?: emptyArray() }
        val actual = if (name in siblings) name else siblings.firstOrNull { it.equals(name, ignoreCase = true) }
        "$parent/${actual ?: name}"
    }
}
