package adnsson.musicplayer.ui.components.sheet

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.groupCardShape
import adnsson.musicplayer.util.groupPositionFor
import adnsson.musicplayer.util.localizedBucketLabel
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Satu kategori beserta posisi headernya di daftar. */
data class CategoryJumpTarget(
    val label: String,
    val rowIndex: Int,
    val localized: Boolean = true
)

/** Semua kategori sebuah daftar: grid (muat tanpa gulir) bila labelnya pendek, list bila panjang. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryJumpSheet(
    targets: List<CategoryJumpTarget>,
    selectedRowIndex: Int,
    onPick: (CategoryJumpTarget) -> Unit,
    onDismiss: () -> Unit
) {
    val labels = targets.map { if (it.localized) localizedBucketLabel(it.label) else it.label }
    val useGrid = labels.all { it.length <= 4 }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = Dimens.Space28, topEnd = Dimens.Space28)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Dimens.Space20)
                .padding(bottom = Dimens.Space24)
        ) {
            Text(
                text = stringResource(R.string.category_jump_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = Dimens.Space4, bottom = Dimens.Space12)
            )
            if (useGrid) {
                CategoryGrid(targets, labels, selectedRowIndex, onPick)
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.heightIn(max = 420.dp)
                ) {
                    itemsIndexed(targets) { index, target ->
                        val selected = target.rowIndex == selectedRowIndex
                        val shape = groupCardShape(groupPositionFor(index, targets.size))
                        Surface(
                            shape = shape,
                            color = if (selected) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .clickable { onPick(target) }
                        ) {
                            Text(
                                text = labels[index],
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = Dimens.Space16, vertical = Dimens.Space14)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Kolom ditambah dan sel dipendekkan sampai semua kategori terlihat sekaligus. */
@Composable
private fun CategoryGrid(
    targets: List<CategoryJumpTarget>,
    labels: List<String>,
    selectedRowIndex: Int,
    onPick: (CategoryJumpTarget) -> Unit
) {
    // Sisa tinggi layar setelah status bar, pegangan sheet, judul, dan navigation bar.
    val available = (LocalConfiguration.current.screenHeightDp - 200).coerceAtLeast(240)
    fun cellHeightFor(columns: Int): Int {
        val rows = (targets.size + columns - 1) / columns
        return (available - (rows - 1) * 6) / rows.coerceAtLeast(1)
    }
    val columns = (5..7).firstOrNull { cellHeightFor(it) >= 40 } ?: 7
    val cellHeight = cellHeightFor(columns).coerceIn(32, 56).dp
    val shape = RoundedCornerShape(Dimens.Space14)

    Column(
        verticalArrangement = Arrangement.spacedBy(Dimens.Space6),
        // Gulir hanya cadangan untuk layar yang sangat pendek (mis. lanskap).
        modifier = Modifier.verticalScroll(rememberScrollState())
    ) {
        targets.indices.chunked(columns).forEach { rowIndices ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.Space6),
                modifier = Modifier.fillMaxWidth()
            ) {
                rowIndices.forEach { index ->
                    val target = targets[index]
                    val selected = target.rowIndex == selectedRowIndex
                    Surface(
                        shape = shape,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .weight(1f)
                            .height(cellHeight)
                            .clip(shape)
                            .clickable { onPick(target) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = labels[index],
                                style = if (columns > 5) MaterialTheme.typography.bodyMedium
                                else MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1
                            )
                        }
                    }
                }
                repeat(columns - rowIndices.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}
