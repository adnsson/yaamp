package adnsson.musicplayer.ui.components.detail

import adnsson.musicplayer.R
import adnsson.musicplayer.data.audio.TagKeys
import adnsson.musicplayer.data.audio.startsWith
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.detail.DetailInfoRow
import adnsson.musicplayer.ui.components.detail.DetailSectionCard
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import java.util.Locale

@Composable
internal fun SongDetailMetadataSection(
    song: Song,
    readableTags: List<Pair<String, String>>,
    dateAddedText: String?
) {
    val trackDiscValue = when {
        song.discNumber > 0 && song.trackNumber > 0 ->
            stringResource(R.string.detail_disc_track, song.discNumber, song.trackNumber)
        song.trackNumber > 0 ->
            stringResource(R.string.detail_track_only, song.trackNumber)
        song.discNumber > 0 ->
            stringResource(R.string.detail_disc_only, song.discNumber)
        else -> null
    }

    val metadataItems = buildList {
        add(Pair(stringResource(R.string.sort_title), song.title))
        add(Pair(stringResource(R.string.sort_artist), song.artist))
        if (song.albumArtist.isNotBlank() && !song.albumArtist.equals(song.artist, ignoreCase = true)) {
            add(Pair(stringResource(R.string.detail_label_album_artist), song.albumArtist))
        }
        add(Pair(stringResource(R.string.sort_album), song.album))
        if (trackDiscValue != null) {
            add(Pair(stringResource(R.string.detail_label_track_disc), trackDiscValue))
        }
        if (song.year > 0) {
            add(Pair(stringResource(R.string.sort_year), song.year.toString()))
        }
        if (song.genre.isNotBlank()) {
            add(Pair(stringResource(R.string.label_genre), song.genre))
        }
        if (song.composer.isNotBlank()) {
            add(Pair(stringResource(R.string.detail_label_composer), song.composer))
        }
        val representedKeys = setOf(
            TagKeys.TITLE, TagKeys.ARTIST, TagKeys.ALBUM, TagKeys.ALBUMARTIST,
            TagKeys.COMPOSER, TagKeys.GENRE, TagKeys.DATE, TagKeys.TRACKNUMBER,
            TagKeys.TRACKTOTAL, TagKeys.DISCNUMBER, TagKeys.DISCTOTAL, TagKeys.LYRICS
        )
        val releaseKeys = setOf(
            "ORIGINALDATE", "RELEASETYPE", "CATALOGNUMBER", "PUBLISHER",
            "COPYRIGHT", "UPC", "MEDIA", "COMPILATION", "ORIGINALALBUM",
            "ORIGINALARTIST", "LABEL", "BARCODE", "RELEASESTATUS",
            "RELEASECOUNTRY", "RELEASEDATE"
        )
        readableTags.filterNot { (key, _) ->
            key in representedKeys || key in releaseKeys ||
                key.startsWith("METADATA_BLOCK_") || key == "COVERART"
        }.distinctBy { it.first }.forEach { (key, value) ->
            val labelRes = TagKeys.labelRes(key)
            val label = if (labelRes != null) stringResource(labelRes)
                else key.replace('_', ' ').lowercase(Locale.getDefault())
                    .replaceFirstChar { it.titlecase(Locale.getDefault()) }
            add(label to value)
        }
        if (dateAddedText != null) {
            add(Pair(stringResource(R.string.sort_date_added), dateAddedText))
        }
    }

    DetailSectionCard(
        title = stringResource(R.string.detail_section_metadata)
    ) {
        metadataItems.forEachIndexed { idx, (label, value) ->
            DetailInfoRow(label = label, value = value)
            if (idx < metadataItems.lastIndex) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
            }
        }
    }

    val releaseItems = readableTags.filter { (key, value) ->
        key in setOf(
            "ORIGINALDATE", "RELEASETYPE", "CATALOGNUMBER", "PUBLISHER",
            "COPYRIGHT", "UPC", "MEDIA", "COMPILATION", "ORIGINALALBUM",
            "ORIGINALARTIST", "LABEL", "BARCODE", "RELEASESTATUS",
            "RELEASECOUNTRY", "RELEASEDATE"
        ) && value.isNotBlank()
    }.distinctBy { it.first }
    if (releaseItems.isNotEmpty()) {
        Spacer(modifier = Modifier.height(Dimens.Space12))
        DetailSectionCard(title = stringResource(R.string.detail_section_release)) {
            releaseItems.forEachIndexed { idx, (key, value) ->
                val labelRes = TagKeys.labelRes(key)
                val label = if (labelRes != null) stringResource(labelRes)
                    else key.replace('_', ' ').lowercase(Locale.getDefault())
                        .replaceFirstChar { it.titlecase(Locale.getDefault()) }
                DetailInfoRow(label = label, value = value)
                if (idx < releaseItems.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
            }
        }
    }
}
