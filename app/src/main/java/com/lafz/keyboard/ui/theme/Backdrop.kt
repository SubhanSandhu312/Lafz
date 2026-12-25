package com.lafz.keyboard.ui.theme

import android.animation.ValueAnimator
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/** Time between two pictures of a moving look. Slow scenes need no more, and typing keeps the rest of every frame. */
private const val STEP_MS = 50L
private const val TAU = (2 * PI).toFloat()

/**
 * The picture behind the keys. It has a layer of its own, so a moving scene never makes the keys draw again.
 * It stands still when [moving] is off or when the phone is set to remove animations.
 */
@Composable
fun Backdrop(skin: Skin, modifier: Modifier = Modifier, moving: Boolean = true) {
    var time by remember(skin.id) { mutableFloatStateOf(STILL) }
    if (moving && skin.scene.moves && ValueAnimator.areAnimatorsEnabled()) LaunchedEffect(skin.id) {
        var last = withFrameNanos { it }
        while (true) {
            delay(STEP_MS)
            val now = withFrameNanos { it }
            // After a pause the scene goes on from where it stopped.
            time += ((now - last) / 1e9f).coerceAtMost(0.1f)
            last = now
        }
    }
    Spacer(
        modifier.graphicsLayer().clipToBounds().drawWithCache {
            val paint = painter(skin, size)
            onDrawBehind {
                drawRect(skin.bg)
                paint(if (skin.scene.moves) time else 0f)
            }
        },
    )
}

/** A moment at which every moving scene looks good as a still. */
private const val STILL = 3f

private class Dot(r: Random) {
    val x = r.nextFloat(); val y = r.nextFloat(); val size = r.nextFloat(); val phase = r.nextFloat(); val pace = 0.5f + r.nextFloat()
}

private fun dots(count: Int, seed: Int) = Random(seed).let { r -> List(count) { Dot(r) } }

/** Prepares brushes and shapes once per size and returns what has to be drawn for a moment in time. */
private fun painter(skin: Skin, size: Size): DrawScope.(Float) -> Unit {
    val t = skin.tints
    val w = size.width
    val h = size.height
    fun sky(vararg stops: Pair<Float, Color>) = Brush.verticalGradient(*stops, endY = h)
    return when (skin.scene) {
        Scene.Plain -> { _ -> }

        Scene.Orbs -> { _ ->
            drawCircle(t[0], w * 0.42f, Offset(w * 0.98f, h * 0.05f))
            drawCircle(t[1], w * 0.22f, Offset(w * 0.80f, h * 0.52f))
            drawCircle(t[2], w * 0.26f, Offset(w * 0.02f, h * 0.85f))
        }

        Scene.Beach -> {
            val back = sky(0f to t[0], 0.42f to t[1], 0.68f to t[2])
            val glow = Brush.radialGradient(listOf(t[3].copy(alpha = 0.75f), Color.Transparent), Offset(w * 0.68f, h * 0.62f), w * 0.38f)
            val sun = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(w * 0.68f, h * 0.62f), w * 0.13f)) }
            val palm = palm(w * 0.13f, h * 1.02f, h * 0.62f)
            val fronds = fronds(w * 0.13f + h * 0.085f, h * 0.40f, h * 0.26f);
            { _ ->
                drawRect(back)
                drawRect(glow)
                drawPath(sun, t[3])
                drawRect(t[4], Offset(0f, h * 0.70f), Size(w, h * 0.3f))
                // The sun's path on the water.
                for (i in 0 until 6) {
                    val half = w * (0.12f - i * 0.013f)
                    drawLine(t[3].copy(alpha = 0.65f - i * 0.09f), Offset(w * 0.68f - half, h * (0.735f + i * 0.042f)), Offset(w * 0.68f + half, h * (0.735f + i * 0.042f)), h * 0.010f, StrokeCap.Round)
                }
                drawPath(palm, Color(0xFF150C24))
                fronds.forEach { drawPath(it, Color(0xFF150C24)) }
            }
        }

        Scene.Mountains -> {
            val back = sky(0f to t[0], 0.7f to t[1])
            val far = ridge(w, h, 0.34f to 0.0f, 0.12f to 0.20f, 0.40f to 0.34f, 0.20f to 0.52f, 0.42f to 0.68f, 0.24f to 0.86f, 0.44f to 1f)
            val near = ridge(w, h, 0.66f to 0f, 0.44f to 0.16f, 0.72f to 0.36f, 0.48f to 0.60f, 0.70f to 0.78f, 0.52f to 0.94f, 0.58f to 1f)
            val hill = hills(w, h, 0.84f, 0.05f, 1.2f, 0.4f)
            // Snow is the ridge itself, cut off by a zigzag line.
            fun snow(ridge: Path, low: Float) = Path().apply { op(ridge, zigzag(w, h * low, h * 0.05f, 15), PathOperation.Intersect) }
            val caps = snow(far, 0.27f)
            val nearCaps = snow(near, 0.57f);
            { _ ->
                drawRect(back)
                drawPath(far, t[2]); drawPath(caps, Color.White)
                drawPath(near, t[3]); drawPath(nearCaps, Color.White.copy(alpha = 0.92f))
                drawPath(hill, t[4])
            }
        }

        Scene.Dunes -> {
            val back = sky(0f to t[0], 0.6f to t[1])
            val a = hills(w, h, 0.42f, 0.10f, 0.9f, 0.2f)
            val b = hills(w, h, 0.60f, 0.10f, 1.1f, 2.4f)
            val c = hills(w, h, 0.80f, 0.08f, 0.8f, 4.4f);
            { _ ->
                drawRect(back)
                drawCircle(t[4], w * 0.09f, Offset(w * 0.80f, h * 0.24f))
                drawPath(a, t[1]); drawPath(b, t[2]); drawPath(c, t[3])
            }
        }

        Scene.City -> {
            val back = sky(0f to t[0], 0.75f to t[1])
            val stars = dots(26, 4)
            val r = Random(11)
            fun row(count: Int, low: Float, high: Float) = List(count) { i -> androidx.compose.ui.geometry.Rect(w * i / count, h * (1f - low - r.nextFloat() * (high - low)), w * (i + 0.94f) / count, h) }
            val far = row(13, 0.36f, 0.66f)
            val near = row(9, 0.14f, 0.46f)
            val lights = near.flatMap { b ->
                val step = w * 0.026f
                buildList { var y = b.top + step; while (y < h) { var x = b.left + step * 0.8f; while (x < b.right - step * 0.6f) { if (r.nextFloat() < 0.42f) add(Offset(x, y)); x += step }; y += step * 1.15f } }
            };
            { _ ->
                drawRect(back)
                stars.forEach { drawCircle(Color.White.copy(alpha = 0.25f + it.size * 0.4f), w * (0.0014f + it.size * 0.0018f), Offset(it.x * w, it.y * h * 0.45f)) }
                drawCircle(t[4], w * 0.05f, Offset(w * 0.86f, h * 0.31f))
                far.forEach { drawRect(t[2], it.topLeft, it.size) }
                near.forEach { drawRect(t[3], it.topLeft, it.size) }
                lights.forEach { drawRect(t[4].copy(alpha = 0.8f), it, Size(w * 0.010f, w * 0.013f)) }
            }
        }

        Scene.Crescent -> {
            val back = sky(0f to t[0], 0.85f to t[1])
            val stars = dots(34, 8)
            val at = Offset(w * 0.80f, h * 0.41f)
            val r = w * 0.105f
            val moon = Path().apply {
                op(Path().apply { addOval(androidx.compose.ui.geometry.Rect(at, r)) }, Path().apply { addOval(androidx.compose.ui.geometry.Rect(at + Offset(r * 0.42f, -r * 0.24f), r * 0.86f)) }, PathOperation.Difference)
            }
            val glow = Brush.radialGradient(listOf(t[2].copy(alpha = 0.28f), Color.Transparent), at, r * 2.8f)
            val mosque = mosque(w, h);
            { _ ->
                drawRect(back)
                stars.forEach { drawCircle(t[2].copy(alpha = 0.3f + it.size * 0.5f), w * (0.0014f + it.size * 0.002f), Offset(it.x * w, it.y * h * 0.6f)) }
                drawRect(glow)
                drawPath(moon, t[2])
                drawPath(mosque, t[3])
            }
        }

        // Block print: stars in circles, set in a grid with small diamonds between them.
        Scene.Ajrak -> {
            val cell = w / 7
            val flower = burst(cell * 0.30f, cell * 0.15f, 8)
            val core = burst(cell * 0.13f, cell * 0.075f, 8)
            val gem = burst(cell * 0.13f, cell * 0.075f, 4);
            { _ ->
                var y = cell * 0.2f
                while (y < h + cell) {
                    for (i in 0..7) translate(i * cell, y) {
                        drawCircle(t[1], cell * 0.42f, Offset.Zero)
                        drawCircle(t[2].copy(alpha = 0.75f), cell * 0.42f, Offset.Zero, style = Stroke(cell * 0.030f))
                        for (k in 0 until 16) drawCircle(t[2].copy(alpha = 0.75f), cell * 0.017f, Offset(cos(TAU * k / 16) * cell * 0.36f, sin(TAU * k / 16) * cell * 0.36f))
                        drawPath(flower, t[2].copy(alpha = 0.85f)); drawPath(core, t[3])
                        translate(cell / 2, cell / 2) { drawPath(gem, t[2].copy(alpha = 0.75f)) }
                    }
                    y += cell
                }
            }
        }

        // Painted panels of a truck: big flowers, leaves and a scalloped border.
        Scene.Truck -> {
            val petals = List(8) { i -> petal(w * 0.115f, w * 0.05f, TAU * i / 8) }
            val leaves = List(6) { i -> petal(w * 0.18f, w * 0.045f, TAU * (i + 0.5f) / 6) }
            val spots = listOf(Offset(w * 0.12f, h * 0.30f), Offset(w * 0.52f, h * 0.60f), Offset(w * 0.92f, h * 0.24f), Offset(w * 0.10f, h * 0.94f), Offset(w * 0.93f, h * 0.90f));
            { _ ->
                spots.forEachIndexed { n, at ->
                    translate(at.x, at.y) {
                        leaves.forEach { drawPath(it, t[3]) }
                        petals.forEachIndexed { i, p -> drawPath(p, if ((i + n) % 2 == 0) t[1] else t[4]) }
                        drawCircle(t[2], w * 0.032f, Offset.Zero)
                        drawCircle(t[1], w * 0.014f, Offset.Zero)
                    }
                }
                val bump = w / 26
                for (i in 0..26) {
                    drawCircle(t[2], bump * 0.52f, Offset(i * bump, 0f))
                    drawCircle(t[1], bump * 0.26f, Offset(i * bump, 0f))
                }
            }
        }

        Scene.Stars -> {
            val back = sky(0f to t[0], 1f to t[1])
            val stars = dots(70, 21);
            { s ->
                drawRect(back)
                stars.forEach {
                    val glow = 0.35f + 0.65f * (0.5f + 0.5f * sin(s * it.pace * 1.4f + it.phase * TAU))
                    drawCircle((if (it.size > 0.7f) t[3] else t[2]).copy(alpha = glow * 0.9f), w * (0.0016f + it.size * it.size * 0.0042f), Offset(it.x * w, it.y * h))
                }
                // One shooting star every seven seconds.
                val run = (s % 7f) / 0.9f
                if (run < 1f) {
                    val head = Offset(w * (0.15f + run * 0.7f), h * (0.08f + run * 0.36f))
                    val tail = head - Offset(w * 0.14f, h * 0.075f)
                    drawLine(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 1f - run * 0.6f)), tail, head), tail, head, w * 0.004f, StrokeCap.Round)
                }
            }
        }

        Scene.Rain -> {
            val back = sky(0f to t[0], 1f to t[1])
            val drops = dots(64, 5);
            { s ->
                drawRect(back)
                drops.forEach {
                    val y = ((it.y + s * (0.55f + it.pace * 0.35f)) % 1.15f) * h
                    val x = it.x * w * 1.1f - y * 0.10f
                    val long = h * (0.035f + it.size * 0.05f)
                    drawLine(t[2].copy(alpha = 0.18f + it.size * 0.42f), Offset(x, y), Offset(x - long * 0.10f, y + long), w * (0.0022f + it.size * 0.0022f), StrokeCap.Round)
                }
            }
        }

        Scene.Snow -> {
            val back = sky(0f to t[0], 1f to t[1])
            val flakes = dots(56, 9)
            val drift = hills(w, h, 0.93f, 0.025f, 1.3f, 0.6f);
            { s ->
                drawRect(back)
                flakes.forEach {
                    val y = ((it.y + s * 0.045f * it.pace * (0.6f + it.size)) % 1.05f) * h
                    val x = it.x * w + sin(s * 0.7f * it.pace + it.phase * TAU) * w * 0.018f
                    drawCircle(t[2].copy(alpha = 0.45f + it.size * 0.5f), w * (0.0025f + it.size * 0.0065f), Offset(x, y))
                }
                drawPath(drift, t[2].copy(alpha = 0.92f))
            }
        }

        Scene.Fireflies -> {
            val back = sky(0f to t[0], 1f to t[1])
            val flies = dots(22, 17)
            val grass = grass(w, h);
            { s ->
                drawRect(back)
                drawPath(grass, Color(0xFF05100A))
                flies.forEach {
                    val at = Offset(
                        (it.x + 0.05f * sin(s * 0.35f * it.pace + it.phase * TAU)) * w,
                        (it.y + 0.07f * cos(s * 0.28f * it.pace + it.phase * 9f)) * h,
                    )
                    val glow = max(0f, sin(s * 1.1f * it.pace + it.phase * TAU))
                    val r = w * (0.004f + it.size * 0.004f)
                    drawCircle(t[2].copy(alpha = 0.10f * glow), r * 5f, at)
                    drawCircle(t[2].copy(alpha = 0.22f * glow), r * 2.6f, at)
                    drawCircle(t[2].copy(alpha = 0.25f + 0.75f * glow), r, at)
                }
            }
        }

        Scene.Aurora -> {
            val stars = dots(30, 3)
            val lane = Path()
            val fades = (1..3).map { Brush.verticalGradient(0f to Color.Transparent, 0.35f to t[it].copy(alpha = 0.34f), 1f to Color.Transparent, startY = h * (0.02f + it * 0.06f), endY = h * (0.62f + it * 0.10f)) };
            { s ->
                drawRect(t[0])
                stars.forEach { drawCircle(Color.White.copy(alpha = 0.2f + it.size * 0.4f), w * 0.0022f, Offset(it.x * w, it.y * h)) }
                fades.forEachIndexed { n, brush ->
                    // A curtain between two slow waves.
                    lane.rewind()
                    fun edge(x: Float, base: Float, deep: Float) = h * (base + deep * sin(x * 4.2f + s * (0.22f + n * 0.07f) + n * 2.1f) + deep * 0.5f * sin(x * 9f - s * 0.31f + n))
                    for (i in 0..24) { val x = i / 24f; if (i == 0) lane.moveTo(0f, edge(x, 0.10f + n * 0.07f, 0.07f)) else lane.lineTo(x * w, edge(x, 0.10f + n * 0.07f, 0.07f)) }
                    for (i in 24 downTo 0) { val x = i / 24f; lane.lineTo(x * w, edge(x + 0.3f, 0.60f + n * 0.09f, 0.09f)) }
                    lane.close()
                    drawPath(lane, brush, blendMode = BlendMode.Plus)
                }
            }
        }

        Scene.Sea -> {
            val back = sky(0f to t[0], 1f to t[1])
            val bubbles = dots(20, 13)
            val wave = Path();
            { s ->
                drawRect(back)
                for (n in 0 until 3) {
                    wave.rewind()
                    wave.moveTo(0f, h)
                    for (i in 0..28) { val x = i / 28f; wave.lineTo(x * w, h * (0.36f + n * 0.21f + 0.030f * sin(x * (7f + n * 1.6f) + s * (0.55f + n * 0.16f) + n * 1.9f))) }
                    wave.lineTo(w, h); wave.close()
                    drawPath(wave, t[n + 1].copy(alpha = 0.50f))
                }
                bubbles.forEach {
                    val up = (it.y + s * 0.05f * it.pace) % 1f
                    drawCircle(Color.White.copy(alpha = 0.30f * (1f - up)), w * (0.004f + it.size * 0.008f), Offset(it.x * w + sin(s * it.pace + it.phase * TAU) * w * 0.01f, h * (1f - up)), style = Stroke(w * 0.002f))
                }
            }
        }

        Scene.Petals -> {
            val back = sky(0f to t[0], 1f to t[1])
            val falling = dots(26, 31)
            val leaf = petal(w * 0.034f, w * 0.014f, 0f);
            { s ->
                drawRect(back)
                falling.forEach {
                    val y = ((it.y + s * 0.05f * it.pace) % 1.1f - 0.05f) * h
                    val x = ((it.x + s * 0.018f * it.pace) % 1.1f - 0.05f) * w + sin(s * 0.9f * it.pace + it.phase * TAU) * w * 0.02f
                    translate(x, y) { rotate((it.phase * 360f + s * 40f * (it.pace - 1f)), Offset.Zero) { drawPath(leaf, (if (it.size > 0.5f) t[2] else t[3]).copy(alpha = 0.55f + it.size * 0.4f)) } }
                }
            }
        }
    }
}

// region shapes

private fun ridge(w: Float, h: Float, vararg points: Pair<Float, Float>) = Path().apply {
    moveTo(0f, h)
    points.forEach { (y, x) -> lineTo(x * w, y * h) }
    lineTo(w, h); close()
}

private fun zigzag(w: Float, y: Float, deep: Float, count: Int) = Path().apply {
    moveTo(0f, 0f); lineTo(0f, y)
    for (i in 1..count) lineTo(w * i / count, y + if (i % 2 == 0) 0f else deep)
    lineTo(w, 0f); close()
}

private fun hills(w: Float, h: Float, base: Float, deep: Float, waves: Float, shift: Float) = Path().apply {
    moveTo(0f, h)
    for (i in 0..40) { val x = i / 40f; lineTo(x * w, h * (base + deep * sin(x * waves * TAU + shift))) }
    lineTo(w, h); close()
}

private fun burst(outer: Float, inner: Float, points: Int) = Path().apply {
    for (i in 0 until points * 2) {
        val r = if (i % 2 == 0) outer else inner
        val a = TAU * i / (points * 2) - TAU / 4
        if (i == 0) moveTo(cos(a) * r, sin(a) * r) else lineTo(cos(a) * r, sin(a) * r)
    }
    close()
}

/** A petal that starts at the origin and points along [angle]. */
private fun petal(long: Float, wide: Float, angle: Float) = Path().apply {
    fun at(x: Float, y: Float) = Offset(x * cos(angle) - y * sin(angle), x * sin(angle) + y * cos(angle))
    val tip = at(long, 0f)
    val a = at(long * 0.55f, wide * 1.3f)
    val b = at(long * 0.55f, -wide * 1.3f)
    moveTo(0f, 0f); quadraticTo(a.x, a.y, tip.x, tip.y); quadraticTo(b.x, b.y, 0f, 0f); close()
}

private fun palm(x: Float, y: Float, tall: Float) = Path().apply {
    val lean = tall * 0.137f
    moveTo(x - tall * 0.03f, y); quadraticTo(x - tall * 0.02f, y - tall * 0.55f, x + lean - tall * 0.012f, y - tall)
    lineTo(x + lean + tall * 0.018f, y - tall); quadraticTo(x + tall * 0.05f, y - tall * 0.5f, x + tall * 0.04f, y); close()
}

private fun fronds(x: Float, y: Float, long: Float) = listOf(-0.42f, -0.30f, -0.17f, -0.04f, 0.06f, 0.42f, 0.55f).map { turn ->
    val a = turn * TAU
    Path().apply {
        val end = Offset(x + cos(a) * long, y + sin(a) * long + long * 0.35f)
        val mid = Offset(x + cos(a) * long * 0.6f, y + sin(a) * long * 0.75f - long * 0.12f)
        moveTo(x, y); quadraticTo(mid.x, mid.y, end.x, end.y); quadraticTo(mid.x, mid.y + long * 0.24f, x, y); close()
    }
}

private fun mosque(w: Float, h: Float) = Path().apply {
    fun box(l: Float, t: Float, r: Float) = addRect(androidx.compose.ui.geometry.Rect(l * w, t * h, r * w, h))
    fun dome(x: Float, y: Float, r: Float) {
        moveTo((x - r) * w, y * h)
        cubicTo((x - r * 1.25f) * w, y * h - r * w * 0.9f, (x - r * 0.35f) * w, y * h - r * w * 1.2f, x * w, y * h - r * w * 1.75f)
        cubicTo((x + r * 0.35f) * w, y * h - r * w * 1.2f, (x + r * 1.25f) * w, y * h - r * w * 0.9f, (x + r) * w, y * h)
        close()
    }
    box(0.14f, 0.80f, 0.66f); box(0f, 0.92f, 1f)
    dome(0.40f, 0.80f, 0.115f); dome(0.225f, 0.80f, 0.055f); dome(0.575f, 0.80f, 0.055f)
    for (x in listOf(0.085f, 0.715f)) { box(x - 0.013f, 0.50f, x + 0.013f); box(x - 0.024f, 0.60f, x + 0.024f); dome(x, 0.50f, 0.018f) }
}

private fun grass(w: Float, h: Float) = Path().apply {
    val r = Random(2)
    moveTo(0f, h)
    for (i in 0..46) {
        val x = w * i / 46
        lineTo(x, h * 0.95f); lineTo(x + w * (r.nextFloat() - 0.5f) * 0.03f, h * (0.80f + r.nextFloat() * 0.12f)); lineTo(x + w * 0.012f, h * 0.95f)
    }
    lineTo(w, h); close()
}
// endregion
