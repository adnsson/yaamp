package adnsson.musicplayer.state

import adnsson.musicplayer.data.storage.StorageKind
import adnsson.musicplayer.R
import adnsson.musicplayer.app.LibraryScrollStates
import adnsson.musicplayer.app.RootPagers
import adnsson.musicplayer.app.SongActions
import adnsson.musicplayer.data.playlist.PlaylistDao
import adnsson.musicplayer.data.repository.AudioRepository
import adnsson.musicplayer.model.ArtistGroup
import adnsson.musicplayer.model.HomePinnedFavoriteItem
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.navigation.AppNavigator
import adnsson.musicplayer.player.PlayerController
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Stable
class PlaylistFileActions(
    val importM3u: () -> Unit,
    val export: (List<PlaylistEntity>) -> Unit
)

private fun sanitizePlaylistFileName(name: String): String =
    name.replace(Regex("""[\\/:*?"<>|]"""), "_").trim().ifBlank { "Playlist" }

@Composable
fun rememberPlaylistFileActions(
    repository: AudioRepository,
    playlistDao: PlaylistDao,
    allSongs: List<Song>,
    songsById: Map<Long, Song>
): PlaylistFileActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestSongs by rememberUpdatedState(allSongs)
    val latestSongsById by rememberUpdatedState(songsById)
    var playlistsToExport by remember { mutableStateOf<List<PlaylistEntity>>(emptyList()) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val (name, ids) = withContext(Dispatchers.IO) {
                        repository.importPlaylistM3u(uri, latestSongs)
                    }
                    if (ids.isNotEmpty()) {
                        playlistDao.insertPlaylist(PlaylistEntity(name = name, trackIds = ids))
                    }
                    name to ids.size
                }.onSuccess { (name, count) ->
                    val message = if (count > 0) {
                        context.getString(R.string.playlist_imported, name, count)
                    } else {
                        context.getString(R.string.m3u_no_match)
                    }
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(
                        context,
                        context.getString(R.string.playlist_import_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    val singleExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri ->
        val target = playlistsToExport.singleOrNull()
        playlistsToExport = emptyList()
        if (uri != null && target != null) {
            scope.launch {
                runCatching {
                    val songs = target.trackIds.mapNotNull { latestSongsById[it] }
                    withContext(Dispatchers.IO) {
                        repository.exportPlaylistM3u8(uri, songs)
                    }
                }.onSuccess {
                    val name = target.name
                    val message = context.getString(R.string.playlist_exported, name)
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(
                        context,
                        context.getString(R.string.playlist_export_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    val multiExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        val targets = playlistsToExport
        playlistsToExport = emptyList()
        if (treeUri != null && targets.isNotEmpty()) {
            scope.launch {
                runCatching {
                    val songsSnapshot = latestSongsById
                    withContext(Dispatchers.IO) {
                        val resolver = context.contentResolver
                        val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
                        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                        val usedNames = HashSet<String>()
                        var exportedCount = 0

                        targets.forEach { playlist ->
                            val safeBase = sanitizePlaylistFileName(playlist.name)
                            var fileName = "$safeBase.m3u8"
                            var suffix = 1
                            while (!usedNames.add(fileName.lowercase(Locale.ROOT))) {
                                fileName = "$safeBase ($suffix).m3u8"
                                suffix++
                            }

                            val docUri = DocumentsContract.createDocument(
                                resolver,
                                parentUri,
                                "audio/x-mpegurl",
                                fileName
                            ) ?: return@forEach

                            val songs = playlist.trackIds.mapNotNull { songsSnapshot[it] }
                            repository.exportPlaylistM3u8(docUri, songs)
                            exportedCount++
                        }
                        exportedCount
                    }
                }.onSuccess { count ->
                    val message = context.getString(R.string.playlists_exported_success, count)
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(
                        context,
                        context.getString(R.string.playlist_export_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    return remember {
        PlaylistFileActions(
            importM3u = {
                importLauncher.launch(arrayOf("audio/x-mpegurl", "application/vnd.apple.mpegurl", "*/*"))
            },
            export = { chosen ->
                if (chosen.isEmpty()) return@PlaylistFileActions
                playlistsToExport = chosen
                if (chosen.size == 1) {
                    val safeName = sanitizePlaylistFileName(chosen.first().name)
                    singleExportLauncher.launch("$safeName.m3u8")
                } else {
                    multiExportLauncher.launch(null)
                }
            }
        )
    }
}

@Stable
class AppController(
    val repository: AudioRepository,
    val playlistDao: PlaylistDao,
    val player: PlayerController,
    val settings: AppSettings,
    val nav: AppNavigator,
    val pagers: RootPagers,
    val scrollStates: LibraryScrollStates,
    val sorting: LibrarySorting,
    val actions: SongActions,
    val files: PlaylistFileActions,
    val scope: CoroutineScope,
    val searchFocusRequester: FocusRequester,
    val library: MusicLibrary,
    val scanNow: () -> Unit,
    val isScanning: () -> Boolean
)

@Immutable
class AppData(
    val allSongs: List<Song>,
    val songsById: Map<Long, Song>,
    val playlists: List<PlaylistEntity>,
    val lists: LibraryLists,
    /** Isi tab Library, sudah disaring sesuai penyimpanan pilihan. */
    val libraryLists: LibraryLists,
    val storageKinds: List<StorageKind>,
    val storageFilter: StorageKind?,
    val search: SearchResults,
    val stats: PlayStats,
    val home: HomeData,
    val pinnedAndFavoriteItems: List<HomePinnedFavoriteItem>,
    val playlistProgress: Map<Long, Pair<Int, Long>>,
    val playback: PlaybackSnapshot,
    val hasMiniPlayer: Boolean
) {
    val currentSong: Song? get() = playback.currentSong
    val isPlaying: Boolean get() = playback.isPlaying
}

fun artistGroupByName(allSongs: List<Song>, name: String): ArtistGroup? =
    allSongs.filter { song -> song.artistNames.any { it.equals(name, ignoreCase = true) } }
        .takeIf { it.isNotEmpty() }
        ?.let { buildArtistGroup(name.trim(), it.distinctBy { song -> song.id }) }
