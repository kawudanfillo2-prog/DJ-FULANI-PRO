package com.djfulanipro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.roundToInt

/** A compact, touch-friendly vertical DJ fader. */
internal class VerticalFaderView(
    context: Context,
    private val accent: Int,
    private val maximum: Int = 100,
    initialProgress: Int = maximum / 2,
    private val neutralProgress: Int = -1,
    private val onProgressChanged: (Int) -> Unit
) : View(context) {
    private val density = resources.displayMetrics.density
    private val rail = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(5, 9, 16); style = Paint.Style.STROKE
        strokeWidth = 12f * density; strokeCap = Paint.Cap.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent; style = Paint.Style.STROKE
        strokeWidth = 5f * density; strokeCap = Paint.Cap.ROUND
    }
    private val thumb = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(205, 218, 235) }
    private val thumbEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(65, 82, 105); style = Paint.Style.STROKE; strokeWidth = 2f * density
    }
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(75, 91, 113); strokeWidth = 1f * density
    }
    private val neutral = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(220, 230, 242); strokeWidth = 1.5f * density
    }
    var progress: Int = initialProgress.coerceIn(0, maximum)
        set(value) { field = value.coerceIn(0, maximum); invalidate() }

    private val top get() = 12f * density
    private val bottom get() = height - 12f * density
    private fun centerY() = bottom - (bottom - top) * progress / maximum.coerceAtLeast(1)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val y1 = top
        val y2 = bottom
        canvas.drawLine(cx, y1, cx, y2, rail)
        canvas.drawLine(cx, centerY(), cx, y2, fill)
        for (i in 0..10) {
            val y = y1 + (y2 - y1) * i / 10f
            val len = if (i % 5 == 0) 9f else 5f
            canvas.drawLine(cx - 19f * density, y, cx - (19f - len) * density, y, tick)
            canvas.drawLine(cx + (19f - len) * density, y, cx + 19f * density, y, tick)
        }
        if (neutralProgress in 0..maximum) {
            val ny = y2 - (y2 - y1) * neutralProgress / maximum.coerceAtLeast(1)
            canvas.drawLine(cx - 22f * density, ny, cx + 22f * density, ny, neutral)
        }
        val cy = centerY()
        val rect = RectF(cx - 19f * density, cy - 6f * density, cx + 19f * density, cy + 6f * density)
        canvas.drawRoundRect(rect, 3f * density, 3f * density, thumb)
        canvas.drawRoundRect(rect, 3f * density, 3f * density, thumbEdge)
    }

    private fun updateFromY(y: Float) {
        val usable = (bottom - top).coerceAtLeast(1f)
        progress = ((bottom - y).coerceIn(0f, usable) / usable * maximum).roundToInt()
        onProgressChanged(progress)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> { updateFromY(event.y); return true }
            MotionEvent.ACTION_UP -> { updateFromY(event.y); performClick(); return true }
            MotionEvent.ACTION_CANCEL -> return true
        }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
