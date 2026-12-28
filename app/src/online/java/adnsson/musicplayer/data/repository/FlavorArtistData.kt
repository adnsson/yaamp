package adnsson.musicplayer.data.repository

import android.content.Context
import org.json.JSONObject
import java.io.File

internal object FlavorArtistData {
    fun customPhotoFiles(context: Context) = ArtistBioRepository.customPhotoFiles(context)
    fun exportCaches(context: Context) = ArtistBioRepository.exportCaches(context)
    suspend fun restore(context: Context, artistData: JSONObject, photos: Map<String, File>) {
        ArtistBioRepository.restoreCaches(context, artistData, photos)
    }
}
