package com.djfulanipro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.min

/** Neon BPM platter styled for the DJ Studio NextGen reference surface. */
internal class TurntableView(context: Context, private val accent: Int) : View(context) {
    private val shell = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(11, 17, 28) }
    private val vinyl = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(5, 9, 16) }
    private val groove = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(38, 49, 65); style = Paint.Style.STROKE; strokeWidth = 1f
    }
    private val neon = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent; style = Paint.Style.STROKE; strokeWidth = 5f
    }
    private val marker = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent; strokeWidth = 5f; strokeCap = Paint.Cap.ROUND
    }
    private val centerText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 28f; isFakeBoldText = true
    }
    private val subText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(184, 201, 224); textAlign = Paint.Align.CENTER; textSize = 13f
    }
    private val bounds = RectF()
    private var angle = 0f
    private var bpm = 0f

    fun setBpm(value: Float) {
        bpm = value
        invalidate()
    }

    fun setPlaying(playing: Boolean) {
        if (playing) angle = (angle + 3.2f) % 360f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) * 0.43f
        canvas.drawCircle(cx, cy, radius + 7f, shell)
        canvas.drawCircle(cx, cy, radius, vinyl)
        bounds.set(cx - radius + 2f, cy - radius + 2f, cx + radius - 2f, cy + radius - 2f)
        neon.strokeWidth = (radius * 0.035f).coerceAtLeast(3f)
        canvas.drawArc(bounds, 135f, 270f, false, neon)
        for (ring in 1..6) {
            val r = radius * (0.36f + ring * 0.075f)
            canvas.drawCircle(cx, cy, r, groove)
        }
        canvas.save()
        canvas.rotate(angle, cx, cy)
        canvas.drawLine(cx, cy - radius * 0.78f, cx, cy - radius * 0.98f, marker)
        canvas.restore()
        val inner = radius * 0.55f
        canvas.drawCircle(cx, cy, inner, shell)
        canvas.drawCircle(cx, cy, inner, groove)
        centerText.textSize = (radius * 0.34f).coerceIn(18f, 34f)
        canvas.drawText(if (bpm > 0f) "%.1f".format(bpm) else "--.-", cx, cy + centerText.textSize * 0.18f, centerText)
        subText.textSize = (radius * 0.16f).coerceIn(10f, 15f)
        canvas.drawText("BPM", cx, cy + radius * 0.34f, subText)
    }
}
