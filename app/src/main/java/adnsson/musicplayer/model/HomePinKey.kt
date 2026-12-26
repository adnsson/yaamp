package adnsson.musicplayer.model

object HomePinKey {
    const val SONG = "SONG:"
    const val ARTIST = "ARTIST:"
    const val ALBUM = "ALBUM:"
    const val PLAYLIST = "PLAYLIST:"

    fun song(id: Long) = "$SONG$id"
    fun artist(name: String) = "$ARTIST$name"
    fun album(id: Long) = "$ALBUM$id"
    fun playlist(id: Long) = "$PLAYLIST$id"
}
