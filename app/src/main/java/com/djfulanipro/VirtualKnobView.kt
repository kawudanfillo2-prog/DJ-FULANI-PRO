package com.djfulanipro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

/** Rotary-style EQ knob with touch drag control and a visible position marker. */
internal class VirtualKnobView(
    context: Context,
    private val title: String,
    private val accent: Int,
    initialProgress: Int = 100,
    private val onProgressChanged: (Int) -> Unit
) : View(context) {
    private val density = resources.displayMetrics.density
    private var value = initialProgress.coerceIn(0, 200)
    private var lastY = 0f
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(63, 76, 96); style = Paint.Style.STROKE; strokeWidth = 4f * density
    }
    private val active = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent; style = Paint.Style.STROKE; strokeWidth = 4f * density; strokeCap = Paint.Cap.ROUND
    }
    private val face = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(16, 23, 35) }
    private val marker = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; strokeWidth = 2.5f * density; strokeCap = Paint.Cap.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 9f * density; isFakeBoldText = true
    }
    private val valueText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(160, 180, 205); textAlign = Paint.Align.CENTER; textSize = 8f * density
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val radius = min(width * 0.32f, height * 0.34f).coerceAtLeast(9f * density)
        val cy = radius + 7f * density
        canvas.drawCircle(cx, cy, radius + 3f * density, ring)
        canvas.drawCircle(cx, cy, radius, face)
        val arc = RectF(cx - radius - 3f * density, cy - radius - 3f * density,
            cx + radius + 3f * density, cy + radius + 3f * density)
        canvas.drawArc(arc, 135f, 270f, false, ring)
        canvas.drawArc(arc, 135f, value / 200f * 270f, false, active)
        val angle = Math.toRadians(135.0 + value / 200.0 * 270.0)
        val inner = radius * 0.32f
        val outer = radius * 0.78f
        canvas.drawLine(
            cx + kotlin.math.cos(angle).toFloat() * inner,
            cy + kotlin.math.sin(angle).toFloat() * inner,
            cx + kotlin.math.cos(angle).toFloat() * outer,
            cy + kotlin.math.sin(angle).toFloat() * outer,
            marker
        )
        canvas.drawText(title, cx, height - 12f * density, text)
        val valLabel = if (value == 100) "0" else if (value > 100) "+${(value - 100) / 10}" else "-${(100 - value) / 10}"
        canvas.drawText(valLabel, cx, height - 2f * density, valueText)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lastY = event.y; return true }
            MotionEvent.ACTION_MOVE -> {
                val delta = (lastY - event.y) / (height.coerceAtLeast(1) * 1.3f) * 200f
                value = (value + delta.toInt()).coerceIn(0, 200)
                lastY = event.y
                invalidate()
                onProgressChanged(value)
                return true
            }
            MotionEvent.ACTION_UP -> { performClick(); return true }
            MotionEvent.ACTION_CANCEL -> return true
        }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
