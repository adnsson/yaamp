package adnsson.musicplayer.app

import adnsson.musicplayer.data.repository.AudioRepository
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.navigation.AppNavigator
import adnsson.musicplayer.player.PlayerController
import android.Manifest
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun rememberHasAudioPermission(prefs: SharedPreferences): State<Boolean> {
    val context = LocalContext.current
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val hasPermission = remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED)
    }

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission.value = it
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(prefs, Unit) {
        if (!hasPermission.value) {
            permissionLauncher.launch(permission)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    return hasPermission
}

@Composable
fun SessionEffects(
    repository: AudioRepository,
    player: PlayerController,
    nav: AppNavigator,
    allSongs: List<Song>,
    songsById: Map<Long, Song>,
    hasPermission: Boolean,
    externalAudioUri: Uri?,
    onConsumedExternalAudioUri: () -> Unit,
    openNowPlayingTrigger: Boolean,
    onConsumedOpenNowPlayingTrigger: () -> Unit
) {
    val context = LocalContext.current
    var openedFromExternalIntent by remember { mutableStateOf(externalAudioUri != null) }

    LaunchedEffect(allSongs, songsById) {
        if (allSongs.isNotEmpty() && songsById.isNotEmpty() && !openedFromExternalIntent) {
            player.restoreLastPlayedSession(songsById)
        }
    }

    LaunchedEffect(externalAudioUri, allSongs) {
        val uri = externalAudioUri ?: return@LaunchedEffect
        if (hasPermission && allSongs.isEmpty()) return@LaunchedEffect

        openedFromExternalIntent = true
        val externalSong = withContext(Dispatchers.IO) {
            val displayName = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && idx != -1) cursor.getString(idx) else null
            } ?: uri.lastPathSegment?.substringAfterLast('/')

            allSongs.find { it.uri == uri }
                ?: displayName?.let { name ->
                    allSongs.find { File(it.filePath).name.equals(name, ignoreCase = true) }
                }
                ?: repository.loadSongFromUri(uri, displayName)
        }

        if (externalSong != null) {
            player.playQueue(listOf(externalSong), 0)
            nav.openNowPlaying()
        }
        onConsumedExternalAudioUri()
    }

    LaunchedEffect(openNowPlayingTrigger) {
        if (openNowPlayingTrigger) {
            nav.openNowPlaying()
            onConsumedOpenNowPlayingTrigger()
        }
    }
}
