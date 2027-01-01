package adnsson.musicplayer.ui.components.settings

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import adnsson.musicplayer.util.LauncherIcon
import adnsson.musicplayer.util.groupCardShape
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val PreviewIconSize = 64.dp

@Composable
internal fun LauncherIconCard(position: GroupPosition) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(LauncherIcon.current(context)) }

    Surface(
        shape = groupCardShape(position),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(Dimens.Space16)) {
            Text(
                text = stringResource(R.string.setting_app_icon_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(Dimens.Space4))
            Text(
                text = stringResource(R.string.setting_app_icon_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(Dimens.Space12))
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.Space8),
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
            ) {
                LauncherIcon.entries.forEach { option ->
                    LauncherIconPreview(
                        option = option,
                        selected = option == selected,
                        onClick = {
                            if (option != selected) {
                                LauncherIcon.select(context, option)
                                selected = option
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun LauncherIconPreview(
    option: LauncherIcon,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(Dimens.Space14)

    Surface(
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier
            .clip(shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.Space8),
            modifier = Modifier.padding(Dimens.Space12)
        ) {
            AppIconImage(iconRes = option.iconRes, size = PreviewIconSize)
            Text(
                text = stringResource(option.labelRes),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
internal fun AppIconImage(iconRes: Int, size: Dp) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    // Pratinjau mengikuti accent aplikasi; ikon di launcher tetap memakai warna sistem.
    val accent = MaterialTheme.colorScheme.primary
    val accentEnd = lerp(accent, MaterialTheme.colorScheme.primaryContainer, 0.35f)
    val glyph = MaterialTheme.colorScheme.onPrimary
    val image = remember(iconRes, sizePx, configuration, accent, accentEnd, glyph) {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val source = context.getDrawable(iconRes)
        val tinted = if (source is AdaptiveIconDrawable) {
            // Lapisan monochrome mempertahankan lubang dan transparansi saat diberi tint.
            val layer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                source.monochrome ?: source.foreground
            } else {
                source.foreground
            }
            AdaptiveIconDrawable(
                GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(accent.toArgb(), accentEnd.toArgb())
                ),
                layer.mutate().apply { setTint(glyph.toArgb()) }
            )
        } else {
            source
        }
        tinted?.apply {
            setBounds(0, 0, sizePx, sizePx)
            draw(Canvas(bitmap))
        }
        bitmap.asImageBitmap()
    }
    Image(bitmap = image, contentDescription = null, modifier = Modifier.size(size))
}
