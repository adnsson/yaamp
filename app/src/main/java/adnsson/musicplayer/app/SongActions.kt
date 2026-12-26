package adnsson.musicplayer.app

import adnsson.musicplayer.R
import adnsson.musicplayer.data.playlist.PlaylistDao
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.navigation.AppNavigator
import adnsson.musicplayer.player.PlayerController
import adnsson.musicplayer.state.MusicLibrary
import adnsson.musicplayer.util.showToast
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Stable
class SongActions(
    private val context: Context,
    private val player: PlayerController,
    private val nav: AppNavigator,
    private val scope: CoroutineScope,
    private val playlistDao: PlaylistDao,
    private val playlists: () -> List<PlaylistEntity>,
    val deleteSongsFromDevice: (List<Song>) -> Unit,
    val onTagsSaved: (List<Song>) -> Unit = {}
) {
    fun play(list: List<Song>, index: Int = 0) {
        nav.isMiniPlayerDismissed = false
        player.playQueue(list, index)
        nav.showNowPlaying = true
    }

    fun playSafely(list: List<Song>, index: Int) {
        if (list.isNotEmpty()) play(list, index.coerceIn(0, list.lastIndex))
    }

    fun shuffle(list: List<Song>) {
        nav.isMiniPlayerDismissed = false
        player.playQueue(list, shuffle = true)
        nav.showNowPlaying = true
    }

    fun playNext(list: List<Song>) {
        if (list.isEmpty()) return
        player.playNext(list)
        context.showToast(R.string.toast_playing_next)
    }

    fun addToQueue(list: List<Song>) {
        if (list.isEmpty()) return
        player.addToQueue(list)
        context.showToast(R.string.toast_added_to_queue)
    }

    fun addToPlaylist(playlistId: Long, list: List<Song>) {
        if (list.isEmpty()) return
        scope.launch {
            val target = playlists().find { it.id == playlistId } ?: return@launch
            val merged = (target.trackIds + list.map { it.id }).distinct()
            playlistDao.updatePlaylist(target.copy(trackIds = merged))
            context.showToast(context.getString(R.string.toast_added_to_playlist, target.name))
        }
    }

    fun createPlaylistAndAdd(name: String, list: List<Song>) {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || list.isEmpty()) return
        scope.launch {
            val songIds = list.map { it.id }.distinct()
            playlistDao.insertPlaylist(
                PlaylistEntity(
                    name = cleanName,
                    trackIds = songIds
                )
            )
            context.showToast(context.getString(R.string.toast_added_to_playlist, cleanName))
        }
    }
}

@Composable
fun rememberSongActions(
    player: PlayerController,
    nav: AppNavigator,
    playlistDao: PlaylistDao,
    playlists: State<List<PlaylistEntity>>,
    library: MusicLibrary
): SongActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingDeleteCount by remember { mutableIntStateOf(0) }
    var directDeleteCount by remember { mutableIntStateOf(0) }

    fun finishDelete(deletedCount: Int) {
        scope.launch {
            library.reload()
            nav.closeLibraryDetails()
            if (deletedCount > 0) {
                context.showToast(context.getString(R.string.toast_songs_deleted, deletedCount))
            }
        }
    }

    val deleteRequestLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val mediaCount = if (result.resultCode == Activity.RESULT_OK) pendingDeleteCount else 0
        val total = mediaCount + directDeleteCount
        if (total > 0) finishDelete(total)
        pendingDeleteCount = 0
        directDeleteCount = 0
    }

    return remember(context, player, nav, playlistDao, library) {
        SongActions(
            context = context,
            player = player,
            nav = nav,
            scope = scope,
            playlistDao = playlistDao,
            playlists = { playlists.value },
            onTagsSaved = { edited -> scope.launch { library.onTagsSaved(edited) } },
            deleteSongsFromDevice = { songsToDelete ->
                if (songsToDelete.isNotEmpty()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val (media, others) = songsToDelete.partition { it.uri.isMediaItem() }
                        if (others.isNotEmpty() && !Environment.isExternalStorageManager()) {
                            context.showToast(R.string.toast_need_all_files_access)
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        } else {
                            scope.launch {
                                val removed = withContext(Dispatchers.IO) {
                                    others.map { it.filePath }.filter { File(it).delete() }
                                }
                                if (removed.isNotEmpty()) {
                                    MediaScannerConnection.scanFile(context, removed.toTypedArray(), null, null)
                                }
                                directDeleteCount = removed.size
                                if (media.isEmpty()) {
                                    finishDelete(removed.size)
                                    directDeleteCount = 0
                                } else {
                                    pendingDeleteCount = media.size
                                    val pendingIntent = MediaStore.createDeleteRequest(
                                        context.contentResolver,
                                        media.map { it.uri }
                                    )
                                    deleteRequestLauncher.launch(
                                        IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                                    )
                                }
                            }
                        }
                    } else {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                songsToDelete.forEach { song ->
                                    try {
                                        context.contentResolver.delete(song.uri, null, null)
                                        File(song.filePath).delete()
                                    } catch (e: Exception) {
                                        android.util.Log.w("MusicPlayer.SongActions", "Handled exception", e)
                                    }
                                }
                            }
                            library.reload()
                            nav.closeLibraryDetails()
                            context.showToast(context.getString(R.string.toast_songs_deleted, songsToDelete.size))
                        }
                    }
                }
            }
        )
    }
}

/** True untuk URI item audio MediaStore: content://media/<volume>/audio/media/<id>. */
private fun Uri.isMediaItem(): Boolean =
    authority == MediaStore.AUTHORITY &&
        pathSegments.size == 4 &&
        pathSegments[1] == "audio" &&
        pathSegments[2] == "media" &&
        pathSegments[3].toLongOrNull() != null
