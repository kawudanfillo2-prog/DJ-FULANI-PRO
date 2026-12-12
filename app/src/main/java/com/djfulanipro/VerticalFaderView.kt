package com.djfulanipro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min

/** Vertical DJ pitch/volume fader. Values are normalized 0..1. */
internal class VerticalFaderView(
    context: Context,
    private val accent: Int,
    initialValue: Float = 0.5f,
    private val onValueChanged: (Float) -> Unit
) : View(context) {
    var value: Float = initialValue.coerceIn(0f, 1f)
        private set
    private val rail = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(65, 75, 91)
        strokeWidth = 4f
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        strokeWidth = 4f
    }
    private val thumb = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(190, 204, 222)
    }

    fun setNormalizedValue(next: Float) {
        value = next.coerceIn(0f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val top = height * 0.10f
        val bottom = height * 0.90f
        val y = bottom - value * (bottom - top)
        rail.strokeWidth = max(3f, width * 0.055f)
        fill.strokeWidth = rail.strokeWidth
        canvas.drawLine(cx, top, cx, bottom, rail)
        canvas.drawLine(cx, y, cx, bottom, fill)
        val half = min(width * 0.40f, 15f)
        canvas.drawRoundRect(RectF(cx - half, y - 8f, cx + half, y + 8f), 4f, 4f, thumb)
    }

    private fun updateAt(y: Float) {
        val top = height * 0.10f
        val bottom = height * 0.90f
        value = (1f - ((y - top) / (bottom - top).coerceAtLeast(1f))).coerceIn(0f, 1f)
        onValueChanged(value)
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                updateAt(event.y)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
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
