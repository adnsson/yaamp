package adnsson.musicplayer.ui.components.home

import adnsson.musicplayer.model.Song
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.imageLoader
import coil.request.ImageRequest
import kotlin.math.roundToInt

private const val SHUFFLE_MILLIS = 1100
private val ShuffleEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
private const val FADE_OUT_END = 0.4f
private const val FADE_IN_START = 0.55f
private const val SWAP_POINT = (FADE_OUT_END + FADE_IN_START) / 2f

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

// 1 = fully shown, 0 = hidden while the song is swapped.
private fun tileVisibility(t: Float): Float {
    val x = when {
        t < FADE_OUT_END -> 1f - t / FADE_OUT_END
        t > FADE_IN_START -> (t - FADE_IN_START) / (1f - FADE_IN_START)
        else -> 0f
    }
    return x * x * (3f - 2f * x)
}

private class BentoBatch(val id: Int, val slots: List<BentoSlot>, val songs: List<Song>) {
    val size = minOf(slots.size, songs.size)
}

// fromIds gives every old tile a stable identity, so its composable (and loaded cover) survives the shuffle.
private class BentoShuffle(
    val from: BentoBatch,
    val to: BentoBatch,
    start: Float,
    fromIds: List<Int>
) {
    val progress = Animatable(start)
    private val order =
        if (start < 1f) (0 until from.size).shuffled() else (0 until from.size).toList()

    // Old tile each new tile grows out of; reused when the new grid has more tiles.
    val sources = List(to.size) { if (order.isEmpty()) it else order[it % order.size] }

    // Old tiles with no new counterpart.
    val leftovers = order.drop(to.size)

    private val firstFreeId = (fromIds.maxOrNull() ?: -1) + 1
    val ids = List(to.size) {
        if (it < order.size) fromIds[order[it]] else firstFreeId + it
    }
    val leftoverIds = leftovers.map { fromIds[it] }
}

@Composable
internal fun ShufflingBentoGrid(
    batchId: Int,
    slots: List<BentoSlot>,
    songs: List<Song>,
    onSongClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val latest by rememberUpdatedState(BentoBatch(batchId, slots, songs))
    var shuffle by remember {
        val first = latest
        mutableStateOf(BentoShuffle(first, first, 1f, List(first.size) { it }))
    }

    LaunchedEffect(Unit) {
        // Not collectLatest: a quick second tap waits for the running shuffle, so tiles never jump.
        snapshotFlow { latest }.collect { next ->
            val current = shuffle.to
            if (next.id == current.id) {
                if (next.songs != current.songs) {
                    // Same batch with different songs: keep the ids, no animation.
                    val ids = List(next.size) { shuffle.ids.getOrNull(it) ?: ((shuffle.ids.maxOrNull() ?: -1) + 1 + it) }
                    shuffle = BentoShuffle(next, next, 1f, ids)
                }
                return@collect
            }
            next.songs.take(next.size).forEachIndexed { index, song ->
                context.imageLoader.enqueue(
                    ImageRequest.Builder(context)
                        .data(song.albumArtUri)
                        .size(bentoDecodePx(next.slots[index].span))
                        .build()
                )
            }
            val started = BentoShuffle(current, next, 0f, shuffle.ids)
            shuffle = started
            started.progress.animateTo(1f, tween(SHUFFLE_MILLIS, easing = LinearEasing))
        }
    }

    val state = shuffle
    BoxWithConstraints(modifier = modifier) {
        val gap = 7.dp
        val cell = (maxWidth - gap * 4) / 5f

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(cell * 5f + gap * 4)
        ) {
            // Leftovers and moving tiles share one keyed loop, otherwise Compose recreates them.
            val tiles = state.leftovers.indices.map { state.leftoverIds[it] to -(it + 1) } +
                List(state.to.size) { state.ids[it] to it }

            tiles.forEach { (id, position) ->
                key(id) {
                    val leaving = position < 0
                    val index = if (leaving) 0 else position
                    val old = if (leaving) state.leftovers[-position - 1] else state.sources[index]
                    val end = if (leaving) state.from.slots[old] else state.to.slots[index]
                    val begin = state.from.slots.getOrNull(old) ?: end
                    val swapped by remember(state, position) {
                        derivedStateOf { !leaving && state.progress.value >= SWAP_POINT }
                    }
                    val song = if (swapped) state.to.songs[index]
                        else state.from.songs.getOrNull(old) ?: state.to.songs[index]

                    BentoTile(
                        song = song,
                        span = if (swapped) end.span else begin.span,
                        onClick = { if (!leaving) onSongClick(index) },
                        modifier = Modifier
                            .zIndex(if (leaving) 0f else end.span.toFloat())
                            .layout { measurable, constraints ->
                                val t = if (leaving) 0f else ShuffleEasing.transform(
                                    ((state.progress.value - 0.2f) / 0.6f).coerceIn(0f, 1f)
                                )
                                val step = (cell + gap).toPx()
                                val beginSide = (cell * begin.span + gap * (begin.span - 1)).toPx()
                                val endSide = (cell * end.span + gap * (end.span - 1)).toPx()
                                val side = lerp(beginSide, endSide, t).roundToInt()
                                val placeable = measurable.measure(Constraints.fixed(side, side))
                                layout(constraints.maxWidth, side) {
                                    placeable.placeRelative(
                                        (lerp(begin.col.toFloat(), end.col.toFloat(), t) * step).roundToInt(),
                                        (lerp(begin.row.toFloat(), end.row.toFloat(), t) * step).roundToInt()
                                    )
                                }
                            }
                            .graphicsLayer {
                                if (leaving) {
                                    val t = (state.progress.value / FADE_OUT_END).coerceAtMost(1f)
                                    scaleX = 1f - t
                                    scaleY = 1f - t
                                    alpha = 1f - t
                                    rotationZ = 45f * t
                                } else {
                                    val shown = tileVisibility(state.progress.value)
                                    alpha = shown
                                    scaleX = lerp(0.82f, 1f, shown)
                                    scaleY = scaleX
                                }
                            }
                    )
                }
            }
        }
    }
}
