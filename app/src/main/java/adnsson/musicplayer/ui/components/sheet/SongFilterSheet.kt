package adnsson.musicplayer.ui.components.sheet

import adnsson.musicplayer.R
import adnsson.musicplayer.data.audio.AudioQualityIndex
import adnsson.musicplayer.data.audio.AudioQualityTier
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.model.SongFilter
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SongFilterSheet(
    songs: List<Song>,
    applied: SongFilter,
    onApply: (SongFilter) -> Unit,
    onDismiss: () -> Unit
) {
    // Pilihan baru berlaku setelah tombol Terapkan ditekan.
    var draft by remember { mutableStateOf(applied) }
    val qualities = remember(songs, AudioQualityIndex.refined) {
        val present = songs.mapNotNullTo(HashSet()) { AudioQualityIndex.tierFor(it) }
        AudioQualityTier.entries.filter { it == AudioQualityTier.DSD || it in present || it in applied.qualities }
    }
    val formats = remember(songs) {
        (songs.map(SongFilter::formatOf) + applied.formats + "DSF")
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                width = 36.dp,
                height = 4.dp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Dimens.Space20)
                .padding(bottom = Dimens.Space24)
        ) {
            Text(
                text = stringResource(R.string.filter_action),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(Dimens.Space4)
            )

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                FilterChipSection(
                    title = stringResource(R.string.filter_quality),
                    options = qualities,
                    label = { it.label },
                    selected = draft.qualities,
                    onChange = { draft = draft.copy(qualities = it) }
                )
                FilterChipSection(
                    title = stringResource(R.string.filter_format),
                    options = formats,
                    label = { it },
                    selected = draft.formats,
                    onChange = { draft = draft.copy(formats = it) }
                )
            }

            Spacer(modifier = Modifier.height(Dimens.Space20))

            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space10)) {
                OutlinedButton(
                    onClick = { onApply(SongFilter()) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.filter_clear))
                }
                Button(
                    onClick = { onApply(draft) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.filter_apply))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun <T> FilterChipSection(
    title: String,
    options: List<T>,
    label: (T) -> String,
    selected: Set<T>,
    onChange: (Set<T>) -> Unit
) {
    if (options.isEmpty()) return
    Spacer(modifier = Modifier.height(Dimens.Space14))
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.Space8)) {
        options.forEach { option ->
            val isSelected = option in selected
            FilterChip(
                selected = isSelected,
                onClick = { onChange(if (isSelected) selected - option else selected + option) },
                label = { Text(label(option)) },
                border = null,
                shape = RoundedCornerShape(Dimens.Space10),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                ),
                leadingIcon = if (isSelected) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize)
                        )
                    }
                } else {
                    null
                }
            )
        }
    }
}
