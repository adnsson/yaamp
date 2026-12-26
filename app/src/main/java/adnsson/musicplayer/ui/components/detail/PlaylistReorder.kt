package adnsson.musicplayer.ui.components.detail

import adnsson.musicplayer.model.Song
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback

/** Baris playlist dengan key yang tetap sama walau posisinya berubah. */
internal class PlaylistRow(val key: String, val song: Song)

internal fun playlistRows(songs: List<Song>): List<PlaylistRow> {
    val seen = HashMap<Long, Int>()
    return songs.map { song ->
        val occurrence = seen.merge(song.id, 1, Int::plus)
        PlaylistRow("pl_${song.id}_$occurrence", song)
    }
}

/**
 * Selama drag, urutan hanya diubah secara lokal dan baru disimpan saat jari diangkat,
 * sehingga gesture tidak terputus oleh pembaruan playlist.
 */
@Stable
internal class ReorderDragState(private val listState: LazyListState) {
    var draggingKey by mutableStateOf<String?>(null)
        private set
    var offsetY by mutableFloatStateOf(0f)
        private set
    var pendingRows by mutableStateOf<List<PlaylistRow>?>(null)
        private set
    private var moved = false

    fun start(rows: List<PlaylistRow>, key: String) {
        pendingRows = rows
        draggingKey = key
        offsetY = 0f
        moved = false
    }

    fun dragBy(delta: Float) {
        if (draggingKey == null) return
        offsetY += delta
        settle()
    }

    /** Mengembalikan urutan baru, atau null bila tidak ada yang berpindah. */
    fun finish(): List<PlaylistRow>? {
        val result = pendingRows.takeIf { moved }
        draggingKey = null
        offsetY = 0f
        if (result == null) pendingRows = null
        return result
    }

    fun reset() {
        draggingKey = null
        offsetY = 0f
        pendingRows = null
    }

    private fun draggedItem() = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == draggingKey }

    private fun settle() {
        val rows = pendingRows?.toMutableList() ?: return
        val height = draggedItem()?.size?.toFloat() ?: return
        val start = rows.indexOfFirst { it.key == draggingKey }
        if (start < 0 || height <= 0f) return
        var index = start
        while (offsetY > height / 2 && index < rows.lastIndex) {
            rows.add(index + 1, rows.removeAt(index))
            index++
            offsetY -= height
        }
        while (offsetY < -height / 2 && index > 0) {
            rows.add(index - 1, rows.removeAt(index))
            index--
            offsetY += height
        }
        if (index != start) {
            moved = true
            // Mencegah LazyColumn ikut bergeser bila item teratas yang dipindah.
            listState.requestScrollToItem(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset
            )
            pendingRows = rows
        }
    }

    suspend fun autoScroll(edgePx: Float, maxStepPx: Float) {
        while (draggingKey != null) {
            withFrameNanos { }
            val rows = pendingRows ?: return
            val item = draggedItem() ?: continue
            val info = listState.layoutInfo
            val index = rows.indexOfFirst { it.key == draggingKey }
            val top = item.offset + offsetY
            val bottom = top + item.size
            val end = info.viewportEndOffset - info.afterContentPadding
            val step = when {
                top < edgePx && index > 0 -> -maxStepPx * ((edgePx - top) / edgePx).coerceIn(0f, 1f)
                bottom > end - edgePx && index < rows.lastIndex ->
                    maxStepPx * ((bottom - (end - edgePx)) / edgePx).coerceIn(0f, 1f)
                else -> 0f
            }
            if (step != 0f) {
                offsetY += listState.scrollBy(step)
                settle()
            }
        }
    }
}

@Composable
internal fun ReorderAutoScroll(drag: ReorderDragState, edgePx: Float, maxStepPx: Float) {
    LaunchedEffect(drag.draggingKey) {
        drag.autoScroll(edgePx, maxStepPx)
    }
}

/**
 * Tekan lama di bagian mana pun pada baris lalu geser. Event dipantau pada pass Initial agar
 * klik dan swipe di dalam baris tidak ikut terpicu setelah tekan lama.
 */
internal fun Modifier.reorderOnLongPress(
    key: String,
    onStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onEnd: () -> Unit
): Modifier = composed {
    val haptic = LocalHapticFeedback.current
    val start by rememberUpdatedState(onStart)
    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onEnd)
    pointerInput(key) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val cancelled = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed ||
                        (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                    ) {
                        break
                    }
                }
                true
            }
            if (cancelled != null) return@awaitEachGesture
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            start()
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val delta = change.positionChange().y
                    change.consume()
                    if (!change.pressed) break
                    drag(delta)
                }
            } finally {
                end()
            }
        }
    }
}
