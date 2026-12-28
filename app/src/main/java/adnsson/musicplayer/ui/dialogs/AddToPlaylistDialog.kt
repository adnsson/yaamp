package adnsson.musicplayer.ui.dialogs

import adnsson.musicplayer.ui.components.dialog.ConfirmAddToPlaylistStep
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.dialog.CreateNewPlaylistStep
import adnsson.musicplayer.ui.components.dialog.SelectPlaylistStep
import adnsson.musicplayer.ui.theme.Dimens
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistDialog(
    songs: List<Song>,
    playlists: List<PlaylistEntity>,
    allSongsMap: Map<Long, Song>,
    onSelectPlaylist: (Long) -> Unit,
    onCreatePlaylistAndAdd: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (songs.isEmpty()) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isCreatingNew by remember { mutableStateOf(false) }
    var pendingBack by remember { mutableStateOf(false) }
    var confirmPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = Dimens.Space28, topEnd = Dimens.Space28),
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                width = 36.dp,
                height = 4.dp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            )
        }
    ) {
        // Harus dibaca di dalam sheet: sheet punya window sendiri, sehingga inset keyboard,
        // fokus, dan keyboard controller dari window induk tidak berlaku di sini.
        val density = LocalDensity.current
        val focusManager = LocalFocusManager.current
        val keyboardController = LocalSoftwareKeyboardController.current
        val imeBottomPx by rememberUpdatedState(WindowInsets.ime.getBottom(density))

        fun navigateBackToList() {
            if (pendingBack) return
            focusManager.clearFocus()
            keyboardController?.hide()
            pendingBack = true
        }

        // Tunggu sampai tinggi keyboard benar-benar mencapai 0 sebelum konten berganti
        LaunchedEffect(pendingBack) {
            if (pendingBack) {
                if (imeBottomPx > 0) {
                    withTimeoutOrNull(600L) {
                        snapshotFlow { imeBottomPx }.first { it == 0 }
                    }
                }
                isCreatingNew = false
                pendingBack = false
            }
        }

        BackHandler(enabled = confirmPlaylist != null) {
            confirmPlaylist = null
        }

        BackHandler(enabled = isCreatingNew) {
            navigateBackToList()
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            AnimatedContent(
                targetState = isCreatingNew to confirmPlaylist,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(animationSpec = tween(140, easing = FastOutSlowInEasing)))
                        .using(
                            SizeTransform(clip = false) { _, _ ->
                                tween(durationMillis = 180, easing = FastOutSlowInEasing)
                            }
                        )
                },
                label = "AddToPlaylistStep"
            ) { (creating, target) ->
                if (target != null) {
                    ConfirmAddToPlaylistStep(
                        playlistName = target.name,
                        songCount = songs.size,
                        onBack = { confirmPlaylist = null },
                        onConfirm = {
                            onSelectPlaylist(target.id)
                            onDismiss()
                        }
                    )
                } else if (creating) {
                    CreateNewPlaylistStep(
                        playlists = playlists,
                        onBack = { navigateBackToList() },
                        onConfirm = { trimmedName ->
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onCreatePlaylistAndAdd(trimmedName)
                            onDismiss()
                        }
                    )
                } else {
                    SelectPlaylistStep(
                        songs = songs,
                        playlists = playlists,
                        allSongsMap = allSongsMap,
                        onClickNewPlaylist = { isCreatingNew = true },
                        onSelectPlaylist = { playlistId ->
                            confirmPlaylist = playlists.firstOrNull { it.id == playlistId }
                        },
                        onDismiss = onDismiss
                    )
                }
            }
        }
    }
}
