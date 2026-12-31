package adnsson.musicplayer.ui.components.library

import adnsson.musicplayer.data.storage.StorageKind
import adnsson.musicplayer.data.storage.StorageRoot
import adnsson.musicplayer.data.storage.isInStorage
import adnsson.musicplayer.data.audio.startsWith
import adnsson.musicplayer.model.FolderGroup
import adnsson.musicplayer.model.FolderSortOption
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.library.ExplorerDirectoryContent
import adnsson.musicplayer.util.NaturalTitleComparator
import androidx.compose.foundation.layout.size

internal fun ExplorerDirectoryContent.filterByKeyword(rawQuery: String): ExplorerDirectoryContent {
    val q = rawQuery.trim()
    if (q.isEmpty()) return this
    val matchedFolders = subFolders.filter { folder ->
        folder.name.contains(q, ignoreCase = true)
    }
    val matchedSongs = directSongs.filter { song ->
        song.title.contains(q, ignoreCase = true) ||
            song.artist.contains(q, ignoreCase = true) ||
            song.album.contains(q, ignoreCase = true)
    }
    return copy(
        subFolders = matchedFolders,
        directSongs = matchedSongs,
        allRecursiveSongs = (matchedFolders.flatMap { it.songs } + matchedSongs).distinctBy { it.id }
    )
}

internal fun buildDirectoryContent(
    musicFolders: List<FolderGroup>,
    targetPath: String,
    sortOption: FolderSortOption,
    isSortAscending: Boolean
): ExplorerDirectoryContent {
    val prefix = "$targetPath/"
    val subFolderSongsMap = LinkedHashMap<String, MutableList<Song>>()
    val subFolderHasNestedDirs = HashSet<String>()
    val subFolderHasDirectSongs = HashSet<String>()
    val directSongsRaw = mutableListOf<Song>()

    musicFolders.forEach { folder ->
        val folderPath = folder.path
        if (folderPath.equals(targetPath, ignoreCase = true)) {
            directSongsRaw.addAll(folder.songs)
        } else if (folderPath.startsWith(prefix, ignoreCase = true)) {
            val relative = folderPath.removePrefix(prefix)
            val immediateChildName = relative.substringBefore('/')
            if (immediateChildName.isNotEmpty()) {
                val childPath = "$targetPath/$immediateChildName"
                subFolderSongsMap.getOrPut(childPath) { mutableListOf() }.addAll(folder.songs)
                if (relative.contains('/')) {
                    subFolderHasNestedDirs.add(childPath)
                } else if (folder.songs.isNotEmpty()) {
                    subFolderHasDirectSongs.add(childPath)
                }
            }
        }
    }

    val leafPaths = HashSet<String>()
    val mappedSubFolders = subFolderSongsMap.map { (path, songs) ->
        val distinctSongs = songs.distinctBy { it.id }
        val isLeafSongOnlyFolder = path !in subFolderHasNestedDirs &&
            (path in subFolderHasDirectSongs || distinctSongs.isNotEmpty())
        if (isLeafSongOnlyFolder) {
            leafPaths.add(path)
        }
        FolderGroup(
            path = path,
            name = path.substringAfterLast('/'),
            songCount = distinctSongs.size,
            coverUri = if (isLeafSongOnlyFolder) {
                distinctSongs.firstOrNull()?.albumArtUri
            } else {
                null
            },
            songs = distinctSongs
        )
    }

    val sortedSubFolders = when (sortOption) {
        FolderSortOption.NAME -> if (isSortAscending) {
            mappedSubFolders.sortedWith { a, b -> NaturalTitleComparator.compare(a.name, b.name) }
        } else {
            mappedSubFolders.sortedWith { a, b -> NaturalTitleComparator.compare(b.name, a.name) }
        }
        FolderSortOption.SONG_COUNT -> if (isSortAscending) {
            mappedSubFolders.sortedBy { it.songCount }
        } else {
            mappedSubFolders.sortedByDescending { it.songCount }
        }
        FolderSortOption.DATE_ADDED -> if (isSortAscending) {
            mappedSubFolders.sortedBy { group -> group.songs.maxOfOrNull { it.dateAddedSeconds } ?: 0L }
        } else {
            mappedSubFolders.sortedByDescending { group -> group.songs.maxOfOrNull { it.dateAddedSeconds } ?: 0L }
        }
    }

    val distinctDirectSongs = directSongsRaw.distinctBy { it.id }
    val sortedDirectSongs = when (sortOption) {
        FolderSortOption.DATE_ADDED -> if (isSortAscending) {
            distinctDirectSongs.sortedBy { it.dateAddedSeconds }
        } else {
            distinctDirectSongs.sortedByDescending { it.dateAddedSeconds }
        }
        else -> if (isSortAscending) {
            distinctDirectSongs.sortedWith { a, b -> NaturalTitleComparator.compare(a.title, b.title) }
        } else {
            distinctDirectSongs.sortedWith { a, b -> NaturalTitleComparator.compare(b.title, a.title) }
        }
    }

    return ExplorerDirectoryContent(
        subFolders = sortedSubFolders,
        leafFolderPaths = leafPaths,
        directSongs = sortedDirectSongs,
        allRecursiveSongs = (sortedSubFolders.flatMap { it.songs } + sortedDirectSongs).distinctBy { it.id }
    )
}

/** Isi root: satu baris per penyimpanan, urutannya tetap. */
internal fun buildStorageContent(
    folders: List<FolderGroup>,
    volumes: List<StorageRoot>,
    labels: Map<String, String>
): ExplorerDirectoryContent {
    val rows = volumes.map { volume ->
        val songs = folders.filter { it.path.isInStorage(volume.path) }
            .flatMap { it.songs }
            .distinctBy { it.id }
        FolderGroup(
            path = volume.path,
            name = labels[volume.path].orEmpty(),
            songCount = songs.size,
            coverUri = null,
            songs = songs
        )
    }
    return ExplorerDirectoryContent(
        subFolders = rows,
        leafFolderPaths = emptySet(),
        directSongs = emptyList(),
        allRecursiveSongs = rows.flatMap { it.songs }.distinctBy { it.id },
        storageKinds = volumes.associate { it.path to it.kind }
    )
}
