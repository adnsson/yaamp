package adnsson.musicplayer.ui.components.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import kotlin.math.abs

class SelectionSheetEntry(val content: @Composable () -> Unit) {
    /** false bila halaman pemiliknya sedang tergeser keluar layar (mis. tab pager lain). */
    var onScreen by mutableStateOf(false)
}

class SelectionSheetHostState {
    val entries = mutableStateListOf<SelectionSheetEntry>()
    val isActive: Boolean get() = entries.any { it.onScreen }
}

val LocalSelectionSheetHost = staticCompositionLocalOf<SelectionSheetHostState?> { null }

@Composable
fun SelectionSheetAnchor(host: SelectionSheetHostState, content: @Composable () -> Unit) {
    val latest by rememberUpdatedState(content)
    val entry = remember { SelectionSheetEntry { latest() } }

    DisposableEffect(host, entry) {
        host.entries.add(entry)
        onDispose { host.entries.remove(entry) }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .onGloballyPositioned { entry.onScreen = abs(it.positionInWindow().x) < it.size.width / 2 }
    )
}

/** Menampilkan panel seleksi aktif menempel di tepi bawah layar. Area di luar panel tetap bisa disentuh. */
@Composable
fun SelectionSheetHost(host: SelectionSheetHostState, modifier: Modifier = Modifier) {
    val active = host.entries.lastOrNull { it.onScreen }
    // Disimpan agar isi panel tetap ada selama animasi keluar.
    val holder = remember { arrayOfNulls<SelectionSheetEntry>(1) }
    if (active != null) holder[0] = active

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = active != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            holder[0]?.let { entry -> key(entry) { entry.content() } }
        }
    }
}
