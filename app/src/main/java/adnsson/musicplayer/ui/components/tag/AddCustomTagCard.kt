package adnsson.musicplayer.ui.components.tag

import adnsson.musicplayer.R
import adnsson.musicplayer.data.audio.TagKeys
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
fun AddCustomTagCard(existing: Set<String>, onAdd: (String) -> Unit) {
    var customKey by remember { mutableStateOf("") }
    SectionCard(
        title = stringResource(R.string.tag_section_add),
        icon = Icons.Rounded.Add
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = customKey,
                onValueChange = { customKey = it.take(40) },
                label = { Text(stringResource(R.string.tag_custom_name)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                enabled = customKey.isNotBlank(),
                onClick = {
                    val k = TagKeys.normalize(customKey)
                    if (k.isNotEmpty() && k !in existing) onAdd(k)
                    customKey = ""
                }
            ) {
                Text(stringResource(R.string.tag_add))
            }
        }
    }
}
