package adnsson.musicplayer.ui.components.settings

import adnsson.musicplayer.R
import adnsson.musicplayer.data.update.AppUpdater
import adnsson.musicplayer.ui.components.feedback.ExpressiveLoadingIndicator
import adnsson.musicplayer.ui.components.player.WavyProgressBar
import adnsson.musicplayer.ui.theme.Dimens
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

internal const val hasOnlineServices = true

private sealed interface UpdateState {
    data object Checking : UpdateState
    data object Latest : UpdateState
    data class Available(val update: AppUpdater.Update) : UpdateState
    data class NeedsPermission(val update: AppUpdater.Update) : UpdateState
    data class Downloading(val update: AppUpdater.Update) : UpdateState
    data object Confirm : UpdateState

    /** [update] null berarti pengecekan yang gagal, bukan unduhan. */
    data class Failed(val update: AppUpdater.Update?) : UpdateState
}

@Composable
internal fun UpdaterIconButton(modifier: Modifier = Modifier) {
    var showSheet by remember { mutableStateOf(false) }

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondary,
        contentColor = MaterialTheme.colorScheme.onSecondary,
        modifier = modifier
            .clip(CircleShape)
            .clickable { showSheet = true }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space6),
            modifier = Modifier.padding(horizontal = Dimens.Space12)
        ) {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(R.string.update_check),
                style = MaterialTheme.typography.labelLarge.copy(
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                maxLines = 1
            )
        }
    }

    if (showSheet) UpdaterSheet(onDismiss = { showSheet = false })
}

/** Menutup sheet membatalkan pengecekan atau unduhan yang sedang berjalan. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpdaterSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<UpdateState>(UpdateState.Checking) }
    var progress by remember { mutableFloatStateOf(0f) }

    suspend fun check() {
        state = UpdateState.Checking
        state = try {
            AppUpdater.check(context)?.let { UpdateState.Available(it) } ?: UpdateState.Latest
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            UpdateState.Failed(null)
        }
    }

    fun download(update: AppUpdater.Update) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            state = UpdateState.NeedsPermission(update)
            openInstallPermission(context)
            return
        }
        progress = 0f
        state = UpdateState.Downloading(update)
        scope.launch {
            state = try {
                AppUpdater.install(context, update) { progress = it }
                UpdateState.Confirm
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateState.Failed(update)
            }
        }
    }

    LaunchedEffect(Unit) { check() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.Space16),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
        ) {
            val current = state
            // Ukuran unduhan yang tidak diketahui dikirim sebagai nilai negatif.
            if (current == UpdateState.Checking || (current is UpdateState.Downloading && progress < 0f)) {
                ExpressiveLoadingIndicator(size = 56.dp)
            }

            Text(
                text = when (current) {
                    UpdateState.Checking -> stringResource(R.string.update_checking)
                    UpdateState.Latest -> stringResource(R.string.update_latest)
                    is UpdateState.Available ->
                        stringResource(R.string.update_available_format, current.update.version)
                    is UpdateState.NeedsPermission -> stringResource(R.string.update_allow_install)
                    is UpdateState.Downloading -> stringResource(R.string.update_downloading)
                    UpdateState.Confirm -> stringResource(R.string.update_confirm)
                    is UpdateState.Failed -> stringResource(R.string.update_failed)
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )

            val update = when (current) {
                is UpdateState.Available -> current.update
                is UpdateState.NeedsPermission -> current.update
                is UpdateState.Downloading -> current.update
                is UpdateState.Failed -> current.update
                else -> null
            }
            if (update != null && update.changelog.isNotEmpty()) {
                Changelog(update.changelog)
            }

            if (current is UpdateState.Downloading && progress >= 0f) {
                WavyProgressBar(progress = progress, isPlaying = true, onSeek = {}, seekable = false)
                Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
            }

            val action: Pair<Int, () -> Unit>? = when (current) {
                is UpdateState.Available ->
                    R.string.update_download_install to { download(current.update) }
                is UpdateState.NeedsPermission ->
                    R.string.update_download_install to { download(current.update) }
                is UpdateState.Failed -> R.string.update_retry to {
                    val failed = current.update
                    if (failed == null) scope.launch { check() } else download(failed)
                    Unit
                }
                else -> null
            }
            if (action != null) {
                Button(onClick = action.second, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(action.first))
                }
            }
        }
    }
}

@Composable
private fun Changelog(text: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(Dimens.Space8),
            modifier = Modifier
                .heightIn(max = 280.dp)
                .verticalScroll(rememberScrollState())
                .padding(Dimens.Space16)
        ) {
            Text(
                text = stringResource(R.string.update_changelog),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun openInstallPermission(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
    )
}
