package com.lafz.keyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PointF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import com.lafz.keyboard.ui.dp
import kotlin.math.abs

/**
 * The keyboard as something to arrange. Tap a key to choose it, or drag it onto another key to swap the two.
 * It draws the real keys, so what is seen here is what will be typed on.
 */
class KeyArrangerView(context: Context, attrs: AttributeSet? = null) : KeysLayout(context, attrs) {
    var onChoose: (String) -> Unit = {}
    var onSwap: (String, String) -> Unit = { _, _ -> }

    /** The id of the key with the line around it. */
    var chosen: String? = null
        set(value) {
            field = value
            showFrames()
        }

    private var down = PointF()
    private var carried: Placed? = null
    private var over: Placed? = null
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    override fun click(key: Key) = onChoose(key.id)

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val at = PointF(event.x - paddingLeft, event.y)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> down = at
            MotionEvent.ACTION_MOVE -> {
                if (carried == null && (abs(at.x - down.x) > slop || abs(at.y - down.y) > slop)) {
                    // A quick finger is already over another key now, so the key is taken from where it went down.
                    carried = nearest(spots, down)
                    carried?.let { onChoose(it.key.id) }
                }
                carry(at)
            }
            MotionEvent.ACTION_UP -> {
                val from = carried
                val to = over
                drop()
                if (from == null) nearest(spots, at)?.let { onChoose(it.key.id) }
                else if (to != null && to.key.id != from.key.id) onSwap(from.key.id, to.key.id)
            }
            MotionEvent.ACTION_CANCEL -> drop()
        }
        return true
    }

    private fun carry(at: PointF) {
        val view = caps[carried?.id ?: return].view
        view.translationX = at.x - down.x
        view.translationY = at.y - down.y
        view.translationZ = 8.dp.toFloat()
        view.alpha = 0.9f
        over = nearest(spots, at)
        showFrames()
    }

    private fun drop() {
        val spot = carried
        if (spot != null) {
            val view = caps[spot.id].view
            view.translationX = 0f
            view.translationY = 0f
            view.translationZ = 0f
            view.alpha = 1f
        }
        carried = null
        over = null
        showFrames()
    }

    private fun showFrames() {
        for (spot in spots) {
            val lifted = spot === carried
            caps[spot.id].frame(!lifted && (spot.key.id == chosen || carried != null && spot === over), look)
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        showFrames() // A swap gave the keys new places.
    }
}
