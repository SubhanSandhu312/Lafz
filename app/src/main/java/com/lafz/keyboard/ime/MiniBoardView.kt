package com.lafz.keyboard.ime

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.lafz.keyboard.R
import com.lafz.keyboard.ui.dp
import com.lafz.keyboard.ui.theme.alpha

/** A keyboard as a small drawing, made from the same places the real keys use. Changed keys are teal. */
class MiniBoardView(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    var board = Board()
        set(value) {
            field = value
            invalidate()
        }

    private val plain = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.soft).alpha(0.45f) }
    private val moved = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.teal) }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val rows = board.arrange(Layout.English.keys(false, ""))
        val space = (width - paddingLeft - paddingRight).toFloat()
        val height = 38.dp * board.scale / KeyboardSize.SCALES.endInclusive
        // The free space beside the keys is drawn as wide as it looks on a phone of 400 dp.
        val left = paddingLeft + space * board.left / 400f
        val top = getHeight() - paddingBottom - height
        val gap = board.gap * 0.22f * 1.dp
        val round = board.round * 0.16f * 1.dp
        for (spot in place(rows, space - space * (board.left + board.right) / 400f, height / rows.size)) {
            val box = RectF(left + spot.rect.left + gap, top + spot.rect.top + gap, left + spot.rect.right - gap, top + spot.rect.bottom - gap)
            canvas.drawRoundRect(box, round, round, if (board.changed(spot.key.id)) moved else plain)
        }
    }
}
