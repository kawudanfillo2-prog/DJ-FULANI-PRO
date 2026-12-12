package com.djfulanipro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import kotlin.math.max
import kotlin.math.min

/**
 * Two horizontal, colour-coded deck waveforms for the Fulani DJ Mixer console.
 * The left deck is cyan and the right deck is magenta.
 */
internal class HorizontalDualWaveformView(context: Context) : View(context) {
    private val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0, 190, 255)
        strokeWidth = 2.4f
        strokeCap = Paint.Cap.ROUND
    }
    private val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(245, 35, 190)
        strokeWidth = 2.4f
        strokeCap = Paint.Cap.ROUND
    }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(45, 60, 82)
        strokeWidth = 1f
    }
    private val playheadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 1.8f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(190, 205, 225)
        textSize = 9f
        isFakeBoldText = true
    }

    private var left = FloatArray(180) { 0.035f }
    private var right = FloatArray(180) { 0.035f }
    private var leftPosition = 0f
    private var rightPosition = 0f

    fun setDeckData(index: Int, values: FloatArray, position: Float) {
        val safeValues = if (values.isEmpty()) FloatArray(180) { 0.035f } else values
        if (index == 0) {
            left = safeValues.copyOf()
            leftPosition = position.coerceIn(0f, 1f)
        } else if (index == 1) {
            right = safeValues.copyOf()
            rightPosition = position.coerceIn(0f, 1f)
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(5, 10, 19))
        if (width <= 0 || height <= 0) return

        val middleX = width / 2f
        val centerY = height / 2f
        canvas.drawLine(0f, centerY, width.toFloat(), centerY, guidePaint)
        canvas.drawLine(middleX, 0f, middleX, height.toFloat(), guidePaint)
        canvas.drawText("A", 5f, 11f, textPaint)
        canvas.drawText("B", middleX + 5f, 11f, textPaint)

        drawDeck(canvas, left, leftPosition, 0f, middleX, centerY, leftPaint)
        drawDeck(canvas, right, rightPosition, middleX, width.toFloat(), centerY, rightPaint)
    }

    private fun drawDeck(
        canvas: Canvas,
        values: FloatArray,
        position: Float,
        startX: Float,
        endX: Float,
        centerY: Float,
        paint: Paint
    ) {
        val usableWidth = (endX - startX).coerceAtLeast(1f)
        val count = min(180, max(48, (usableWidth / 2.8f).toInt()))
        for (i in 0 until count) {
            val sampleIndex = min(values.size - 1, (i.toFloat() / count * values.size).toInt())
            val amplitude = values[sampleIndex].coerceIn(0.025f, 1f)
            val x = startX + (i + 0.5f) * usableWidth / count
            val halfHeight = max(1.2f, amplitude * (height * 0.40f))
            canvas.drawLine(x, centerY - halfHeight, x, centerY + halfHeight, paint)
        }
        val cursorX = startX + position * usableWidth
        canvas.drawLine(cursorX, 0f, cursorX, height.toFloat(), playheadPaint)
    }
}
