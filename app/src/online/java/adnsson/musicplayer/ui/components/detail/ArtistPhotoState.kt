package adnsson.musicplayer.ui.components.detail

import adnsson.musicplayer.data.repository.ArtistBioRepository
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

internal class ArtistPhotoState(
    val heroModel: Any?,
    val fullModel: Any?,
    val onLoadError: () -> Unit,
    val pickFromGallery: () -> Unit
)

@Composable
internal fun rememberArtistPhotoState(artistName: String, coverUri: Uri?): ArtistPhotoState {
    val context = LocalContext.current
    // Photo priority: user-selected gallery image > Deezer > existing artist cover.
    // Both custom and Deezer photos are shared with ArtistsTab through repository StateFlows.
    val deezerPhotos by ArtistBioRepository.artistPhotoUrls.collectAsState()
    val customPhotos by ArtistBioRepository.customArtistPhotos.collectAsState()
    val deezerPhoto = ArtistBioRepository.photoFor(deezerPhotos, artistName)
    val customPhoto = ArtistBioRepository.customPhotoFor(customPhotos, artistName)
    var deezerPhotoFailed by remember(deezerPhoto?.heroUrl) { mutableStateOf(false) }
    val photoScope = rememberCoroutineScope()
    val galleryPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            photoScope.launch {
                ArtistBioRepository.setCustomArtistPhoto(context.applicationContext, artistName, uri)
            }
        }
    }

    LaunchedEffect(artistName) {
        ArtistBioRepository.loadCustomArtistPhotos(context.applicationContext)
        ArtistBioRepository.loadCachedArtistPhotos(context.applicationContext)
        ArtistBioRepository.getArtistPhoto(context.applicationContext, artistName)
    }

    val usingCustomPhoto = customPhoto != null
    val usingDeezerPhoto = !usingCustomPhoto && deezerPhoto != null && !deezerPhotoFailed
    // Hero uses the ~500px Deezer version; fullscreen uses ~1000px. Gallery files are full-size.
    val heroPhotoModel: Any? = when {
        usingCustomPhoto -> customPhoto
        usingDeezerPhoto -> deezerPhoto.heroUrl
        else -> coverUri
    }
    val fullPhotoModel: Any? = when {
        usingCustomPhoto -> customPhoto
        usingDeezerPhoto -> deezerPhoto.fullUrl
        else -> coverUri
    }

    return ArtistPhotoState(
        heroModel = heroPhotoModel,
        fullModel = fullPhotoModel,
        onLoadError = { deezerPhotoFailed = true },
        pickFromGallery = { galleryPhotoPicker.launch("image/*") }
    )
}
