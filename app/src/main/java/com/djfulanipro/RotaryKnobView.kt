package com.djfulanipro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Touch rotary control styled for the DJ Studio dashboard. Values are normalized 0..1. */
internal class RotaryKnobView(
    context: Context,
    private val caption: String,
    private val accent: Int,
    initialValue: Float = 0.5f,
    private val onValueChanged: (Float) -> Unit
) : View(context) {
    var value: Float = initialValue.coerceIn(0f, 1f)
        private set
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(48, 58, 74)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val active = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val face = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(19, 27, 42) }
    private val pointer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeCap = Paint.Cap.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
    }
    private var lastY = 0f

    fun setNormalizedValue(next: Float) {
        value = next.coerceIn(0f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val side = min(width.toFloat(), height.toFloat())
        val cx = width / 2f
        val topInset = (height - side) / 2f
        val cy = topInset + side * 0.48f
        val radius = side * 0.30f
        track.strokeWidth = side * 0.075f
        active.strokeWidth = side * 0.075f
        val bounds = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(bounds, 135f, 270f, false, track)
        canvas.drawArc(bounds, 135f, 270f * value, false, active)
        canvas.drawCircle(cx, cy, radius * 0.78f, face)
        val angle = Math.toRadians((135f + 270f * value).toDouble())
        pointer.strokeWidth = side * 0.055f
        canvas.drawLine(
            cx, cy,
            cx + cos(angle).toFloat() * radius * 0.63f,
            cy + sin(angle).toFloat() * radius * 0.63f,
            pointer
        )
        text.textSize = (side * 0.105f).coerceAtLeast(8f)
        canvas.drawText(caption, cx, height - 2f, text)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                lastY = event.y
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val delta = (lastY - event.y) / (height * 1.8f).coerceAtLeast(1f)
                lastY = event.y
                value = (value + delta).coerceIn(0f, 1f)
                onValueChanged(value)
                invalidate()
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
