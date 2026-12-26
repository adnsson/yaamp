package adnsson.musicplayer.ui.components.tag

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListScope
import adnsson.musicplayer.R
import adnsson.musicplayer.data.audio.TagKeys
import adnsson.musicplayer.data.metadata.EditableMetadata
import adnsson.musicplayer.ui.components.buttons.ExpandTogglePill
import adnsson.musicplayer.ui.components.tag.AddCustomTagCard
import adnsson.musicplayer.ui.components.tag.CoverCandidatesRow
import adnsson.musicplayer.ui.components.tag.MainTagSection
import adnsson.musicplayer.ui.components.tag.MatchList
import adnsson.musicplayer.ui.components.tag.NoteCard
import adnsson.musicplayer.ui.components.tag.OnlineMatchSection
import adnsson.musicplayer.ui.components.tag.RenameAfterSaveCard
import adnsson.musicplayer.ui.components.tag.SectionCard
import adnsson.musicplayer.ui.components.tag.TagFieldState
import adnsson.musicplayer.ui.components.tag.TagTextField
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.openAllFilesAccessSettings
import android.os.Environment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/**
 * Isi editor tag: pencocokan online, ganti nama file, edit manual, dan kandidat cover. Setiap bagian dan
 * setiap tag lanjutan adalah item LazyColumn sendiri, jadi yang di luar layar tidak dikompos dan digambar.
 */
internal fun LazyListScope.tagEditorItems(
    containerColor: Color,
    bestMatch: EditableMetadata?,
    matches: List<EditableMetadata>,
    activeMatchIndex: Int,
    matchLoading: Boolean,
    matchExpanded: Boolean,
    matchApplied: Boolean,
    onToggleMatchExpanded: () -> Unit,
    onApplyMatch: (EditableMetadata) -> Unit,
    onSelectMatch: (Int, EditableMetadata) -> Unit,
    onRefetch: () -> Unit,
    fallbackArtwork: Any,
    renameAfterSave: Boolean,
    onRenameAfterSaveChange: (Boolean) -> Unit,
    renamePattern: Int,
    onRenamePatternChange: (Int) -> Unit,
    loading: Boolean,
    saving: Boolean,
    writable: Boolean,
    isBatch: Boolean,
    container: String,
    changedCount: Int,
    manualEdit: Boolean,
    onToggleManualEdit: () -> Unit,
    showAdvanced: Boolean,
    onToggleAdvanced: () -> Unit,
    mainFields: Map<String, TagFieldState>,
    extraFields: SnapshotStateList<TagFieldState>,
    lyricsScanning: Boolean,
    onSearchLyrics: () -> Unit,
    coverCandidates: List<String>,
    selectedCoverId: String?,
    onSelectCover: (String) -> Unit
) {
    formItem("match", containerColor, top = Dimens.Space20, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        OnlineMatchSection(
            match = bestMatch,
            loading = matchLoading,
            expanded = matchExpanded,
            onToggleExpanded = onToggleMatchExpanded,
            applied = matchApplied,
            canApply = !loading && !saving && bestMatch != null,
            onApply = onApplyMatch,
            onRetry = onRefetch,
            fallbackArtwork = fallbackArtwork
        )
    }
    formItem("rename", containerColor) {
        RenameAfterSaveCard(
            enabled = renameAfterSave,
            onEnabledChange = onRenameAfterSaveChange,
            pattern = renamePattern,
            onPatternChange = onRenamePatternChange,
            busy = saving
        )
    }
    formItem("manual_toggle", containerColor) {
        ExpandTogglePill(
            text = stringResource(
                if (manualEdit) R.string.tag_manual_edit_hide else R.string.tag_manual_edit
            ),
            icon = Icons.Rounded.Edit,
            badgeCount = changedCount,
            onClick = onToggleManualEdit
        )
    }
    if (manualEdit) {
        if (!loading) {
            formItem("note", containerColor) {
                val context = LocalContext.current
                val hasAllFilesAccess = Environment.isExternalStorageManager()
                if (writable && !hasAllFilesAccess) {
                    NoteCard(
                        text = stringResource(R.string.tag_note_no_access),
                        highlight = true,
                        onClick = { openAllFilesAccessSettings(context) }
                    )
                } else {
                    NoteCard(
                        text = if (writable) {
                            stringResource(R.string.tag_note_writable, container)
                        } else {
                            stringResource(R.string.tag_note_basic_only, container)
                        },
                        highlight = !writable
                    )
                }
            }
        }
        formItem("main_tags", containerColor) {
            MainTagSection(mainFields = mainFields, isBatch = isBatch)
        }
        formItem("advanced_toggle", containerColor) {
            ExpandTogglePill(
                text = stringResource(
                    if (showAdvanced) R.string.tag_advanced_hide else R.string.tag_advanced_show
                ),
                icon = Icons.Rounded.Tune,
                badgeCount = extraFields.count { it.dirty && !it.readOnly },
                onClick = onToggleAdvanced
            )
        }
        if (showAdvanced) {
            // Kartu "tag lanjutan" dipecah: kepala, satu item per tag, lalu penutup.
            item(key = "extra_header", contentType = "extra_header") {
                ExtraCardPart(containerColor, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), PaddingValues(16.dp, 16.dp, 16.dp, 6.dp), Dimens.Space16) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(
                                R.string.tag_section_extra,
                                extraFields.count { it.original.isNotBlank() || it.dirty }
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = stringResource(
                            if (isBatch) R.string.tag_advanced_batch_hint else R.string.tag_advanced_hint
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (extraFields.isEmpty()) {
                        Text(
                            text = stringResource(
                                if (loading) R.string.tag_extra_reading else R.string.tag_extra_empty
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            items(extraFields, key = { "extra_${it.key}" }, contentType = { "extra_field" }) { f ->
                ExtraCardPart(containerColor, RectangleShape, PaddingValues(16.dp, 6.dp), 0.dp) {
                    TagTextField(
                        state = f,
                        label = tagLabel(f.key),
                        multiline = TagKeys.isMultiline(f.key)
                    )
                    if (f.key == TagKeys.LYRICS && !f.readOnly && !isBatch) {
                        FilledTonalButton(
                            onClick = onSearchLyrics,
                            enabled = !lyricsScanning,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.lyrics_search_online))
                        }
                    }
                }
            }
            item(key = "extra_footer", contentType = "extra_footer") {
                ExtraCardPart(containerColor, RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp), PaddingValues(5.dp), 0.dp) {}
            }
            if (writable && !loading) {
                formItem("add_tag", containerColor) {
                    AddCustomTagCard(
                        existing = extraFields.map { it.key }.toSet() + SINGLE_KEYS,
                        onAdd = { key ->
                            if (extraFields.none { it.key == key }) extraFields.add(TagFieldState(key, "", false))
                        }
                    )
                }
            }
        }
    }
    if (coverCandidates.isNotEmpty()) {
        formItem("covers", containerColor) {
            CoverCandidatesRow(coverCandidates, selectedCoverId, onSelect = onSelectCover)
        }
    }
    if (!matchLoading && matches.isNotEmpty()) {
        formItem("match_list", containerColor) {
            MatchList(matches = matches, activeIndex = activeMatchIndex, onSelect = onSelectMatch)
        }
    }
    item(key = "form_bottom") {
        Spacer(
            Modifier
                .fillMaxWidth()
                .background(containerColor)
                .navigationBarsPadding()
                .height(128.dp)
        )
    }
}

private fun LazyListScope.formItem(
    key: String,
    containerColor: Color,
    top: Dp = Dimens.Space16,
    shape: Shape = RectangleShape,
    content: @Composable () -> Unit
) {
    item(key = key, contentType = key) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(containerColor, shape)
                .padding(start = Dimens.Space16, end = Dimens.Space16, top = top)
        ) {
            content()
        }
    }
}

@Composable
private fun ExtraCardPart(
    containerColor: Color,
    shape: Shape,
    padding: PaddingValues,
    top: Dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(containerColor)
            .padding(start = Dimens.Space16, end = Dimens.Space16, top = top)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, shape)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}
