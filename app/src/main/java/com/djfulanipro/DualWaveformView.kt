package com.djfulanipro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import kotlin.math.max
import kotlin.math.min

/** Two horizontal, side-by-side deck waveforms for the NextGen studio header. */
internal class DualWaveformView(context: Context) : View(context) {
    private val centerLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(43, 57, 76)
        strokeWidth = 1f
    }
    private val marker = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 2f
    }
    private val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0, 190, 255)
        strokeWidth = 2.5f
        strokeCap = Paint.Cap.ROUND
    }
    private val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 38, 177)
        strokeWidth = 2.5f
        strokeCap = Paint.Cap.ROUND
    }
    private var left = FloatArray(160) { 0.035f }
    private var right = FloatArray(160) { 0.035f }
    private var leftPosition = 0f
    private var rightPosition = 0f

    fun setDeckData(index: Int, values: FloatArray, position: Float, name: String) {
        if (index == 0) {
            left = values.copyOf()
            leftPosition = position.coerceIn(0f, 1f)
        } else if (index == 1) {
            right = values.copyOf()
            rightPosition = position.coerceIn(0f, 1f)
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
        canvas.drawColor(Color.rgb(4, 9, 18))
        val half = width / 2f
        val mid = height / 2f
        canvas.drawLine(0f, mid, width.toFloat(), mid, centerLine)
        drawWave(canvas, left, 0f, half, mid, leftPaint, leftPosition)
        drawWave(canvas, right, half, half, mid, rightPaint, rightPosition)
        canvas.drawLine(half, 2f, half, height - 2f, marker)
        val leftHead = (leftPosition * half).coerceIn(0f, half)
        val rightHead = half + (rightPosition * half).coerceIn(0f, half)
        canvas.drawLine(leftHead, 0f, leftHead, height.toFloat(), marker)
        canvas.drawLine(rightHead, 0f, rightHead, height.toFloat(), marker)
    }

    private fun drawWave(
        canvas: Canvas,
        values: FloatArray,
        startX: Float,
        span: Float,
        midY: Float,
        paint: Paint,
        position: Float
    ) {
        if (values.isEmpty() || span <= 0f) return
        val count = min(values.size, span.toInt().coerceAtLeast(1))
        val step = span / count
        val shift = (position * values.size).toInt()
        for (i in 0 until count) {
            val sample = (i + shift) % values.size
            val amplitude = max(0.025f, values[sample].coerceIn(0f, 1f))
            val x = startX + (i + 0.5f) * step
            val h = amplitude * (height * 0.43f)
            canvas.drawLine(x, midY - h, x, midY + h, paint)
        }
    }
}