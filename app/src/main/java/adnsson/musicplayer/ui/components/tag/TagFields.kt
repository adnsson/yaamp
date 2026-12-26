package adnsson.musicplayer.ui.components.tag

import adnsson.musicplayer.R
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Stable
class TagFieldState(
    val key: String,
    val original: String,
    val readOnly: Boolean,
    val mixed: Boolean = false
) {
    var value by mutableStateOf(original)
    val dirty: Boolean get() = value.trim() != original.trim()
}

@Composable
fun MainField(
    fields: Map<String, TagFieldState>,
    key: String,
    label: String,
    icon: ImageVector?,
    modifier: Modifier = Modifier,
    filter: ((String) -> String)? = null,
    keyboard: KeyboardType = KeyboardType.Text
) {
    val state = fields[key] ?: return
    TagTextField(
        state = state,
        label = label,
        modifier = modifier,
        leadingIcon = icon,
        filter = filter,
        keyboard = keyboard
    )
}

@Composable
fun TagTextField(
    state: TagFieldState,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    multiline: Boolean = false,
    filter: ((String) -> String)? = null,
    keyboard: KeyboardType = KeyboardType.Text
) {
    OutlinedTextField(
        value = state.value,
        onValueChange = { nv -> state.value = if (filter != null) filter(nv) else nv },
        label = { Text(label) },
        placeholder = if (state.mixed) ({ Text(stringResource(R.string.tag_mixed)) }) else null,
        leadingIcon = if (leadingIcon != null) {
            { Icon(leadingIcon, contentDescription = null) }
        } else {
            null
        },
        trailingIcon = if (state.readOnly) {
            { Icon(Icons.Rounded.Lock, contentDescription = stringResource(R.string.tag_read_only)) }
        } else if (state.dirty) {
            {
                IconButton(onClick = { state.value = state.original }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.tag_revert))
                }
            }
        } else {
            null
        },
        supportingText = if (state.dirty && !state.readOnly && state.original.isNotBlank()) {
            {
                Text(
                    text = stringResource(R.string.tag_previous, state.original.replace('\n', ' ')),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        } else {
            null
        },
        enabled = !state.readOnly,
        singleLine = !multiline,
        minLines = if (multiline) 3 else 1,
        maxLines = if (multiline) 10 else 1,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth()
    )
}
