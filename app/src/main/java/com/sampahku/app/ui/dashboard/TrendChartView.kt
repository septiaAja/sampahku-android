package com.sampahku.app.ui.dashboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import java.util.Locale

class TrendChartView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    data class ChartPoint(val label: String, val value: Float)

    private var points: List<ChartPoint> = emptyList()
    private val density = resources.displayMetrics.density

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E2E8F0")
        strokeWidth = 1f * density
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(4f * density, 4f * density), 0f)
    }

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#059669")
        strokeWidth = 3.5f * density
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val dotOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#059669")
        style = Paint.Style.FILL
    }

    private val dotInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#ECFDF5")
        style = Paint.Style.FILL
    }

    private val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#A7F3D0")
        strokeWidth = 1f * density
        style = Paint.Style.STROKE
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        textSize = 10.5f * density
        textAlign = Paint.Align.CENTER
    }

    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#047857")
        textSize = 9.5f * density
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    fun setData(data: List<ChartPoint>) {
        points = data
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (points.isEmpty()) return

        val paddingLeft = 24f * density
        val paddingRight = 24f * density
        val paddingTop = 32f * density
        val paddingBottom = 28f * density

        val chartWidth = width - paddingLeft - paddingRight
        val chartHeight = height - paddingTop - paddingBottom

        val maxValue = points.maxOfOrNull { it.value }?.takeIf { it > 0f } ?: 1f

        // Draw 3 horizontal grid lines
        for (i in 0..3) {
            val y = paddingTop + chartHeight * (1f - i / 3f)
            canvas.drawLine(paddingLeft, y, width - paddingRight, y, gridPaint)
        }

        val count = points.size
        val stepX = if (count > 1) chartWidth / (count - 1) else chartWidth

        val coords = points.mapIndexed { i, p ->
            val x = paddingLeft + i * stepX
            val y = paddingTop + chartHeight - (p.value / maxValue * chartHeight)
            PointF(x, y)
        }

        // Build smooth Cubic Bezier trend path & fill path
        val path = Path()
        val fillPath = Path()

        coords.forEachIndexed { i, pt ->
            if (i == 0) {
                path.moveTo(pt.x, pt.y)
                fillPath.moveTo(pt.x, paddingTop + chartHeight)
                fillPath.lineTo(pt.x, pt.y)
            } else {
                val prev = coords[i - 1]
                val controlX1 = prev.x + (pt.x - prev.x) / 2f
                val controlY1 = prev.y
                val controlX2 = prev.x + (pt.x - prev.x) / 2f
                val controlY2 = pt.y
                path.cubicTo(controlX1, controlY1, controlX2, controlY2, pt.x, pt.y)
                fillPath.cubicTo(controlX1, controlY1, controlX2, controlY2, pt.x, pt.y)
            }

            if (i == coords.size - 1) {
                fillPath.lineTo(pt.x, paddingTop + chartHeight)
                fillPath.close()
            }
        }

        // Draw gradient area under trend line
        fillPaint.shader = LinearGradient(
            0f, paddingTop, 0f, paddingTop + chartHeight,
            Color.parseColor("#40059669"),
            Color.parseColor("#00059669"),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(fillPath, fillPaint)

        // Draw trend curve line
        canvas.drawPath(path, linePaint)

        // Draw dots, value pills, and X-axis labels
        coords.forEachIndexed { i, pt ->
            val point = points[i]

            // Glowing dot on trend line
            canvas.drawCircle(pt.x, pt.y, 5.5f * density, dotOuterPaint)
            canvas.drawCircle(pt.x, pt.y, 2.5f * density, dotInnerPaint)

            // Value badge pill above active points
            if (point.value > 0f) {
                val valStr = if (point.value % 1f == 0f) "${point.value.toInt()} Kg" else String.format(Locale.US, "%.1f Kg", point.value)
                val textWidth = valuePaint.measureText(valStr)
                val pillWidth = textWidth + 10f * density
                val pillHeight = 16f * density
                val pillRect = RectF(
                    pt.x - pillWidth / 2f,
                    (pt.y - pillHeight - 6f * density).coerceAtLeast(2f * density),
                    pt.x + pillWidth / 2f,
                    (pt.y - 6f * density).coerceAtLeast(2f * density + pillHeight)
                )
                canvas.drawRoundRect(pillRect, 5f * density, 5f * density, pillBgPaint)
                canvas.drawRoundRect(pillRect, 5f * density, 5f * density, pillBorderPaint)

                val fontMetrics = valuePaint.fontMetrics
                val baseline = pillRect.centerY() - (fontMetrics.descent + fontMetrics.ascent) / 2f
                canvas.drawText(valStr, pt.x, baseline, valuePaint)
            }

            // X-axis label
            val displayLabel = if (count > 8 && point.label.length > 3) point.label.take(3) else point.label
            canvas.drawText(displayLabel, pt.x, height - 6f * density, labelPaint)
        }
    }
}
