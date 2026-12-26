package adnsson.musicplayer.ui.components.detail

import adnsson.musicplayer.ui.components.buttons.GalleryEditButton
import androidx.compose.ui.res.stringResource
import adnsson.musicplayer.R
import adnsson.musicplayer.ui.theme.Dimens
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@Composable
internal fun PlaylistCover(
    coverUri: Uri?,
    name: String,
    isEditMode: Boolean,
    hasCustomCover: Boolean,
    onPickCover: () -> Unit,
    onRemoveCover: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        tonalElevation = 4.dp,
        shadowElevation = 10.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .size(224.dp)
            .then(
                if (isEditMode) {
                    Modifier.clickable {
                        onPickCover()
                    }
                } else {
                    Modifier
                }
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.size(64.dp)
            )
            if (coverUri != null) {
                AsyncImage(
                    model = coverUri,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (isEditMode) {
                if (hasCustomCover) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
                        tonalElevation = Dimens.Space2,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(Dimens.Space12)
                            .size(38.dp)
                            .clip(CircleShape)
                            .clickable { onRemoveCover() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.playlist_cover_remove),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(Dimens.Space18)
                            )
                        }
                    }
                }

                GalleryEditButton(
                    contentDescription = stringResource(R.string.playlist_cover_pick),
                    onClick = onPickCover,
                    modifier = Modifier.align(Alignment.TopEnd)
                )
            }
        }
    }
}
