package com.sampahku.app.ui.dashboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import java.util.Locale

class BarChartView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    data class BarData(val label: String, val value: Float, val color: Int)

    private var items: List<BarData> = emptyList()
    private val density = resources.displayMetrics.density

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E5E9F0")
        strokeWidth = 1f * density
        style = Paint.Style.STROKE
    }

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        textSize = 10.5f * density
        textAlign = Paint.Align.CENTER
    }

    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E293B")
        textSize = 10.5f * density
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    fun setData(data: List<BarData>) {
        items = data
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (items.isEmpty()) return

        val paddingLeft = 12f * density
        val paddingRight = 12f * density
        val paddingTop = 26f * density
        val paddingBottom = 26f * density

        val chartWidth = width - paddingLeft - paddingRight
        val chartHeight = height - paddingTop - paddingBottom

        val maxValue = items.maxOfOrNull { it.value }?.takeIf { it > 0f } ?: 1f

        // Draw horizontal background grid lines
        for (i in 0..3) {
            val y = paddingTop + chartHeight * (1f - i / 3f)
            canvas.drawLine(paddingLeft, y, width - paddingRight, y, gridPaint)
        }

        val count = items.size
        val itemWidth = chartWidth / count
        val barWidth = (itemWidth * 0.48f).coerceAtMost(28f * density)

        items.forEachIndexed { i, bar ->
            val centerX = paddingLeft + i * itemWidth + itemWidth / 2f
            val left = centerX - barWidth / 2f
            val right = centerX + barWidth / 2f

            val barHeight = (bar.value / maxValue) * chartHeight
            val top = paddingTop + chartHeight - barHeight
            val bottom = paddingTop + chartHeight

            if (bar.value > 0f) {
                val shader = LinearGradient(
                    centerX, top, centerX, bottom,
                    bar.color,
                    adjustAlpha(bar.color, 0.65f),
                    Shader.TileMode.CLAMP
                )
                barPaint.shader = shader
                val rectF = RectF(left, top, right, bottom)
                canvas.drawRoundRect(rectF, 10f * density, 10f * density, barPaint)

                // Value text above bar
                val valStr = if (bar.value % 1f == 0f) "${bar.value.toInt()} Kg" else String.format(Locale.US, "%.1f Kg", bar.value)
                canvas.drawText(valStr, centerX, top - 6f * density, valuePaint)
            } else {
                val rectF = RectF(left, bottom - 4f * density, right, bottom)
                barPaint.shader = null
                barPaint.color = Color.parseColor("#E2E8F0")
                canvas.drawRoundRect(rectF, 4f * density, 4f * density, barPaint)
                canvas.drawText("0", centerX, bottom - 6f * density, labelPaint)
            }

            // Label text below bar
            val displayLabel = if (bar.label.length > 7) bar.label.take(6) + "…" else bar.label
            canvas.drawText(displayLabel, centerX, height - 6f * density, labelPaint)
        }
    }

    private fun adjustAlpha(color: Int, factor: Float): Int {
        val alpha = Math.round(Color.alpha(color) * factor)
        val red = Color.red(color)
        val green = Color.green(color)
        val blue = Color.blue(color)
        return Color.argb(alpha, red, green, blue)
    }
}
