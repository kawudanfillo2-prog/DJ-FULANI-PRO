package com.djfulanipro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Neon-rimmed jog wheel used by the two main NextGen decks. */
internal class TurntableView(context: Context, private val accent: Int) : View(context) {
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }
    private val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(60, 72, 91) }
    private val vinyl = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(8, 12, 20) }
    private val groove = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(43, 53, 69)
        style = Paint.Style.STROKE
        strokeWidth = 1f
    }
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        strokeWidth = 3f
        strokeCap = Paint.Cap.ROUND
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = 20f
        isFakeBoldText = true
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(185, 205, 228)
        textAlign = Paint.Align.CENTER
        textSize = 10f
    }
    private var angle = 0f
    private var playing = false
    private var bpm = 0f

    fun setBpm(value: Float) {
        bpm = value
        invalidate()
    }

    fun setPlaying(value: Boolean) {
        playing = value
        if (playing) angle = (angle + 10f) % 360f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) * 0.44f
        val bounds = RectF(cx - radius + 3f, cy - radius + 3f, cx + radius - 3f, cy + radius - 3f)

        canvas.drawCircle(cx, cy, radius + 2f, outer)
        rim.color = accent
        rim.strokeWidth = 5f
        canvas.drawArc(bounds, 0f, 360f, false, rim)
        canvas.drawCircle(cx, cy, radius - 6f, vinyl)
        for (ring in 1..9) {
            val r = radius * (0.35f + ring * 0.055f)
            canvas.drawCircle(cx, cy, r, groove)
        }
        canvas.save()
        canvas.rotate(angle, cx, cy)
        for (mark in 0..11) {
            val a = Math.toRadians(mark * 30.0)
            val inner = radius * 0.84f
            val outerRadius = if (mark % 3 == 0) radius * 0.96f else radius * 0.90f
            canvas.drawLine(
                cx + cos(a).toFloat() * inner,
                cy + sin(a).toFloat() * inner,
                cx + cos(a).toFloat() * outerRadius,
                cy + sin(a).toFloat() * outerRadius,
                tick
            )
        }
        canvas.restore()

        canvas.drawCircle(cx, cy, radius * 0.31f, outer)
        canvas.drawCircle(cx, cy, radius * 0.27f, vinyl)
        canvas.drawCircle(cx, cy, radius * 0.045f, tick)
        canvas.drawText(if (bpm > 0f) "%.1f".format(bpm) else "--.-", cx, cy + 3f, labelPaint)
        canvas.drawText("BPM", cx, cy + radius * 0.17f, subPaint)
    }
}