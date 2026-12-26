package adnsson.musicplayer.ui.components.dialog

import adnsson.musicplayer.R
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.ui.theme.Dimens
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
internal fun CreateNewPlaylistStep(
    playlists: List<PlaylistEntity>,
    onBack: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val context = LocalContext.current
    var textValue by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(250)
        runCatching { focusRequester.requestFocus() }
    }

    fun submit() {
        val trimmed = textValue.trim()
        when {
            trimmed.isEmpty() -> {
                Toast.makeText(
                    context,
                    context.getString(R.string.playlist_name_empty),
                    Toast.LENGTH_SHORT
                ).show()
            }
            playlists.any { it.name.equals(trimmed, ignoreCase = true) } -> {
                Toast.makeText(
                    context,
                    context.getString(R.string.playlist_name_exists, trimmed),
                    Toast.LENGTH_SHORT
                ).show()
            }
            else -> onConfirm(trimmed)
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(Dimens.Space24)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(Dimens.Space24)
                )
            }
        }

        Spacer(modifier = Modifier.height(Dimens.Space14))

        Text(
            text = stringResource(R.string.create_playlist_dialog_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(Dimens.Space16))

        OutlinedTextField(
            value = textValue,
            onValueChange = { textValue = it },
            label = { Text(stringResource(R.string.playlist_name_label)) },
            singleLine = true,
            shape = RoundedCornerShape(Dimens.Space16),
            trailingIcon = {
                if (textValue.isNotEmpty()) {
                    IconButton(onClick = { textValue = "" }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            modifier = Modifier.size(Dimens.Space18)
                        )
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
        )

        Spacer(modifier = Modifier.height(Dimens.Space20))

        Row(
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space10),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = onBack,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
            ) {
                Text(
                    text = stringResource(R.string.btn_cancel),
                    fontWeight = FontWeight.SemiBold
                )
            }

            Button(
                onClick = { submit() },
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
            ) {
                Text(
                    text = stringResource(R.string.btn_create),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
