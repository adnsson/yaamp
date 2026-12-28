package adnsson.musicplayer.ui.components.detail

import adnsson.musicplayer.data.repository.ArtistPhotoRepository
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

internal class ArtistPhotoState(
    val model: Uri?,
    val pickFromGallery: () -> Unit
)

@Composable
internal fun rememberArtistPhotoState(artistName: String, coverUri: Uri?): ArtistPhotoState {
    val context = LocalContext.current
    // Foto pilihan pengguna lebih diutamakan daripada cover lagu; dipakai juga oleh ArtistsTab.
    val customPhotos by ArtistPhotoRepository.customArtistPhotos.collectAsState()
    val customPhoto = ArtistPhotoRepository.customPhotoFor(customPhotos, artistName)
    val photoScope = rememberCoroutineScope()
    val galleryPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            photoScope.launch {
                ArtistPhotoRepository.setCustomArtistPhoto(context.applicationContext, artistName, uri)
            }
        }
    }

    LaunchedEffect(artistName) {
        ArtistPhotoRepository.loadCustomArtistPhotos(context.applicationContext)
    }

    return ArtistPhotoState(
        model = customPhoto ?: coverUri,
        pickFromGallery = { galleryPhotoPicker.launch("image/*") }
    )
}
