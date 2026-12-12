package com.djfulanipro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

/** A touch-operated neon rotary control for the NextGen studio. */
internal class StudioKnobView(
    context: Context,
    private val caption: String,
    private val accent: Int,
    initialValue: Float = 0.5f,
    private val onValueChanged: (Float) -> Unit
) : View(context) {
    private var value = initialValue.coerceIn(0f, 1f)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5f }
    private val shell = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(20, 27, 40) }
    private val face = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(5, 10, 18) }
    private val pointer = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = 3.5f; strokeCap = Paint.Cap.ROUND }
    private val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 11f; isFakeBoldText = true
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.LTGRAY; textAlign = Paint.Align.CENTER; textSize = 9f
    }
    private val bounds = RectF()

    fun setValue(next: Float) {
        value = next.coerceIn(0f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val diameter = min(width.toFloat(), (height - 24f).coerceAtLeast(1f)) * 0.82f
        val cx = width / 2f
        val cy = (height - 18f) / 2f
        val radius = diameter / 2f
        canvas.drawCircle(cx, cy, radius + 5f, shell)
        canvas.drawCircle(cx, cy, radius, face)
        bounds.set(cx - radius - 2f, cy - radius - 2f, cx + radius + 2f, cy + radius + 2f)
        ring.color = Color.rgb(48, 62, 82)
        canvas.drawArc(bounds, 135f, 270f, false, ring)
        ring.color = accent
        canvas.drawArc(bounds, 135f, value * 270f, false, ring)
        val angle = Math.toRadians((135f + value * 270f).toDouble())
        val inner = radius * 0.18f
        val outer = radius * 0.72f
        canvas.drawLine(
            cx + kotlin.math.cos(angle).toFloat() * inner,
            cy + kotlin.math.sin(angle).toFloat() * inner,
            cx + kotlin.math.cos(angle).toFloat() * outer,
            cy + kotlin.math.sin(angle).toFloat() * outer,
            pointer
        )
        canvas.drawCircle(cx, cy, radius * 0.10f, pointer)
        canvas.drawText(caption, cx, height - 13f, captionPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val usableTop = height * 0.10f
                val usableBottom = height * 0.78f
                value = (1f - ((event.y - usableTop) / (usableBottom - usableTop))).coerceIn(0f, 1f)
                onValueChanged(value)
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

/** Vertical fader with a touch target that works on compact landscape screens. */
internal class StudioFaderView(
    context: Context,
    private val accent: Int,
    initialValue: Float = 0.5f,
    private val onValueChanged: (Float) -> Unit
) : View(context) {
    private var value = initialValue.coerceIn(0f, 1f)
    private val rail = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(43, 54, 72); strokeWidth = 5f; strokeCap = Paint.Cap.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent; strokeWidth = 4f; strokeCap = Paint.Cap.ROUND
    }
    private val handle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(185, 199, 218) }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(23, 32, 47); style = Paint.Style.STROKE; strokeWidth = 2f
    }

    fun setValue(next: Float) {
        value = next.coerceIn(0f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val top = 10f
        val bottom = (height - 10f).coerceAtLeast(top + 1f)
        val y = bottom - value * (bottom - top)
        canvas.drawLine(cx, top, cx, bottom, rail)
        canvas.drawLine(cx, y, cx, bottom, fill)
        val rect = RectF(cx - width * 0.34f, y - 8f, cx + width * 0.34f, y + 8f)
        canvas.drawRoundRect(rect, 4f, 4f, handle)
        canvas.drawRoundRect(rect, 4f, 4f, edge)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN ||
            event.actionMasked == MotionEvent.ACTION_MOVE) {
            val top = 10f
            val bottom = (height - 10f).coerceAtLeast(top + 1f)
            value = (1f - ((event.y - top) / (bottom - top))).coerceIn(0f, 1f)
            onValueChanged(value)
            invalidate()
            return true
        }
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            performClick()
            return true
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
