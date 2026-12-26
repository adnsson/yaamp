package adnsson.musicplayer.ui.components.artwork

import android.net.Uri
import androidx.compose.runtime.compositionLocalOf

/**
 * Revisi artwork global (naik setiap edit tag/cover tersimpan). Dipakai sebagai bagian dari kunci cache
 * Coil agar cover di daftar langsung dimuat ulang, bukan memakai bitmap lama dari cache.
 */
val LocalArtworkRevision = compositionLocalOf { 0L }

/** Menambahkan revisi sebagai fragment URI; tidak memengaruhi `ContentResolver` maupun id album. */
fun Uri.withArtworkRevision(revision: Long): Uri =
    if (revision == 0L) this else buildUpon().fragment("v$revision").build()
