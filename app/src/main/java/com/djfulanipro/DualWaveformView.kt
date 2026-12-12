package com.djfulanipro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.max
import kotlin.math.min

/** Side-by-side horizontal waveforms: blue Deck A and magenta Deck B. */
internal class DualWaveformView(context: Context) : View(context) {
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(65, 80, 100)
        strokeWidth = 1f
    }
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 2.4f
        strokeCap = Paint.Cap.ROUND
    }
    private val marker = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 2f
    }
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 11f
        isFakeBoldText = true
    }
    private var left = FloatArray(160)
    private var right = FloatArray(160)
    private var leftPosition = 0f
    private var rightPosition = 0f
    private var leftName = "DECK A • NO TRACK LOADED"
    private var rightName = "DECK B • NO TRACK LOADED"

    fun setDeckData(index: Int, values: FloatArray, position: Float, name: String) {
        if (index == 0) {
            left = values.copyOf()
            leftPosition = position.coerceIn(0f, 1f)
            leftName = name.ifBlank { "DECK A • NO TRACK LOADED" }
        } else if (index == 1) {
            right = values.copyOf()
            rightPosition = position.coerceIn(0f, 1f)
            rightName = name.ifBlank { "DECK B • NO TRACK LOADED" }
        }
        invalidate()
    }

    fun setPositions(leftValue: Float, rightValue: Float) {
        leftPosition = leftValue.coerceIn(0f, 1f)
        rightPosition = rightValue.coerceIn(0f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(3, 8, 17))
        val half = width / 2f
        val centerY = height * 0.58f
        canvas.drawLine(half, 0f, half, height.toFloat(), line)
        canvas.drawText(leftName.take(30), 8f, 15f, titlePaint)
        canvas.drawText(rightName.take(30), half + 8f, 15f, titlePaint)
        drawDeck(canvas, left, leftPosition, 0f, half, Color.rgb(0, 180, 255), centerY)
        drawDeck(canvas, right, rightPosition, half, half, Color.rgb(238, 28, 177), centerY)
    }

    private fun drawDeck(
        canvas: Canvas,
        values: FloatArray,
        position: Float,
        xStart: Float,
        panelWidth: Float,
        accent: Int,
        centerY: Float
    ) {
        canvas.drawLine(xStart + 5f, centerY, xStart + panelWidth - 5f, centerY, line)
        if (values.isNotEmpty() && values.any { it > 0.001f }) {
            val usableWidth = (panelWidth - 20f).coerceAtLeast(1f)
            val step = usableWidth / values.size.coerceAtLeast(1)
            val maxHeight = (height - 25f) * 0.43f
            for (i in values.indices) {
                val amplitude = values[i].coerceIn(0f, 1f)
                val x = xStart + 10f + (i + 0.5f) * step
                val h = max(1.5f, amplitude * maxHeight)
                val fade = if (i / values.size.toFloat() < position) 0.55f else 1f
                wavePaint.color = Color.argb(
                    (255 * fade).toInt(),
                    Color.red(accent), Color.green(accent), Color.blue(accent)
                )
                canvas.drawLine(x, centerY - h, x, centerY + h, wavePaint)
            }
        }
        val markerX = xStart + 10f + position * (panelWidth - 20f).coerceAtLeast(1f)
        canvas.drawLine(markerX, 18f, markerX, height - 2f, marker)
        canvas.drawRoundRect(
            RectF(markerX - 1.5f, 18f, markerX + 1.5f, height - 2f),
            1.5f, 1.5f, marker
        )
    }
}
