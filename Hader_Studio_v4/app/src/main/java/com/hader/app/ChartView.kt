package com.hader.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/** Equity curve; the grey line is the starting capital. */
class ChartView(context: Context, private val values: List<Double>) : View(context) {
    init { contentDescription = "Historical simulated equity curve"; isFocusable = true }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 3f }

    override fun onDraw(canvas: Canvas) {
        if (values.size < 2) return
        val low = minOf(1.0, values.minOrNull()!!)
        val range = (maxOf(1.0, values.maxOrNull()!!) - low).coerceAtLeast(1e-6)
        fun x(i: Int) = width * i / (values.size - 1f)
        fun y(v: Double) = (height - 6 - (v - low) / range * (height - 12)).toFloat()
        paint.color = Color.GRAY
        canvas.drawLine(0f, y(1.0), width.toFloat(), y(1.0), paint)
        paint.color = Color.parseColor("#5BC0DE")
        for (i in 1 until values.size) canvas.drawLine(x(i - 1), y(values[i - 1]), x(i), y(values[i]), paint)
    }
}
