package com.sampahku.app.ui.dashboard

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View

class DonutView(c: Context, a: AttributeSet?) : View(c, a) {
    private var segs: List<Pair<Float, Int>> = emptyList()
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 26f * d }

    fun set(s: List<Pair<Float, Int>>) { segs = s; invalidate() }

    override fun onDraw(cv: Canvas) {
        val sz = minOf(width, height) - p.strokeWidth
        val r = RectF((width - sz) / 2, (height - sz) / 2, (width + sz) / 2, (height + sz) / 2)
        val total = segs.sumOf { it.first.toDouble() }.toFloat()
        if (total <= 0f) { p.color = Color.parseColor("#E8EEF2"); cv.drawArc(r, 0f, 360f, false, p); return }
        var start = -90f
        segs.forEach { (v, col) -> val sw = v / total * 360f; p.color = col; cv.drawArc(r, start, sw - 1.5f, false, p); start += sw }
    }
}
