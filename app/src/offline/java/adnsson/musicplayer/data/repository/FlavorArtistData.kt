package adnsson.musicplayer.data.repository

import android.content.Context
import org.json.JSONObject
import java.io.File

internal object FlavorArtistData {
    fun customPhotoFiles(context: Context) = ArtistPhotoRepository.customPhotoFiles(context)
    fun exportCaches(context: Context) = JSONObject()
    suspend fun restore(context: Context, artistData: JSONObject, photos: Map<String, File>) {
        ArtistPhotoRepository.restoreCustomPhotos(context, photos)
    }
}
