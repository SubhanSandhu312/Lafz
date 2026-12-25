package com.lafz.keyboard.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.widget.LinearLayout
import com.lafz.keyboard.R
import com.lafz.keyboard.ui.theme.Navy
import com.lafz.keyboard.ui.theme.alpha

/** A LinearLayout with the navy cover behind it: four see-through circles. app:bottomRadius makes the lower corners round. */
class CoverLayout(context: Context, attrs: AttributeSet) : LinearLayout(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shape = Path()
    private val radius: Float

    init {
        val values = context.obtainStyledAttributes(attrs, R.styleable.CoverLayout)
        radius = values.getDimension(R.styleable.CoverLayout_bottomRadius, 0f)
        values.recycle()
        setWillNotDraw(false) // A LinearLayout normally draws nothing itself.
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        shape.rewind()
        // The upper corners stay above the edge, so only the lower ones are seen.
        shape.addRoundRect(0f, -radius, w, height.toFloat(), radius, radius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(shape)
        canvas.drawColor(Navy)
        circle(canvas, Color.parseColor("#14A89D").alpha(0.32f), w * 0.94f, w * 0.06f, w * 0.36f)
        circle(canvas, Color.parseColor("#6C5CE7").alpha(0.45f), w * 0.86f, w * 0.40f, w * 0.17f)
        circle(canvas, Color.parseColor("#FF6B6B").alpha(0.22f), w * 0.02f, w * 0.62f, w * 0.20f)
        circle(canvas, Color.parseColor("#F4B942").alpha(0.30f), w * 0.61f, w * 0.055f, w * 0.05f)
        canvas.restore()
    }

    private fun circle(canvas: Canvas, color: Int, x: Float, y: Float, radius: Float) {
        paint.color = color
        canvas.drawCircle(x, y, radius, paint)
    }
}
