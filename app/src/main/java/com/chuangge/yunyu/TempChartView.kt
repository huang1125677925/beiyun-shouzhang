package com.chuangge.yunyu

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

data class TempPoint(
    val date: LocalDate,
    val temp: Float?,
    val lhPositive: Boolean
)

class TempChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var points: List<TempPoint> = emptyList()

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 2.4f * resources.displayMetrics.density
        style = Paint.Style.STROKE
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun setData(list: List<TempPoint>) {
        points = list
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = resources.displayMetrics.density
        val leftPad = 38 * d
        val rightPad = 10 * d
        val topPad = 14 * d
        val bottomPad = 26 * d
        val chartW = width - leftPad - rightPad
        val chartH = height - topPad - bottomPad

        val temps = points.mapNotNull { it.temp }.filter { it in 34.0f..42.5f }
        val minT = (if (temps.isEmpty()) 36.0f else (temps.minOrNull()!! - 0.12f)).coerceAtLeast(35.0f)
        val maxT = (if (temps.isEmpty()) 37.2f else (temps.maxOrNull()!! + 0.12f)).coerceAtMost(38.0f)
        val range = max(0.6f, maxT - minT)

        val cPrimary = ContextCompat.getColor(context, R.color.primary)
        val cGrid = ContextCompat.getColor(context, R.color.divider)
        val cSub = ContextCompat.getColor(context, R.color.textSub)
        val cPurple = ContextCompat.getColor(context, R.color.ovulationPurple)
        val cBg = ContextCompat.getColor(context, R.color.surface)

        fun yOf(t: Float): Float = topPad + chartH * (1f - ((t - minT) / range))
        fun xOf(i: Int): Float = leftPad + chartW * i / 13f

        // 4 条横向参考线
        textPaint.textSize = 9f * d
        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.color = cSub
        for (i in 0..3) {
            val value = minT + range * i / 3f
            val y = yOf(value)
            fillPaint.color = cGrid
            fillPaint.strokeWidth = 1f * d
            canvas.drawLine(leftPad, y, width - rightPad, y, fillPaint)
            textPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(String.format("%.2f", value), leftPad - 6 * d, y + 3 * d, textPaint)
        }

        // 日期横轴标签（隔 2 天标一个）
        textPaint.textAlign = Paint.Align.CENTER
        for (i in 0..13 step 2) {
            val p = points.getOrNull(i) ?: continue
            canvas.drawText("${p.date.monthValue}/${p.date.dayOfMonth}", xOf(i), height - 6 * d, textPaint)
        }

        // 折线连接有记录的相邻点（按索引顺序连线）
        linePaint.color = cPrimary
        val path = Path()
        var started = false
        for (i in 0..13) {
            val t = points.getOrNull(i)?.temp ?: continue
            if (t !in 34.0f..42.5f) continue
            val x = xOf(i)
            val y = yOf(t)
            if (!started) {
                path.moveTo(x, y)
                started = true
            } else {
                path.lineTo(x, y)
            }
        }
        if (started) canvas.drawPath(path, linePaint)

        // 数据点和 LH 强阳标记
        for (i in 0..13) {
            val p = points.getOrNull(i) ?: continue
            val t = p.temp
            if (t != null && t in 34.0f..42.5f) {
                val x = xOf(i)
                val y = yOf(t)
                if (p.lhPositive) {
                    fillPaint.color = cPurple
                    canvas.drawCircle(x, y, 7f * d, fillPaint)
                }
                fillPaint.color = cPrimary
                canvas.drawCircle(x, y, 4.5f * d, fillPaint)
                fillPaint.color = cBg
                canvas.drawCircle(x, y, 2f * d, fillPaint)
            } else if (p.lhPositive) {
                // 没测体温但测了 LH 强阳也画个小紫点
                fillPaint.color = cPurple
                canvas.drawCircle(xOf(i), topPad + chartH * 0.15f, 4f * d, fillPaint)
            }
        }
    }
}
