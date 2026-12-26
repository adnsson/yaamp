package adnsson.musicplayer.util

import adnsson.musicplayer.model.Song
import androidx.compose.animation.core.*
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.*

/**
 * Collator ICU (tersedia sejak API 24). Berbeda dengan java.text.Collator, tanda baca dan spasi tidak
 * diabaikan sehingga "(Intro)" tetap berada di kelompok "#" bersama angka dan simbol, selaras dengan
 * [titleSectionLetter]. Dibekukan agar aman dipakai dari beberapa thread sekaligus.
 */
private val titleCollator: android.icu.text.Collator =
    (android.icu.text.Collator.getInstance(java.util.Locale.getDefault()).cloneAsThawed()
        .apply { strength = android.icu.text.Collator.PRIMARY })
        .freeze()

val NaturalTitleComparator: Comparator<String> = Comparator { rawA, rawB ->
    val a = rawA.trim()
    val b = rawB.trim()
    var i = 0
    var j = 0
    var result = 0
    while (result == 0 && i < a.length && j < b.length) {
        if (a[i].isDigit() && b[j].isDigit()) {
            var ei = i
            while (ei < a.length && a[ei].isDigit()) ei++
            var ej = j
            while (ej < b.length && b[ej].isDigit()) ej++
            val na = a.substring(i, ei).trimStart('0')
            val nb = b.substring(j, ej).trimStart('0')
            result = if (na.length != nb.length) na.length - nb.length else na.compareTo(nb)
            i = ei
            j = ej
        } else {
            var ei = i
            while (ei < a.length && !a[ei].isDigit()) ei++
            var ej = j
            while (ej < b.length && !b[ej].isDigit()) ej++
            result = titleCollator.compare(a.substring(i, ei), b.substring(j, ej))
            i = ei
            j = ej
        }
    }
    if (result != 0) result else (a.length - i) - (b.length - j)
}

val AlbumTrackOrderComparator: Comparator<Song> =
    compareBy<Song> { it.discNumber.coerceAtLeast(1) }
        .thenBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
        .thenComparator { a, b -> NaturalTitleComparator.compare(a.title, b.title) }

/** Urut per album; lagu di dalam satu album selalu mengikuti nomor disc dan track. */
fun albumSortComparator(ascending: Boolean): Comparator<Song> = Comparator { a, b ->
    var byAlbum = NaturalTitleComparator.compare(a.album, b.album)
    if (byAlbum == 0) byAlbum = a.albumId.compareTo(b.albumId)
    when {
        byAlbum == 0 -> AlbumTrackOrderComparator.compare(a, b)
        ascending -> byAlbum
        else -> -byAlbum
    }
}

fun titleSectionLetter(title: String): String {
    val first = title.trim().firstOrNull() ?: return "#"
    val base = java.text.Normalizer.normalize(first.toString(), java.text.Normalizer.Form.NFD)
        .firstOrNull() ?: first
    return if (base.isLetter()) base.uppercaseChar().toString() else "#"
}
