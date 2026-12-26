package adnsson.musicplayer.ui.components.feedback

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

fun Modifier.lockTouches(locked: Boolean): Modifier = if (!locked) this else pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
}

/** Konten tidak bisa diklik selama [locked], tetapi daftar induknya tetap bisa digulir. */
@Composable
fun TapLock(locked: Boolean, content: @Composable () -> Unit) {
    Box {
        content()
        if (locked) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(Unit) { detectTapGestures(onTap = {}) }
            )
        }
    }
}
