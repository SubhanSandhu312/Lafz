package com.lafz.keyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.PointF
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.lafz.keyboard.R
import com.lafz.keyboard.engine.Tap
import com.lafz.keyboard.ui.dp
import kotlin.math.abs
import kotlin.math.roundToInt

/** What the keys tell the keyboard. */
interface KeyListener {
    fun press(key: Key)
    /** A letter from the small box that opens on a long press. */
    fun type(text: String)
    fun moveCursor(by: Int)
    /** A finger came down: time for a click or a vibration. */
    fun tap()
    /** Where a letter was touched, just before it is typed. */
    fun touched(tap: Tap)
    /** Backspace is held. */
    fun startWipe()
    /** The finger slid left from backspace over this many words. */
    fun selectWords(count: Int)
    fun endWipe()
    fun cancelWipe()
}

/** The keys to type on. */
class KeyGridView(context: Context, attrs: AttributeSet? = null) : KeysLayout(context, attrs) {
    var listener: KeyListener? = null
    /** The enlarged letter above the finger. */
    var popups = true

    /** The finger that is down now. A new finger settles the one before, which keeps fast letters in order. */
    private class Touch(val pointer: Int, var spot: Placed, val down: PointF) {
        val first = spot
        /** The small box with other letters is open. */
        var choosing = false
        /** The key has already done its work, so lifting the finger types nothing. */
        var spent = false
        var cursorX = down.x
        /** Words under the slide: those the finger has passed, and those added while it rests at the far left. */
        var words = 0
        var extra = 0
        var far = 0f
        var atEdge = false
        var sliding = false
    }

    private var touch: Touch? = null
    private val handler = Handler(Looper.getMainLooper())
    private val step = 9.dp
    private val cell = 42.dp

    private val tvPreview = LayoutInflater.from(context).inflate(R.layout.key_popup, this, false) as TextView
    private val boxAlts = LayoutInflater.from(context).inflate(R.layout.key_alts, this, false) as LinearLayout
    private var pick = 0

    init {
        addView(tvPreview)
        addView(boxAlts)
    }

    override fun click(key: Key) { listener?.press(key) }

    @SuppressLint("ClickableViewAccessibility") // TalkBack clicks the keys themselves, see KeysLayout.show.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val now = touch
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                lift()
                begin(event.getPointerId(event.actionIndex), pointOf(event, event.actionIndex))
            }
            MotionEvent.ACTION_MOVE -> if (now != null) {
                val index = event.findPointerIndex(now.pointer)
                if (index >= 0) move(now, pointOf(event, index))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> if (event.getPointerId(event.actionIndex) == now?.pointer) lift()
            MotionEvent.ACTION_CANCEL -> {
                if (now != null && now.spot.key.act == Act.Delete && now.spent) listener?.cancelWipe()
                forget()
            }
        }
        return true
    }

    private fun pointOf(event: MotionEvent, index: Int) = PointF(event.getX(index) - paddingLeft, event.getY(index))

    override fun onDetachedFromWindow() {
        forget()
        super.onDetachedFromWindow()
    }

    // The life of one touch: it begins, moves and is lifted

    private fun begin(pointer: Int, at: PointF) {
        val spot = aimed(spots, at, look.board.reach) ?: return
        val touch = Touch(pointer, spot, at)
        this.touch = touch
        hold(spot)
        listener?.tap()
        handler.postDelayed({ longPress(touch) }, 340)
    }

    private fun longPress(touch: Touch) {
        val key = touch.spot.key
        if (key.act == Act.Delete) {
            touch.spent = true
            listener?.startWipe()
            deleteAgain(key, 90)
        } else if (key.alt.isNotEmpty()) {
            touch.choosing = true
            showAlts(touch.spot)
            listener?.tap()
        }
    }

    /** Deletes letter after letter, faster and faster. */
    private fun deleteAgain(key: Key, wait: Long) {
        listener?.press(key)
        handler.postDelayed({ deleteAgain(key, maxOf(32, wait - 6)) }, wait)
    }

    private fun move(touch: Touch, at: PointF) {
        val key = touch.spot.key
        if (touch.choosing) {
            choose(((at.x - altStart(touch.spot)) / cell).toInt().coerceIn(0, key.alt.length - 1))
        } else if (key.act == Act.Delete) {
            slide(touch, at)
        } else if (key.act == Act.Space) {
            if (touch.spent || abs(at.x - touch.down.x) > step * 2) {
                touch.spent = true
                val moves = ((at.x - touch.cursorX) / step).toInt()
                if (moves != 0) {
                    listener?.moveCursor(moves)
                    touch.cursorX += moves * step
                }
            }
        } else if (key.act == null) {
            // The finger went on to another letter.
            val now = nearest(spots, at)
            val room = RectF(touch.spot.rect)
            room.inset(-step.toFloat(), -step.toFloat())
            if (now != null && now.id != touch.spot.id && now.key.act == null && !room.contains(at.x, at.y)) {
                release(touch.spot)
                touch.spot = now
                hold(now)
            }
        }
    }

    /** Slide left from backspace to highlight words, back right to let them go, lift to delete. */
    private fun slide(touch: Touch, at: PointF) {
        val past = touch.down.x - at.x - step * 1.5f
        if (past > 0 && !touch.sliding) {
            touch.sliding = true
            touch.spent = true
            handler.removeCallbacksAndMessages(null)
            handler.postDelayed({ addAtEdge(touch) }, 110)
        }
        if (!touch.sliding) return
        touch.words = slideWords(past / resources.displayMetrics.density, touch.words)
        touch.atEdge = at.x < cell
        if (touch.atEdge) touch.far = past
        // Words added at the edge fade out evenly on the way back.
        val kept = if (touch.far > 0) (touch.extra * (past / touch.far).coerceIn(0f, 1f)).roundToInt() else 0
        listener?.selectWords(touch.words + kept)
    }

    /** Resting at the far left keeps going, for text longer than the keyboard is wide. */
    private fun addAtEdge(touch: Touch) {
        if (touch.atEdge) {
            touch.extra++
            listener?.selectWords(touch.words + touch.extra)
        }
        handler.postDelayed({ addAtEdge(touch) }, 110)
    }

    private fun lift() {
        val touch = touch ?: return
        val key = touch.spot.key
        forget()
        if (touch.choosing) {
            listener?.type(key.alt[pick].toString())
        } else if (touch.spent) {
            if (key.act == Act.Delete) listener?.endWipe()
        } else {
            // Only a plain tap says something about aim. A finger that slid to another key does not.
            if (key.act == null || key.act == Act.Space) listener?.touched(if (touch.spot === touch.first) tapAt(spots, touch.spot, touch.down) else Tap(key.id))
            listener?.press(key)
        }
    }

    private fun forget() {
        val touch = touch ?: return
        this.touch = null
        handler.removeCallbacksAndMessages(null)
        release(touch.spot)
        boxAlts.visibility = INVISIBLE
    }

    // What is drawn above the finger

    private fun hold(spot: Placed) {
        caps[spot.id].press(true)
        if (!popups || spot.key.act != null) return
        tvPreview.text = look.face(spot.key.text)
        tvPreview.setTextColor(look.skin.onAccent)
        tvPreview.backgroundTintList = ColorStateList.valueOf(look.skin.accent)
        val w = maxOf(spot.rect.width().roundToInt(), 40.dp)
        val left = (spot.rect.centerX() - w / 2f).coerceIn(0f, maxOf(0f, innerWidth - w))
        put(tvPreview, left, spot.rect.top - rowHeight * 0.98f, w, (rowHeight * 0.95f).roundToInt())
    }

    private fun release(spot: Placed) {
        if (spot.id < caps.size) caps[spot.id].press(false)
        tvPreview.visibility = INVISIBLE
    }

    private val innerWidth get() = (width - paddingLeft - paddingRight).toFloat()
    private fun altStart(spot: Placed) = (spot.rect.centerX() - cell / 2f).coerceIn(0f, maxOf(0f, innerWidth - cell * spot.key.alt.length))

    private fun showAlts(spot: Placed) {
        tvPreview.visibility = INVISIBLE
        boxAlts.removeAllViews()
        boxAlts.backgroundTintList = ColorStateList.valueOf(look.skin.panel)
        for (letter in spot.key.alt) {
            val tvLetter = LayoutInflater.from(context).inflate(R.layout.item_alt, boxAlts, false) as TextView
            tvLetter.text = look.face(letter.toString())
            boxAlts.addView(tvLetter)
        }
        choose(0)
        put(boxAlts, altStart(spot), spot.rect.top - rowHeight * 1.05f, cell * spot.key.alt.length, rowHeight)
    }

    private fun choose(number: Int) {
        pick = number
        for (i in 0 until boxAlts.childCount) {
            val tvLetter = boxAlts.getChildAt(i) as TextView
            tvLetter.setTextColor(if (i == pick) look.skin.onAccent else look.skin.text)
            tvLetter.backgroundTintList = ColorStateList.valueOf(if (i == pick) look.skin.accent else look.skin.panel)
        }
    }

    /** The window ends at the top of the suggestions, 48 dp above the keys, so nothing may rise past that. */
    private fun put(view: View, left: Float, top: Float, w: Int, h: Int) {
        val x = (paddingLeft + left).roundToInt()
        val y = top.coerceAtLeast(-48f * resources.displayMetrics.density).roundToInt()
        view.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
        view.layout(x, y, x + w, y + h)
        view.visibility = VISIBLE
    }
}
