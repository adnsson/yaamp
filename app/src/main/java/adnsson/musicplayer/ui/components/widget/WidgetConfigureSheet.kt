package adnsson.musicplayer.ui.components.widget

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.widget.WidgetThemeStyle
import adnsson.musicplayer.widget.defaultArtworkComposePalette
import adnsson.musicplayer.widget.extractArtworkComposePalette
import adnsson.musicplayer.widget.systemComposePalette
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WidgetConfigureBottomSheet(
    songTitle: String,
    songArtist: String,
    artUriString: String?,
    isPlaying: Boolean,
    initialStyle: WidgetThemeStyle,
    initialShowArtist: Boolean,
    onDismiss: () -> Unit,
    onSave: (WidgetThemeStyle, Boolean) -> Unit
) {
    val context = LocalContext.current
    val systemStyleLabel = stringResource(R.string.widget_style_system)

    var selectedStyle by remember { mutableStateOf(initialStyle) }
    var showArtistName by remember { mutableStateOf(initialShowArtist) }

    val artBitmap by produceState<Bitmap?>(initialValue = null, artUriString) {
        value = withContext(Dispatchers.IO) {
            artUriString?.let { uriStr ->
                try {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    context.contentResolver.openInputStream(Uri.parse(uriStr))?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    }
                } catch (e: Exception) {
                    android.util.Log.w("MusicPlayer.MusicWidgetConfigureActivity", "Handled exception", e)
                    null
                }
            }
        }
    }

    val artworkColors by produceState(
        initialValue = defaultArtworkComposePalette(),
        artBitmap
    ) {
        value = withContext(Dispatchers.Default) {
            val bmp = artBitmap ?: return@withContext defaultArtworkComposePalette()
            extractArtworkComposePalette(bmp)
        }
    }

    val systemPalette = systemComposePalette(MaterialTheme.colorScheme, isSystemInDarkTheme())
    val activePalette = when (selectedStyle) {
        WidgetThemeStyle.ARTWORK -> artworkColors
        WidgetThemeStyle.SYSTEM -> systemPalette
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = Dimens.Space28, topEnd = Dimens.Space28),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Dimens.Space24)
                .padding(bottom = Dimens.Space24)
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(Dimens.Space6))

            Text(
                text = stringResource(R.string.widget_config_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(Dimens.Space20))

            WidgetLivePreviewCard(
                title = songTitle,
                artist = songArtist,
                artBitmap = artBitmap,
                isPlaying = isPlaying,
                showArtist = showArtistName,
                palette = activePalette
            )

            Spacer(modifier = Modifier.height(Dimens.Space24))

            Text(
                text = stringResource(R.string.widget_style_label),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(Dimens.Space12))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.Space12)
            ) {
                ArtworkStyleOptionItem(
                    label = stringResource(R.string.widget_style_artwork),
                    selected = selectedStyle == WidgetThemeStyle.ARTWORK,
                    previewPalette = artworkColors,
                    onClick = { selectedStyle = WidgetThemeStyle.ARTWORK },
                    modifier = Modifier.weight(1f)
                )
                SystemStyleOptionItem(
                    label = systemStyleLabel,
                    selected = selectedStyle == WidgetThemeStyle.SYSTEM,
                    onClick = { selectedStyle = WidgetThemeStyle.SYSTEM },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(Dimens.Space20))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Dimens.Space12))
                    .clickable { showArtistName = !showArtistName }
                    .padding(vertical = Dimens.Space8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.widget_show_artist),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Switch(
                    checked = showArtistName,
                    onCheckedChange = { showArtistName = it }
                )
            }

            Spacer(modifier = Modifier.height(Dimens.Space20))

            Button(
                onClick = { onSave(selectedStyle, showArtistName) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = CircleShape
            ) {
                Text(
                    text = stringResource(R.string.widget_save),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
