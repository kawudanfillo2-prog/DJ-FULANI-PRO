package com.djfulanipro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Touch-operated neon rotary control for the NextGen studio mixer. */
internal class NeonKnobView(
    context: Context,
    private val caption: String,
    private val accent: Int,
    initialValue: Float = 0.5f,
    private val onChanged: (Float) -> Unit
) : View(context) {
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(9, 15, 26) }
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.rgb(77, 91, 112)
    }
    private val pointerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 3.5f
        strokeCap = Paint.Cap.ROUND
    }
    private val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = 10f
        isFakeBoldText = true
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        textAlign = Paint.Align.CENTER
        textSize = 9f
    }
    private var value = initialValue.coerceIn(0f, 1f)

    fun setKnobValue(next: Float) {
        value = next.coerceIn(0f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val dialTop = 5f
        val dialSize = min(width.toFloat(), (height - 30f).coerceAtLeast(24f))
        val radius = (dialSize * 0.39f).coerceAtLeast(12f)
        val cy = dialTop + radius + 6f
        val bounds = RectF(cx - radius - 3f, cy - radius - 3f, cx + radius + 3f, cy + radius + 3f)

        canvas.drawCircle(cx, cy, radius + 4f, bodyPaint)
        canvas.drawCircle(cx, cy, radius + 4f, edgePaint)
        ringPaint.color = Color.rgb(43, 54, 72)
        canvas.drawArc(bounds, 135f, 270f, false, ringPaint)
        ringPaint.color = accent
        canvas.drawArc(bounds, 135f, 270f * value, false, ringPaint)

        canvas.drawCircle(cx, cy, radius - 5f, bodyPaint)
        val angle = Math.toRadians((135f + 270f * value - 90f).toDouble())
        val px = cx + cos(angle).toFloat() * (radius - 8f)
        val py = cy + sin(angle).toFloat() * (radius - 8f)
        canvas.drawLine(cx, cy, px, py, pointerPaint)
        canvas.drawCircle(cx, cy, 3.5f, pointerPaint)

        canvas.drawText(caption, cx, height - 15f, captionPaint)
        canvas.drawText("%d%%".format((value * 100f).toInt()), cx, height - 3f, valuePaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val cx = width / 2f
                val cy = min(width.toFloat(), (height - 30f).coerceAtLeast(24f)) * 0.39f + 11f
                val angle = Math.toDegrees(atan2((event.y - cy).toDouble(), (event.x - cx).toDouble()))
                var normalized = ((angle + 135.0 + 360.0) % 360.0) / 270.0
                normalized = normalized.coerceIn(0.0, 1.0)
                value = normalized.toFloat()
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