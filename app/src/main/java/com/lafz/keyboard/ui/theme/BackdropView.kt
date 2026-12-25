package com.lafz.keyboard.ui.theme

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val TAU = (2 * PI).toFloat()

/**
 * The picture behind the keys. It is a view of its own, so a moving scene never makes the keys draw again.
 * It stands still when [moving] is off or when the phone is set to remove animations.
 */
class BackdropView(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    var skin: Skin = skins[0]
        set(value) {
            if (value == field) return
            field = value
            picture = null
            invalidate()
        }
    var moving = true
        set(value) {
            field = value
            invalidate()
        }

    private var picture: Picture? = null

    /** Seconds since the scene began. At 3 seconds every scene looks good as a still. */
    private var time = 3f
    private var lastFrame = 0L

    /** Its height is the one of the box it lies in, so it never asks for space itself. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(heightMeasureSpec) else 0
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        picture = null
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0) return
        val now = System.nanoTime()
        // After a pause the scene goes on from where it stopped.
        if (lastFrame != 0L) time += min((now - lastFrame) / 1e9f, 0.1f)
        lastFrame = now

        val ready = picture ?: Picture(skin, width.toFloat(), height.toFloat())
        picture = ready
        canvas.clipRect(0, 0, width, height)
        ready.draw(canvas, time)

        // Slow scenes need only 20 pictures a second.
        if (moving && skin.scene.moves && ValueAnimator.areAnimatorsEnabled()) postInvalidateDelayed(50) else lastFrame = 0
    }
}

/** Draws one look with circles, lines and shapes. [w] and [h] are its size, so every place is a share of them. */
class Picture(private val skin: Skin, private val w: Float, private val h: Float) {
    private val t = skin.tints
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private lateinit var canvas: Canvas

    private class Dot(random: Random) {
        val x = random.nextFloat()
        val y = random.nextFloat()
        val size = random.nextFloat()
        val phase = random.nextFloat()
        val pace = 0.5f + random.nextFloat()
    }

    /** The same seed always gives the same places. */
    private fun dots(count: Int, seed: Int): List<Dot> {
        val random = Random(seed)
        return List(count) { Dot(random) }
    }

    private val dots = when (skin.scene) {
        Scene.City -> dots(26, 4)
        Scene.Crescent -> dots(34, 8)
        Scene.Stars -> dots(70, 21)
        Scene.Rain -> dots(64, 5)
        Scene.Snow -> dots(56, 9)
        Scene.Fireflies -> dots(22, 17)
        Scene.Aurora -> dots(30, 3)
        Scene.Sea -> dots(20, 13)
        Scene.Petals -> dots(26, 31)
        else -> emptyList()
    }
    private val grass by lazy { grass(w, h) }
    private val petal by lazy { petal(w * 0.034f, w * 0.014f, 0f) }
    private val wave = Path()

    fun draw(to: Canvas, time: Float) {
        canvas = to
        canvas.drawColor(skin.bg)
        when (skin.scene) {
            Scene.Plain -> {}
            Scene.Orbs -> orbs()
            Scene.Beach -> beach()
            Scene.Mountains -> mountains()
            Scene.Dunes -> dunes()
            Scene.City -> city()
            Scene.Crescent -> crescent()
            Scene.Ajrak -> ajrak()
            Scene.Truck -> truck()
            Scene.Stars -> stars(time)
            Scene.Rain -> rain(time)
            Scene.Snow -> snow(time)
            Scene.Fireflies -> fireflies(time)
            Scene.Aurora -> aurora(time)
            Scene.Sea -> sea(time)
            Scene.Petals -> petals(time)
        }
    }

    // The brushes

    private fun circle(color: Int, radius: Float, x: Float, y: Float) {
        paint.color = color
        canvas.drawCircle(x, y, radius, paint)
    }

    private fun ring(color: Int, radius: Float, x: Float, y: Float, thick: Float) {
        paint.color = color
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = thick
        canvas.drawCircle(x, y, radius, paint)
        paint.style = Paint.Style.FILL
    }

    private fun rect(color: Int, left: Float, top: Float, right: Float, bottom: Float) {
        paint.color = color
        canvas.drawRect(left, top, right, bottom, paint)
    }

    private fun line(color: Int, x1: Float, y1: Float, x2: Float, y2: Float, thick: Float) {
        paint.color = color
        paint.strokeWidth = thick
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(x1, y1, x2, y2, paint)
    }

    private fun shape(color: Int, path: Path) {
        paint.color = color
        canvas.drawPath(path, paint)
    }

    /** Fills everything with colours that flow into each other from top to bottom. [stops] says where each colour is pure. */
    private fun sky(colors: List<Int>, vararg stops: Float) {
        paint.color = Color.BLACK
        paint.shader = LinearGradient(0f, 0f, 0f, h, colors.toIntArray(), stops, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }

    private fun glow(color: Int, radius: Float, x: Float, y: Float) {
        paint.color = Color.BLACK
        paint.shader = RadialGradient(x, y, radius, color, color.alpha(0f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }

    // The still scenes

    private fun orbs() {
        circle(t[0], w * 0.42f, w * 0.98f, h * 0.05f)
        circle(t[1], w * 0.22f, w * 0.80f, h * 0.52f)
        circle(t[2], w * 0.26f, w * 0.02f, h * 0.85f)
    }

    private fun beach() {
        val night = 0xFF150C24.toInt()
        sky(listOf(t[0], t[1], t[2]), 0f, 0.42f, 0.68f)
        glow(t[3].alpha(0.75f), w * 0.38f, w * 0.68f, h * 0.62f)
        circle(t[3], w * 0.13f, w * 0.68f, h * 0.62f)
        rect(t[4], 0f, h * 0.70f, w, h)
        // The sun's path on the water.
        for (i in 0 until 6) {
            val half = w * (0.12f - i * 0.013f)
            val y = h * (0.735f + i * 0.042f)
            line(t[3].alpha(0.65f - i * 0.09f), w * 0.68f - half, y, w * 0.68f + half, y, h * 0.010f)
        }
        shape(night, palm(w * 0.13f, h * 1.02f, h * 0.62f))
        for (leaf in fronds(w * 0.13f + h * 0.085f, h * 0.40f, h * 0.26f)) shape(night, leaf)
    }

    private fun mountains() {
        sky(listOf(t[0], t[1]), 0f, 0.7f)
        val far = ridge(w, h, 0.34f to 0.0f, 0.12f to 0.20f, 0.40f to 0.34f, 0.20f to 0.52f, 0.42f to 0.68f, 0.24f to 0.86f, 0.44f to 1f)
        val near = ridge(w, h, 0.66f to 0f, 0.44f to 0.16f, 0.72f to 0.36f, 0.48f to 0.60f, 0.70f to 0.78f, 0.52f to 0.94f, 0.58f to 1f)
        shape(t[2], far)
        shape(Color.WHITE, snowOn(far, 0.27f))
        shape(t[3], near)
        shape(Color.WHITE.alpha(0.92f), snowOn(near, 0.57f))
        shape(t[4], hills(w, h, 0.84f, 0.05f, 1.2f, 0.4f))
    }

    /** Snow is the ridge itself, cut off by a zigzag line. */
    private fun snowOn(ridge: Path, low: Float): Path {
        val snow = Path()
        snow.op(ridge, zigzag(w, h * low, h * 0.05f, 15), Path.Op.INTERSECT)
        return snow
    }

    private fun dunes() {
        sky(listOf(t[0], t[1]), 0f, 0.6f)
        circle(t[4], w * 0.09f, w * 0.80f, h * 0.24f)
        shape(t[1], hills(w, h, 0.42f, 0.10f, 0.9f, 0.2f))
        shape(t[2], hills(w, h, 0.60f, 0.10f, 1.1f, 2.4f))
        shape(t[3], hills(w, h, 0.80f, 0.08f, 0.8f, 4.4f))
    }

    private fun city() {
        sky(listOf(t[0], t[1]), 0f, 0.75f)
        for (dot in dots) circle(Color.WHITE.alpha(0.25f + dot.size * 0.4f), w * (0.0014f + dot.size * 0.0018f), dot.x * w, dot.y * h * 0.45f)
        circle(t[4], w * 0.05f, w * 0.86f, h * 0.31f)
        val random = Random(11)
        val far = houses(random, 13, 0.36f, 0.66f)
        val near = houses(random, 9, 0.14f, 0.46f)
        for (house in far) rect(t[2], house.left, house.top, house.right, house.bottom)
        for (house in near) rect(t[3], house.left, house.top, house.right, house.bottom)
        // Some windows have their lights on.
        val step = w * 0.026f
        for (house in near) {
            var y = house.top + step
            while (y < h) {
                var x = house.left + step * 0.8f
                while (x < house.right - step * 0.6f) {
                    if (random.nextFloat() < 0.42f) rect(t[4].alpha(0.8f), x, y, x + w * 0.010f, y + w * 0.013f)
                    x += step
                }
                y += step * 1.15f
            }
        }
    }

    private fun houses(random: Random, count: Int, low: Float, high: Float) = List(count) { i ->
        RectF(w * i / count, h * (1f - low - random.nextFloat() * (high - low)), w * (i + 0.94f) / count, h)
    }

    private fun crescent() {
        sky(listOf(t[0], t[1]), 0f, 0.85f)
        for (dot in dots) circle(t[2].alpha(0.3f + dot.size * 0.5f), w * (0.0014f + dot.size * 0.002f), dot.x * w, dot.y * h * 0.6f)
        val x = w * 0.80f
        val y = h * 0.41f
        val r = w * 0.105f
        glow(t[2].alpha(0.28f), r * 2.8f, x, y)
        // A crescent is a circle without a second circle.
        val moon = Path()
        moon.addCircle(x, y, r, Path.Direction.CW)
        val shadow = Path()
        shadow.addCircle(x + r * 0.42f, y - r * 0.24f, r * 0.86f, Path.Direction.CW)
        moon.op(shadow, Path.Op.DIFFERENCE)
        shape(t[2], moon)
        shape(t[3], mosque(w, h))
    }

    /** Block print: stars in circles, set in a grid with small diamonds between them. */
    private fun ajrak() {
        val cell = w / 7
        val flower = burst(cell * 0.30f, cell * 0.15f, 8)
        val core = burst(cell * 0.13f, cell * 0.075f, 8)
        val gem = burst(cell * 0.13f, cell * 0.075f, 4)
        val thread = t[2].alpha(0.75f)
        var y = cell * 0.2f
        while (y < h + cell) {
            for (i in 0..7) {
                canvas.save()
                canvas.translate(i * cell, y)
                circle(t[1], cell * 0.42f, 0f, 0f)
                ring(thread, cell * 0.42f, 0f, 0f, cell * 0.030f)
                for (k in 0 until 16) circle(thread, cell * 0.017f, cos(TAU * k / 16) * cell * 0.36f, sin(TAU * k / 16) * cell * 0.36f)
                shape(t[2].alpha(0.85f), flower)
                shape(t[3], core)
                canvas.translate(cell / 2, cell / 2)
                shape(thread, gem)
                canvas.restore()
            }
            y += cell
        }
    }

    /** Painted panels of a truck: big flowers, leaves and a scalloped border. */
    private fun truck() {
        val spots = listOf(PointF(0.12f, 0.30f), PointF(0.52f, 0.60f), PointF(0.92f, 0.24f), PointF(0.10f, 0.94f), PointF(0.93f, 0.90f))
        for ((n, spot) in spots.withIndex()) {
            canvas.save()
            canvas.translate(spot.x * w, spot.y * h)
            for (i in 0 until 6) shape(t[3], petal(w * 0.18f, w * 0.045f, TAU * (i + 0.5f) / 6))
            for (i in 0 until 8) shape(if ((i + n) % 2 == 0) t[1] else t[4], petal(w * 0.115f, w * 0.05f, TAU * i / 8))
            circle(t[2], w * 0.032f, 0f, 0f)
            circle(t[1], w * 0.014f, 0f, 0f)
            canvas.restore()
        }
        val bump = w / 26
        for (i in 0..26) {
            circle(t[2], bump * 0.52f, i * bump, 0f)
            circle(t[1], bump * 0.26f, i * bump, 0f)
        }
    }

    // The moving scenes. [s] is the time in seconds.

    private fun stars(s: Float) {
        sky(listOf(t[0], t[1]), 0f, 1f)
        for (dot in dots) {
            val glow = 0.35f + 0.65f * (0.5f + 0.5f * sin(s * dot.pace * 1.4f + dot.phase * TAU))
            circle((if (dot.size > 0.7f) t[3] else t[2]).alpha(glow * 0.9f), w * (0.0016f + dot.size * dot.size * 0.0042f), dot.x * w, dot.y * h)
        }
        // One shooting star every seven seconds.
        val run = (s % 7f) / 0.9f
        if (run < 1f) {
            val x = w * (0.15f + run * 0.7f)
            val y = h * (0.08f + run * 0.36f)
            val tailX = x - w * 0.14f
            val tailY = y - h * 0.075f
            paint.shader = LinearGradient(tailX, tailY, x, y, Color.WHITE.alpha(0f), Color.WHITE.alpha(1f - run * 0.6f), Shader.TileMode.CLAMP)
            line(Color.BLACK, tailX, tailY, x, y, w * 0.004f)
            paint.shader = null
        }
    }

    private fun rain(s: Float) {
        sky(listOf(t[0], t[1]), 0f, 1f)
        for (dot in dots) {
            val y = ((dot.y + s * (0.55f + dot.pace * 0.35f)) % 1.15f) * h
            val x = dot.x * w * 1.1f - y * 0.10f
            val long = h * (0.035f + dot.size * 0.05f)
            line(t[2].alpha(0.18f + dot.size * 0.42f), x, y, x - long * 0.10f, y + long, w * (0.0022f + dot.size * 0.0022f))
        }
    }

    private fun snow(s: Float) {
        sky(listOf(t[0], t[1]), 0f, 1f)
        for (dot in dots) {
            val y = ((dot.y + s * 0.045f * dot.pace * (0.6f + dot.size)) % 1.05f) * h
            val x = dot.x * w + sin(s * 0.7f * dot.pace + dot.phase * TAU) * w * 0.018f
            circle(t[2].alpha(0.45f + dot.size * 0.5f), w * (0.0025f + dot.size * 0.0065f), x, y)
        }
        shape(t[2].alpha(0.92f), hills(w, h, 0.93f, 0.025f, 1.3f, 0.6f))
    }

    private fun fireflies(s: Float) {
        sky(listOf(t[0], t[1]), 0f, 1f)
        shape(0xFF05100A.toInt(), grass)
        for (dot in dots) {
            val x = (dot.x + 0.05f * sin(s * 0.35f * dot.pace + dot.phase * TAU)) * w
            val y = (dot.y + 0.07f * cos(s * 0.28f * dot.pace + dot.phase * 9f)) * h
            val glow = max(0f, sin(s * 1.1f * dot.pace + dot.phase * TAU))
            val r = w * (0.004f + dot.size * 0.004f)
            circle(t[2].alpha(0.10f * glow), r * 5f, x, y)
            circle(t[2].alpha(0.22f * glow), r * 2.6f, x, y)
            circle(t[2].alpha(0.25f + 0.75f * glow), r, x, y)
        }
    }

    private fun aurora(s: Float) {
        canvas.drawColor(t[0])
        for (dot in dots) circle(Color.WHITE.alpha(0.2f + dot.size * 0.4f), w * 0.0022f, dot.x * w, dot.y * h)
        for (n in 0..2) {
            // A curtain between two slow waves.
            wave.rewind()
            for (i in 0..24) {
                val y = curtain(i / 24f, n, s, 0.10f + n * 0.07f, 0.07f)
                if (i == 0) wave.moveTo(0f, y) else wave.lineTo(i / 24f * w, y)
            }
            for (i in 24 downTo 0) wave.lineTo(i / 24f * w, curtain(i / 24f + 0.3f, n, s, 0.60f + n * 0.09f, 0.09f))
            wave.close()
            val color = t[n + 1]
            paint.shader = LinearGradient(
                0f, h * (0.08f + n * 0.06f), 0f, h * (0.72f + n * 0.10f),
                intArrayOf(color.alpha(0f), color.alpha(0.34f), color.alpha(0f)), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP,
            )
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) // Light on light gets brighter.
            shape(Color.BLACK, wave)
            paint.xfermode = null
            paint.shader = null
        }
    }

    private fun curtain(x: Float, n: Int, s: Float, base: Float, deep: Float) =
        h * (base + deep * sin(x * 4.2f + s * (0.22f + n * 0.07f) + n * 2.1f) + deep * 0.5f * sin(x * 9f - s * 0.31f + n))

    private fun sea(s: Float) {
        sky(listOf(t[0], t[1]), 0f, 1f)
        for (n in 0..2) {
            wave.rewind()
            wave.moveTo(0f, h)
            for (i in 0..28) {
                val x = i / 28f
                wave.lineTo(x * w, h * (0.36f + n * 0.21f + 0.030f * sin(x * (7f + n * 1.6f) + s * (0.55f + n * 0.16f) + n * 1.9f)))
            }
            wave.lineTo(w, h)
            wave.close()
            shape(t[n + 1].alpha(0.50f), wave)
        }
        for (dot in dots) {
            val up = (dot.y + s * 0.05f * dot.pace) % 1f
            ring(Color.WHITE.alpha(0.30f * (1f - up)), w * (0.004f + dot.size * 0.008f), dot.x * w + sin(s * dot.pace + dot.phase * TAU) * w * 0.01f, h * (1f - up), w * 0.002f)
        }
    }

    private fun petals(s: Float) {
        sky(listOf(t[0], t[1]), 0f, 1f)
        for (dot in dots) {
            val y = ((dot.y + s * 0.05f * dot.pace) % 1.1f - 0.05f) * h
            val x = ((dot.x + s * 0.018f * dot.pace) % 1.1f - 0.05f) * w + sin(s * 0.9f * dot.pace + dot.phase * TAU) * w * 0.02f
            canvas.save()
            canvas.translate(x, y)
            canvas.rotate(dot.phase * 360f + s * 40f * (dot.pace - 1f))
            shape((if (dot.size > 0.5f) t[2] else t[3]).alpha(0.55f + dot.size * 0.4f), petal)
            canvas.restore()
        }
    }
}

// The shapes. A Path is a line that can be filled: moveTo starts it, lineTo and quadTo go on, close goes back to the start.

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
    fun at(x: Float, y: Float) = PointF(x * cos(angle) - y * sin(angle), x * sin(angle) + y * cos(angle))
    val tip = at(long, 0f)
    val a = at(long * 0.55f, wide * 1.3f)
    val b = at(long * 0.55f, -wide * 1.3f)
    moveTo(0f, 0f); quadTo(a.x, a.y, tip.x, tip.y); quadTo(b.x, b.y, 0f, 0f); close()
}

private fun palm(x: Float, y: Float, tall: Float) = Path().apply {
    val lean = tall * 0.137f
    moveTo(x - tall * 0.03f, y); quadTo(x - tall * 0.02f, y - tall * 0.55f, x + lean - tall * 0.012f, y - tall)
    lineTo(x + lean + tall * 0.018f, y - tall); quadTo(x + tall * 0.05f, y - tall * 0.5f, x + tall * 0.04f, y); close()
}

private fun fronds(x: Float, y: Float, long: Float) = listOf(-0.42f, -0.30f, -0.17f, -0.04f, 0.06f, 0.42f, 0.55f).map { turn ->
    val a = turn * TAU
    Path().apply {
        val end = PointF(x + cos(a) * long, y + sin(a) * long + long * 0.35f)
        val mid = PointF(x + cos(a) * long * 0.6f, y + sin(a) * long * 0.75f - long * 0.12f)
        moveTo(x, y); quadTo(mid.x, mid.y, end.x, end.y); quadTo(mid.x, mid.y + long * 0.24f, x, y); close()
    }
}

private fun mosque(w: Float, h: Float) = Path().apply {
    fun box(l: Float, t: Float, r: Float) = addRect(l * w, t * h, r * w, h, Path.Direction.CW)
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
