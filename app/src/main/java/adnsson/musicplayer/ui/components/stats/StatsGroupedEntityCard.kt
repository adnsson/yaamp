package adnsson.musicplayer.ui.components.stats

import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

@Composable
internal fun StatsGroupedEntityCard(
    rank: Int,
    position: GroupPosition,
    title: String,
    subtitle: String,
    badgeText: String,
    artUri: Uri?,
    placeholderIcon: ImageVector,
    artShape: Shape,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(
        topStart = when (position) {
            GroupPosition.SINGLE, GroupPosition.TOP -> Dimens.Space20
            GroupPosition.MIDDLE, GroupPosition.BOTTOM -> Dimens.Space4
        },
        topEnd = when (position) {
            GroupPosition.SINGLE, GroupPosition.TOP -> Dimens.Space20
            GroupPosition.MIDDLE, GroupPosition.BOTTOM -> Dimens.Space4
        },
        bottomStart = when (position) {
            GroupPosition.SINGLE, GroupPosition.BOTTOM -> Dimens.Space20
            GroupPosition.TOP, GroupPosition.MIDDLE -> Dimens.Space4
        },
        bottomEnd = when (position) {
            GroupPosition.SINGLE, GroupPosition.BOTTOM -> Dimens.Space20
            GroupPosition.TOP, GroupPosition.MIDDLE -> Dimens.Space4
        }
    )

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.Space16, vertical = 1.dp)
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                start = Dimens.Space12,
                end = Dimens.Space4,
                top = Dimens.Space10,
                bottom = Dimens.Space10
            )
        ) {
            Text(
                text = "$rank",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (rank == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(Dimens.Space28)
            )
            Spacer(modifier = Modifier.width(Dimens.Space8))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(artShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                Icon(
                    imageVector = placeholderIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Dimens.Space20)
                )
                if (artUri != null) {
                    AsyncImage(
                        model = remember(artUri) {
                            ImageRequest.Builder(context)
                                .data(artUri)
                                .size(140)
                                .crossfade(false)
                                .build()
                        },
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(modifier = Modifier.width(Dimens.Space14))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(Dimens.Space2))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(Dimens.Space8))
            StatsPlayCountBadge(
                text = badgeText,
                isHighlighted = rank == 1,
                modifier = Modifier.padding(end = Dimens.Space8)
            )
        }
    }
}
