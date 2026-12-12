package com.djfulanipro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.max

/** Vertical neon channel/master fader for the NextGen DJ mixer. */
internal class StudioFaderView(
    context: Context,
    private val accent: Int,
    initialValue: Float = 0.9f,
    private val onChanged: (Float) -> Unit
) : View(context) {
    private val rail = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(44, 58, 78)
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
    }
    private val active = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
    }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(220, 232, 248)
    }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }
    private var value = initialValue.coerceIn(0f, 1f)
    private val top get() = 9f
    private val bottom get() = (height - 9f).coerceAtLeast(top + 1f)
    private val centerX get() = width / 2f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val x = centerX
        val y = bottom - (bottom - top) * value
        canvas.drawLine(x, top, x, bottom, rail)
        canvas.drawLine(x, y, x, bottom, active)
        canvas.drawRoundRect(x - width * 0.31f, y - 6f, x + width * 0.31f, y + 6f,
            4f, 4f, knob)
        canvas.drawRoundRect(x - width * 0.31f, y - 6f, x + width * 0.31f, y + 6f,
            4f, 4f, outline)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                value = (1f - ((event.y - top) / max(1f, bottom - top))).coerceIn(0f, 1f)
                onChanged(value)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
                performClick()
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}