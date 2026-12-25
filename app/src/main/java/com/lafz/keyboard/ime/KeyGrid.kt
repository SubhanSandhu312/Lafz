package com.lafz.keyboard.ime

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.composables.icons.lucide.ArrowBigUp
import com.composables.icons.lucide.ArrowBigUpDash
import com.composables.icons.lucide.CornerDownLeft
import com.composables.icons.lucide.Delete
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Send
import com.composables.icons.lucide.Smile
import com.lafz.keyboard.engine.Tap
import com.lafz.keyboard.ui.theme.LocalBodyFont
import com.lafz.keyboard.ui.theme.LocalSkin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

internal class Placed(val id: Int, val key: Key, val rect: Rect)

private class Touch(var spot: Placed, val down: Offset) {
    var job: Job? = null
    var popup = false
    var spent = false
    val first = spot
    var cursorX = down.x
    /** Words under the slide: those the finger has passed, and those added while it rests at the far left. */
    var words = 0
    var extra = 0
    var far = 0f
    var atEdge = false
    var sliding = false
}

private const val WORD_DP = 24f
private val CEILING = (-48).dp

/**
 * Words highlighted when the finger is [dp] past the start of a slide. Moving back takes words off again.
 * A small dead zone around each step keeps the highlight still under a trembling finger.
 */
fun slideWords(dp: Float, now: Int): Int {
    val raw = dp / WORD_DP + 1
    return when {
        raw >= now + 1 -> raw.toInt()
        raw < now - 0.35f -> (raw + 0.35f).toInt()
        else -> now
    }.coerceAtLeast(0)
}

/**
 * The keys. One pointer handler covers the whole grid, so fast two-thumb typing never drops a letter
 * and a touch between two keys goes to the nearest one.
 */
@Composable
fun KeyGrid(
    rows: List<List<Key>>,
    shift: Shift,
    upper: Boolean,
    rowHeight: Dp,
    onKey: (Key) -> Unit,
    onText: (String) -> Unit,
    onCursor: (Int) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    onHold: () -> Unit = {},
    onMark: (Int) -> Unit = {},
    onWipeEnd: () -> Unit = {},
    board: Board = Board(),
    /** The enlarged letter above the finger. */
    popups: Boolean = true,
    /** Told where a letter was touched, just before the letter is typed. */
    onTouch: ((Tap) -> Unit)? = null,
) {
    val skin = LocalSkin.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 3.dp)) {
        val width = with(density) { maxWidth.toPx() }
        val height = with(density) { rowHeight.toPx() }
        val placed = remember(rows, width, height) { place(rows, width, height) }
        val spots by rememberUpdatedState(placed)
        val reach by rememberUpdatedState(board.reach)
        val touched by rememberUpdatedState(onTouch)
        val press by rememberUpdatedState(onKey)
        val text by rememberUpdatedState(onText)
        val cursor by rememberUpdatedState(onCursor)
        val tap by rememberUpdatedState(onTap)
        val hold by rememberUpdatedState(onHold)
        val mark by rememberUpdatedState(onMark)
        val wipeEnd by rememberUpdatedState(onWipeEnd)
        val wide by rememberUpdatedState(width)

        val held = remember { mutableStateMapOf<PointerId, Placed>() }
        var popup by remember { mutableStateOf<Placed?>(null) }
        var pick by remember { mutableIntStateOf(0) }
        val step = with(density) { 9.dp.toPx() }
        val cell = with(density) { 42.dp.toPx() }

        Box(
            Modifier
                .fillMaxWidth()
                .height(rowHeight * rows.size)
                .pointerInput(Unit) {
                    val touches = LinkedHashMap<PointerId, Touch>()

                    fun finish(id: PointerId) {
                        val touch = touches.remove(id) ?: return
                        touch.job?.cancel()
                        held.remove(id)
                        if (touch.popup) {
                            popup = null
                            text(touch.spot.key.alt.getOrNull(pick)?.toString() ?: touch.spot.key.text)
                        } else if (touch.spent && touch.spot.key.act == Act.Delete) wipeEnd()
                        else if (!touch.spent) {
                            val key = touch.spot.key
                            // Only a plain tap says something about aim. A finger that slid to another key does not.
                            if (key.act == null || key.act == Act.Space) touched?.invoke(if (touch.spot === touch.first) tapAt(spots, touch.spot, touch.down) else Tap(key.id))
                            press(key)
                        }
                    }

                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            for (change in event.changes) {
                                if (change.changedToDown()) {
                                    // A new finger settles the previous one, which keeps letters in order.
                                    touches.keys.toList().forEach(::finish)
                                    val spot = aimed(spots, change.position, reach) ?: continue
                                    val touch = Touch(spot, change.position)
                                    touches[change.id] = touch
                                    held[change.id] = spot
                                    tap()
                                    touch.job = scope.launch {
                                        delay(340)
                                        if (touch.spot.key.act == Act.Delete) {
                                            touch.spent = true
                                            hold()
                                            var wait = 90L
                                            while (true) { press(touch.spot.key); delay(wait); wait = maxOf(32L, wait - 6) }
                                        } else if (touch.spot.key.alt.isNotEmpty()) {
                                            touch.popup = true
                                            pick = 0
                                            popup = touch.spot
                                            tap()
                                        }
                                    }
                                    change.consume()
                                } else if (change.changedToUp()) {
                                    finish(change.id)
                                    change.consume()
                                } else {
                                    val touch = touches[change.id] ?: continue
                                    val key = touch.spot.key
                                    if (touch.popup) {
                                        val start = altStart(touch.spot, key.alt.length, cell, wide)
                                        pick = ((change.position.x - start) / cell).toInt().coerceIn(0, key.alt.length - 1)
                                    } else if (key.act == Act.Delete) {
                                        // Slide left to highlight words, back right to let them go, lift to delete.
                                        val past = touch.down.x - change.position.x - step * 1.5f
                                        if (past > 0 && !touch.sliding) {
                                            touch.sliding = true
                                            touch.spent = true
                                            touch.job?.cancel()
                                            touch.job = scope.launch {
                                                // Resting at the far left keeps going, for text longer than the keyboard is wide.
                                                while (true) {
                                                    delay(110)
                                                    if (touch.atEdge) { touch.extra++; mark(touch.words + touch.extra) }
                                                }
                                            }
                                        }
                                        if (touch.sliding) {
                                            touch.words = slideWords(past / density.density, touch.words)
                                            touch.atEdge = change.position.x < cell
                                            if (touch.atEdge) touch.far = past
                                            // Words added at the edge fade out evenly on the way back.
                                            val kept = if (touch.far > 0) (touch.extra * (past / touch.far).coerceIn(0f, 1f)).roundToInt() else 0
                                            mark(touch.words + kept)
                                        }
                                    } else if (key.act == Act.Space) {
                                        if (touch.spent || abs(change.position.x - touch.down.x) > step * 2) {
                                            touch.spent = true
                                            val moves = ((change.position.x - touch.cursorX) / step).toInt()
                                            if (moves != 0) { cursor(moves); touch.cursorX += moves * step }
                                        }
                                    } else if (key.act == null) {
                                        val now = nearest(spots, change.position)
                                        if (now != null && now.id != touch.spot.id && now.key.act == null && !touch.spot.rect.inflate(step).contains(change.position)) {
                                            touch.spot = now
                                            held[change.id] = now
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
        ) {
            placed.forEach { spot ->
                key(spot.id) {
                    // Read inside each key, so a press redraws that key and not the whole board.
                    val down = remember(spot) { derivedStateOf { held.values.any { it.id == spot.id } } }
                    KeyCap(spot, down, shift, upper, board, onKey)
                }
            }

            if (popups) Previews(held, popup, width, height, rowHeight, shift, upper)

            val ceiling = with(density) { CEILING.toPx() }
            popup?.let { spot ->
                val alts = spot.key.alt
                Row(
                    Modifier
                        .offset { IntOffset(altStart(spot, alts.length, cell, width).roundToInt(), (spot.rect.top - height * 1.05f).coerceAtLeast(ceiling).roundToInt()) }
                        .shadow(8.dp, RoundedCornerShape(14.dp))
                        .background(skin.panel, RoundedCornerShape(14.dp)),
                ) {
                    alts.forEachIndexed { i, c ->
                        Box(
                            Modifier.width(42.dp).height(rowHeight).padding(3.dp)
                                .background(if (i == pick) skin.accent else skin.panel, RoundedCornerShape(11.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(face("$c", shift, upper), color = if (i == pick) skin.onAccent else skin.text, fontSize = 21.sp, fontWeight = FontWeight(500))
                        }
                    }
                }
            }
        }
    }
}

/** The enlarged letter above each finger. */
@Composable
private fun Previews(held: Map<PointerId, Placed>, popup: Placed?, width: Float, height: Float, rowHeight: Dp, shift: Shift, upper: Boolean) {
    val skin = LocalSkin.current
    val density = LocalDensity.current
    // The window ends at the top of the suggestion strip, so pop-ups must not rise past it.
    val ceiling = with(density) { CEILING.toPx() }
    held.values.filter { it.key.act == null && it.id != popup?.id }.forEach { spot ->
        val w = with(density) { maxOf(spot.rect.width, 40.dp.toPx()) }
        Box(
            Modifier
                .offset { IntOffset((spot.rect.center.x - w / 2).coerceIn(0f, width - w).roundToInt(), (spot.rect.top - height * 0.98f).coerceAtLeast(ceiling).roundToInt()) }
                .size(with(density) { w.toDp() }, rowHeight * 0.95f)
                .shadow(6.dp, RoundedCornerShape(12.dp))
                .background(skin.accent, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(face(spot.key.text, shift, upper), color = skin.onAccent, fontSize = 27.sp, fontWeight = FontWeight(600), fontFamily = LocalBodyFont.current)
        }
    }
}

@Composable
private fun KeyCap(spot: Placed, pressed: State<Boolean>, shift: Shift, upper: Boolean, board: Board, onKey: (Key) -> Unit) {
    val skin = LocalSkin.current
    val density = LocalDensity.current
    val key = spot.key
    val down by pressed
    val scale by animateFloatAsState(if (down) 0.93f else 1f, spring(dampingRatio = 0.6f, stiffness = 1400f), label = "press")
    val strong = key.act == Act.Enter || (key.act == Act.Shift && shift != Shift.Off)
    val fill = when {
        strong -> skin.accent
        key.act == null || key.act == Act.Space -> skin.key
        else -> skin.fnKey
    }
    val tint = if (strong) skin.onAccent else skin.text
    val shape = RoundedCornerShape(board.round.dp)
    val size = board.letters
    val name = describe(key)
    Box(
        Modifier
            .offset { IntOffset(spot.rect.left.roundToInt(), spot.rect.top.roundToInt()) }
            .size(with(density) { spot.rect.width.toDp() }, with(density) { spot.rect.height.toDp() })
            .padding(horizontal = board.gap.dp, vertical = (board.gap * 1.6f).dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (skin.dark) Modifier else Modifier.shadow(1.dp, shape))
            .background(fill, shape)
            .clearAndSetSemantics {
                contentDescription = name
                role = Role.Button
                onClick { onKey(key); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (down && key.act != null) Box(Modifier.matchParentSize().background(tint.copy(alpha = 0.12f), shape))
        val icon = icon(key, shift)
        when {
            icon != null -> Icon(icon, null, Modifier.size(21.dp * size), tint)
            key.act == Act.Space -> Text(key.text, color = skin.soft, fontSize = 13.sp * size, fontFamily = LocalBodyFont.current, fontWeight = FontWeight(500), maxLines = 1)
            key.act != null -> Text(
                when (key.act) { Act.Symbols -> "?123"; Act.MoreSymbols -> "=\\<"; Act.Letters -> "ABC"; else -> key.text },
                color = tint, fontSize = 14.sp * size, fontWeight = FontWeight(600), fontFamily = LocalBodyFont.current, maxLines = 1,
            )
            else -> {
                key.alt.firstOrNull()?.takeIf { !upper || it.isDigit() }?.let {
                    Text("$it", Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 5.dp), color = skin.soft, fontSize = 10.sp, lineHeight = 12.sp, fontFamily = LocalBodyFont.current)
                }
                Text(face(key.text, shift, upper), color = tint, fontSize = (if (upper) 22.sp else 21.sp) * size, fontWeight = FontWeight(500), fontFamily = LocalBodyFont.current)
            }
        }
    }
}

private fun face(text: String, shift: Shift, upper: Boolean) = if (upper && shift != Shift.Off) text.uppercase() else text

private fun icon(key: Key, shift: Shift): ImageVector? = when (key.act) {
    Act.Shift -> if (shift == Shift.Lock) Lucide.ArrowBigUpDash else Lucide.ArrowBigUp
    Act.Delete -> Lucide.Delete
    Act.Emoji -> Lucide.Smile
    Act.Language -> Lucide.Globe
    Act.Enter -> when (key.text) { "Send" -> Lucide.Send; "Search" -> Lucide.Search; "" -> Lucide.CornerDownLeft; else -> null }
    else -> null
}

private fun describe(key: Key) = when (key.act) {
    null -> key.text
    Act.Shift -> "Shift"
    Act.Delete -> "Delete"
    Act.Enter -> key.text.ifEmpty { "New line" }
    Act.Space -> "Space"
    Act.Symbols -> "Symbols"
    Act.MoreSymbols -> "More symbols"
    Act.Letters -> "Letters"
    Act.Emoji -> "Emoji"
    Act.Language -> "Change language"
    Act.Ai -> "AI"
}

internal fun place(rows: List<List<Key>>, width: Float, height: Float): List<Placed> = buildList {
    var id = 0
    rows.forEachIndexed { r, row ->
        // The row keeps its length when keys grow or shrink: the others make room.
        val span = width * minOf(row.sumOf { it.width.toDouble() }.toFloat() / 10f, 1f)
        val unit = span / row.sumOf { (it.width * it.grow).toDouble() }.toFloat()
        var x = (width - span) / 2
        row.forEach { key ->
            val w = key.width * key.grow * unit
            add(Placed(id++, key, Rect(x, r * height, x + w, (r + 1) * height)))
            x += w
        }
    }
}

private fun nearest(spots: List<Placed>, at: Offset): Placed? {
    val row = spots.filter { at.y >= it.rect.top && at.y < it.rect.bottom }.ifEmpty { if (at.y < 0) spots.filter { it.rect.top == 0f } else return null }
    return row.minByOrNull { if (at.x < it.rect.left) it.rect.left - at.x else if (at.x > it.rect.right) at.x - it.rect.right else 0f }
}

/** The key for a touch, with the learned borders: a touch close to an edge may belong to the key beside it. */
private fun aimed(spots: List<Placed>, at: Offset, reach: Map<String, Float>): Placed? {
    val hit = nearest(spots, at) ?: return null
    if (reach.isEmpty() || hit.key.act != null && hit.key.act != Act.Space) return hit
    return spots.mapNotNull { other ->
        val far = reach["${hit.key.id}>${other.key.id}"] ?: return@mapNotNull null
        val side = sideOf(hit.rect, other.rect) ?: return@mapNotNull null
        (far - depth(at, hit.rect, other.rect, side)).takeIf { it > 0 }?.let { other to it }
    }.maxByOrNull { it.second }?.first ?: hit
}

/** How close a touch came to each letter around it. */
private fun tapAt(spots: List<Placed>, spot: Placed, at: Offset) = Tap(spot.key.id, buildMap {
    spots.forEach { other ->
        if (other.key.act == null || other.key.act == Act.Space) sideOf(spot.rect, other.rect)?.let { put(other.key.id, Tap.step(depth(at, spot.rect, other.rect, it))) }
    }
})

private fun altStart(spot: Placed, count: Int, cell: Float, width: Float) = (spot.rect.center.x - cell / 2).coerceIn(0f, maxOf(0f, width - cell * count))

/**
 * The keyboard as something to arrange. Tap a key to choose it, or drag it onto another key to swap the two.
 * It draws the real keys, so what is seen here is what will be typed on.
 */
@Composable
fun KeyArranger(rows: List<List<Key>>, upper: Boolean, rowHeight: Dp, board: Board, chosen: String?, onChoose: (String) -> Unit, onSwap: (String, String) -> Unit) {
    val skin = LocalSkin.current
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 3.dp)) {
        val width = with(density) { maxWidth.toPx() }
        val height = with(density) { rowHeight.toPx() }
        val placed = remember(rows, width, height) { place(rows, width, height) }
        val spots by rememberUpdatedState(placed)
        val choose by rememberUpdatedState(onChoose)
        val swap by rememberUpdatedState(onSwap)
        var carried by remember { mutableStateOf<Placed?>(null) }
        var moved by remember { mutableStateOf(Offset.Zero) }
        var over by remember { mutableStateOf<Placed?>(null) }
        var down by remember { mutableStateOf(Offset.Zero) }
        val still = remember { mutableStateOf(false) }
        Box(
            Modifier.fillMaxWidth().height(rowHeight * rows.size)
                .pointerInput(Unit) { detectTapGestures(onPress = { down = it }) { at -> nearest(spots, at)?.let { choose(it.key.id) } } }
                .pointerInput(Unit) {
                    fun drop() { carried = null; over = null; moved = Offset.Zero }
                    detectDragGestures(
                        // A quick finger is already over another key when the drag is noticed, so the key is taken from where it went down.
                        onDragStart = { at -> moved = at - down; carried = nearest(spots, down)?.also { choose(it.key.id) } },
                        onDragEnd = { val from = carried; val to = over; drop(); if (from != null && to != null && from.key.id != to.key.id) swap(from.key.id, to.key.id) },
                        onDragCancel = ::drop,
                    ) { change, step ->
                        change.consume()
                        moved += step
                        over = nearest(spots, change.position)
                    }
                },
        ) {
            placed.forEach { spot ->
                key(spot.key.id) {
                    val lifted = carried?.key?.id == spot.key.id
                    Box(if (lifted) Modifier.zIndex(2f).offset { IntOffset(moved.x.roundToInt(), moved.y.roundToInt()) }.graphicsLayer { alpha = 0.9f } else Modifier) {
                        KeyCap(spot, still, Shift.Off, upper, board) { choose(it.id) }
                    }
                    if (chosen == spot.key.id && !lifted || over?.key?.id == spot.key.id && carried != null && !lifted) Box(
                        Modifier.offset { IntOffset(spot.rect.left.roundToInt(), spot.rect.top.roundToInt()) }
                            .size(with(density) { spot.rect.width.toDp() }, with(density) { spot.rect.height.toDp() })
                            .padding(horizontal = (board.gap - 0.5f).coerceAtLeast(0f).dp, vertical = (board.gap * 1.6f - 0.5f).coerceAtLeast(0f).dp)
                            .border(2.5.dp, skin.accentText(), RoundedCornerShape(board.round.dp)),
                    )
                }
            }
        }
    }
}
