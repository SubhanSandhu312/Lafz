package com.lafz.keyboard.ime

import android.graphics.PointF
import android.graphics.RectF
import com.lafz.keyboard.engine.Tap

// Where each key is, and which key a finger meant.

/** A key with its place on the keyboard in pixels. */
class Placed(val id: Int, val key: Key, val rect: RectF)

/** Shares the [width] of each row among its keys. */
fun place(rows: List<List<Key>>, width: Float, height: Float): List<Placed> {
    val spots = ArrayList<Placed>()
    for ((r, row) in rows.withIndex()) {
        var normal = 0f
        var grown = 0f
        for (key in row) {
            normal += key.width
            grown += key.width * key.grow
        }
        // The row keeps its length when keys grow or shrink: the others make room.
        val span = width * minOf(normal / 10f, 1f)
        val unit = span / grown
        var x = (width - span) / 2
        for (key in row) {
            val w = key.width * key.grow * unit
            spots.add(Placed(spots.size, key, RectF(x, r * height, x + w, (r + 1) * height)))
            x += w
        }
    }
    return spots
}

/** The key under the finger, or the closest one in the same row. */
fun nearest(spots: List<Placed>, at: PointF): Placed? {
    var row = spots.filter { at.y >= it.rect.top && at.y < it.rect.bottom }
    if (row.isEmpty() && at.y < 0) row = spots.filter { it.rect.top == 0f }
    return row.minByOrNull { if (at.x < it.rect.left) it.rect.left - at.x else if (at.x > it.rect.right) at.x - it.rect.right else 0f }
}

/** The key for a touch, with the learned borders: a touch close to an edge may belong to the key beside it. */
fun aimed(spots: List<Placed>, at: PointF, reach: Map<String, Float>): Placed? {
    val hit = nearest(spots, at) ?: return null
    if (reach.isEmpty() || hit.key.act != null && hit.key.act != Act.Space) return hit
    var best = hit
    var most = 0f
    for (other in spots) {
        val far = reach["${hit.key.id}>${other.key.id}"] ?: continue
        val side = sideOf(hit.rect, other.rect) ?: continue
        val inside = far - depth(at, hit.rect, other.rect, side)
        if (inside > most) {
            most = inside
            best = other
        }
    }
    return best
}

/** How close a touch came to each letter around it. */
fun tapAt(spots: List<Placed>, spot: Placed, at: PointF): Tap {
    val near = HashMap<String, Int>()
    for (other in spots) {
        if (other.key.act != null && other.key.act != Act.Space) continue
        val side = sideOf(spot.rect, other.rect) ?: continue
        near[other.key.id] = Tap.step(depth(at, spot.rect, other.rect, side))
    }
    return Tap(spot.key.id, near)
}

private const val WORD_DP = 24f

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
