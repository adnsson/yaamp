package adnsson.musicplayer.ui.components.detail

import adnsson.musicplayer.R
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.detail.DetailInfoRow
import adnsson.musicplayer.ui.components.detail.DetailSectionCard
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.formatDuration
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SongDetailAudioFileSection(
    song: Song,
    specs: Triple<String, String, String>,
    bitrateLabel: String?,
    fileSizeText: String
) {
    val context = LocalContext.current
    val audioItems = buildList {
        add(Pair(stringResource(R.string.detail_label_sample_rate), specs.third))
        add(Pair(stringResource(R.string.detail_label_bit_depth), specs.second))
        if (bitrateLabel != null) {
            add(Pair(stringResource(R.string.detail_label_bitrate), bitrateLabel))
        }
        add(Pair(stringResource(R.string.detail_label_duration), formatDuration(song.durationMs)))
        if (song.mimeType.isNotBlank()) {
            add(Pair(stringResource(R.string.detail_label_mime), song.mimeType))
        }
    }

    DetailSectionCard(
        title = stringResource(R.string.detail_section_audio_file)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space8),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space8),
            modifier = Modifier.padding(bottom = Dimens.Space12)
        ) {
            InfoPillChip(text = specs.first.ifBlank { song.formatLabel })
            InfoPillChip(text = fileSizeText)
            if (bitrateLabel != null) {
                InfoPillChip(text = bitrateLabel)
            }
        }

        audioItems.forEachIndexed { idx, (label, value) ->
            DetailInfoRow(label = label, value = value)
            if (idx < audioItems.lastIndex) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
            }
        }

        if (song.filePath.isNotBlank()) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Dimens.Space12)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.detail_label_path),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(Dimens.Space2))
                    Text(
                        text = song.filePath,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                val clipLabel = stringResource(R.string.detail_path_clip_label)
                val copiedText = stringResource(R.string.detail_path_copied)
                IconButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText(clipLabel, song.filePath))
                        Toast.makeText(context, copiedText, Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(R.string.detail_copy_path),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoPillChip(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = Dimens.Space12, vertical = Dimens.Space6)
        )
    }
}
