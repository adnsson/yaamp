package adnsson.musicplayer.ui.components.buttons

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun PlayShuffleResumeButtons(
    enabled: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onResume: () -> Unit
) {
    val outer = CornerSize(50)
    val inner = CornerSize(12.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
        modifier = Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.5f }
    ) {
        ActionSegment(
            label = stringResource(R.string.play_action),
            icon = Icons.Rounded.PlayArrow,
            shape = RoundedCornerShape(topStart = outer, topEnd = inner, bottomEnd = inner, bottomStart = outer),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            contentPadding = PaddingValues(start = Dimens.Space14, end = Dimens.Space12),
            enabled = enabled,
            onClick = onPlay
        )
        ActionSegment(
            label = stringResource(R.string.shuffle_action),
            icon = Icons.Rounded.Shuffle,
            shape = RoundedCornerShape(12.dp),
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            contentPadding = PaddingValues(horizontal = Dimens.Space12),
            enabled = enabled,
            onClick = onShuffle
        )
        ActionSegment(
            label = stringResource(R.string.resume_action),
            icon = Icons.Rounded.History,
            shape = RoundedCornerShape(topStart = inner, topEnd = outer, bottomEnd = outer, bottomStart = inner),
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            contentPadding = PaddingValues(start = Dimens.Space12, end = Dimens.Space14),
            enabled = enabled,
            onClick = onResume
        )
    }
}

@Composable
internal fun ActionSegment(
    label: String?,
    icon: ImageVector,
    shape: Shape,
    containerColor: Color,
    contentColor: Color,
    contentPadding: PaddingValues,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = label
) {
    var spin by remember { mutableFloatStateOf(0f) }
    val rotation by animateFloatAsState(
        targetValue = spin,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "segment_spin"
    )
    Surface(
        shape = shape,
        color = containerColor,
        tonalElevation = Dimens.Space1,
        modifier = modifier
            .height(42.dp)
            .clip(shape)
            .clickable(enabled = enabled) {
                spin += 360f
                onClick()
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(contentPadding)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = contentColor,
                modifier = Modifier
                    .size(Dimens.Space18)
                    .graphicsLayer { rotationZ = rotation }
            )
            if (label != null) {
                Spacer(modifier = Modifier.width(Dimens.Space4))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
