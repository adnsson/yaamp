package adnsson.musicplayer.ui.components.tag

import adnsson.musicplayer.R
import adnsson.musicplayer.data.audio.TagKeys
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun MainTagSection(mainFields: Map<String, TagFieldState>, isBatch: Boolean) {
    SectionCard(
        title = stringResource(R.string.tag_section_main),
        icon = Icons.Rounded.MusicNote
    ) {
        if (!isBatch) {
            MainField(
                mainFields,
                TagKeys.TITLE,
                stringResource(R.string.tag_key_title),
                Icons.Rounded.MusicNote
            )
        }
        MainField(
            mainFields,
            TagKeys.ARTIST,
            stringResource(R.string.tag_key_artist),
            Icons.Rounded.Person
        )
        MainField(
            mainFields,
            TagKeys.ALBUM,
            stringResource(R.string.tag_key_album),
            Icons.Rounded.Album
        )
        MainField(
            mainFields,
            TagKeys.ALBUMARTIST,
            stringResource(R.string.tag_key_albumartist),
            Icons.Rounded.Person
        )
        MainField(
            mainFields,
            TagKeys.COMPOSER,
            stringResource(R.string.tag_key_composer),
            Icons.Rounded.Edit
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MainField(
                mainFields,
                TagKeys.GENRE,
                stringResource(R.string.tag_key_genre),
                null,
                Modifier.weight(1f)
            )
            MainField(
                mainFields,
                TagKeys.DATE,
                stringResource(R.string.tag_field_year),
                null,
                Modifier.weight(0.75f),
                filter = { s ->
                    s.filter { c -> c.isDigit() || c == '-' || c == '/' }.take(10)
                },
                keyboard = KeyboardType.Number
            )
        }
        if (!isBatch) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MainField(
                    mainFields,
                    TagKeys.TRACKNUMBER,
                    stringResource(R.string.tag_key_tracknumber),
                    null,
                    Modifier.weight(1f),
                    filter = { s -> s.filter { c -> c.isDigit() }.take(3) },
                    keyboard = KeyboardType.Number
                )
                MainField(
                    mainFields,
                    TagKeys.TRACKTOTAL,
                    stringResource(R.string.tag_field_of),
                    null,
                    Modifier.weight(1f),
                    filter = { s -> s.filter { c -> c.isDigit() }.take(3) },
                    keyboard = KeyboardType.Number
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MainField(
                    mainFields,
                    TagKeys.DISCNUMBER,
                    stringResource(R.string.tag_key_discnumber),
                    null,
                    Modifier.weight(1f),
                    filter = { s -> s.filter { c -> c.isDigit() }.take(2) },
                    keyboard = KeyboardType.Number
                )
                MainField(
                    mainFields,
                    TagKeys.DISCTOTAL,
                    stringResource(R.string.tag_field_of),
                    null,
                    Modifier.weight(1f),
                    filter = { s -> s.filter { c -> c.isDigit() }.take(2) },
                    keyboard = KeyboardType.Number
                )
            }
        }
    }
}
