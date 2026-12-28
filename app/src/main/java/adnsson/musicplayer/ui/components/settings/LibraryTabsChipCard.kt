package adnsson.musicplayer.ui.components.settings

import adnsson.musicplayer.R
import adnsson.musicplayer.model.LibraryTab
import adnsson.musicplayer.ui.components.library.labelRes
import adnsson.musicplayer.ui.components.library.menuIcon
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun LibraryTabsChipCard(hidden: Set<LibraryTab>, onChange: (Set<LibraryTab>) -> Unit) {
    // Bentuk GroupPosition.MIDDLE, sama dengan kartu di sekitarnya.
    Surface(
        shape = RoundedCornerShape(Dimens.Space4),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(Dimens.Space16)) {
            Text(
                text = stringResource(R.string.setting_library_tabs_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(Dimens.Space4))
            Text(
                text = stringResource(R.string.setting_library_tabs_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(Dimens.Space8))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.Space8)) {
                LibraryTab.entries.filter { it != LibraryTab.SEARCH }.forEach { tab ->
                    val isSelected = tab !in hidden
                    FilterChip(
                        selected = isSelected,
                        onClick = { onChange(if (isSelected) hidden + tab else hidden - tab) },
                        label = { Text(stringResource(tab.labelRes())) },
                        leadingIcon = {
                            Icon(tab.menuIcon(), null, Modifier.size(FilterChipDefaults.IconSize))
                        },
                        border = null,
                        shape = RoundedCornerShape(Dimens.Space10),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }
        }
    }
}
