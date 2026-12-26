package adnsson.musicplayer.ui.components.detail

import adnsson.musicplayer.ui.components.buttons.ActionSegment
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun SongDetailCoupledActionRow(
    playLabel: String,
    editDescription: String,
    addDescription: String,
    onEditClick: () -> Unit,
    onPlayClick: () -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val outer = CornerSize(50)
    val inner = CornerSize(12.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
        modifier = modifier.fillMaxWidth()
    ) {
        ActionSegment(
            label = null,
            description = editDescription,
            icon = Icons.Rounded.Edit,
            shape = RoundedCornerShape(topStart = outer, topEnd = inner, bottomEnd = inner, bottomStart = outer),
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            contentPadding = PaddingValues(),
            enabled = true,
            onClick = onEditClick,
            modifier = Modifier.width(56.dp)
        )
        ActionSegment(
            label = playLabel,
            icon = Icons.Rounded.PlayArrow,
            shape = RoundedCornerShape(12.dp),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            contentPadding = PaddingValues(horizontal = Dimens.Space12),
            enabled = true,
            onClick = onPlayClick,
            modifier = Modifier.weight(1f)
        )
        ActionSegment(
            label = null,
            description = addDescription,
            icon = Icons.Rounded.Add,
            shape = RoundedCornerShape(topStart = inner, topEnd = outer, bottomEnd = outer, bottomStart = inner),
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            contentPadding = PaddingValues(),
            enabled = true,
            onClick = onAddClick,
            modifier = Modifier.width(56.dp)
        )
    }
}
