package adnsson.musicplayer.ui.components.home

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

@Composable
internal fun CollapsibleCategoryHeader(
    title: String,
    icon: ImageVector,
    count: Int,
    isCollapsed: Boolean,
    onToggleCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = Dimens.Space16, end = Dimens.Space16, top = Dimens.Space8, bottom = Dimens.Space8)
    ) {
        Surface(
            shape = RoundedCornerShape(Dimens.Space10),
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(Dimens.Space38)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(Dimens.Space18)
                )
            }
        }
        Spacer(modifier = Modifier.width(Dimens.Space10))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .height(Dimens.Space38)
                .clip(CircleShape)
                .clickable(onClick = onToggleCollapse)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(horizontal = Dimens.Space10)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.widthIn(min = Dimens.Space20)
                ) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                VerticalDivider(
                    modifier = Modifier
                        .height(Dimens.Space16)
                        .padding(horizontal = Dimens.Space8),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(Dimens.Space20)
                ) {
                    Icon(
                        imageVector = if (isCollapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                        contentDescription = if (isCollapsed) {
                            stringResource(R.string.expand_songs_list_desc)
                        } else {
                            stringResource(R.string.collapse_songs_list_desc)
                        },
                        tint = if (isCollapsed) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(Dimens.Space20)
                    )
                }
            }
        }
    }
}
