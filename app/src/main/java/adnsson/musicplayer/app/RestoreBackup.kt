package adnsson.musicplayer.app

import adnsson.musicplayer.MainActivity
import adnsson.musicplayer.R
import adnsson.musicplayer.data.backup.BackupRestoreManager
import adnsson.musicplayer.data.playlist.PlaylistDao
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.player.MusicPlaybackService
import adnsson.musicplayer.player.PlayerController
import adnsson.musicplayer.state.AppSettings
import adnsson.musicplayer.util.showToast
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Memulihkan cadangan lalu memulai ulang layar utama, supaya semua state (urutan, filter, layout Home,
 * statistik, equalizer) dibaca ulang dari penyimpanan.
 */
internal suspend fun restoreBackupAndRestart(
    context: Context,
    sourceUri: Uri,
    settings: AppSettings,
    playlistDao: PlaylistDao,
    player: PlayerController,
    songs: List<Song>
): Result<Unit> {
    val result = BackupRestoreManager.restoreFromUri(
        context = context,
        sourceUri = sourceUri,
        appSettings = settings,
        playlistDao = playlistDao,
        allSongs = songs,
        songsById = songs.associateBy { it.id },
        stopPlayback = player::clearQueue
    )
    result.fold(
        onSuccess = {
            player.setBitPerfectMode(settings.usbBitPerfectEnabled)
            MusicPlaybackService.getEqualizerManager(context).reloadFromPrefs()
            context.startActivity(
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
        },
        onFailure = { context.showToast(it.localizedMessage ?: context.getString(R.string.restore_failed_msg)) }
    )
    return result.map { }
}
