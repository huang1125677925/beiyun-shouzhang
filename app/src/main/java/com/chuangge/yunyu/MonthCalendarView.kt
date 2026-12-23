package com.chuangge.yunyu

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.YearMonth

data class DayCellData(
    val actualPeriod: Boolean = false,
    val predPeriod: Boolean = false,
    val ovulation: Boolean = false,
    val fertile: Boolean = false,
    val intimacy: Boolean = false,
    val medAll: Boolean = false,
    val medPartial: Boolean = false,
    val lhStrong: Boolean = false
)

class MonthCalendarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var yearMonth: YearMonth = YearMonth.now()
        set(value) {
            field = value
            invalidate()
        }

    var selectedDate: LocalDate = LocalDate.now()
        set(value) {
            field = value
            invalidate()
        }

    var cellProvider: (LocalDate) -> DayCellData = { DayCellData() }

    var onDateClick: (LocalDate) -> Unit = {}
    var onDateLongClick: (LocalDate) -> Unit = {}

    private val density = resources.displayMetrics.density
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()
    private var cellSize = 0f
    private val dates = mutableListOf<LocalDate>()

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            findDateAt(e.x, e.y)?.let { onDateClick(it) }
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            findDateAt(e.x, e.y)?.let { onDateLongClick(it) }
        }
    })

    init {
        strokePaint.strokeWidth = 1.8f * density
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val cs = w / 7f
        cellSize = cs
        setMeasuredDimension(w, (cs * 6).toInt())
    }

    private fun computeDates() {
        dates.clear()
        val first = yearMonth.atDay(1)
        val offset = first.dayOfWeek.value - 1 // Monday = 0
        val start = first.minusDays(offset.toLong())
        for (i in 0 until 42) dates.add(start.plusDays(i.toLong()))
    }

    private fun findDateAt(x: Float, y: Float): LocalDate? {
        if (dates.isEmpty()) computeDates()
        val col = (x / cellSize).toInt().coerceIn(0, 6)
        val row = (y / cellSize).toInt().coerceIn(0, 5)
        return dates.getOrNull(row * 7 + col)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (cellSize == 0f) cellSize = width / 7f
        computeDates()
        val today = LocalDate.now()

        val cPeriodSolid = ContextCompat.getColor(context, R.color.periodSolid)
        val cPeriodLight = ContextCompat.getColor(context, R.color.periodLight)
        val cFertile = ContextCompat.getColor(context, R.color.fertileBg)
        val cPrimary = ContextCompat.getColor(context, R.color.primary)
        val cPurple = ContextCompat.getColor(context, R.color.ovulationPurple)
        val cGreen = ContextCompat.getColor(context, R.color.medGreen)
        val cAmber = ContextCompat.getColor(context, R.color.medAmber)
        val cTextMain = ContextCompat.getColor(context, R.color.textMain)
        val cTextMuted = ContextCompat.getColor(context, R.color.textSub)
        val heartPink = ContextCompat.getColor(context, R.color.primary)

        for (index in dates.indices) {
            val d = dates[index]
            val col = index % 7
            val row = index / 7
            val left = col * cellSize
            val top = row * cellSize
            val right = left + cellSize
            val bottom = top + cellSize
            val inMonth = YearMonth.from(d) == yearMonth
            val cell = cellProvider(d)

            // 背景色块
            val bgColor = when {
                !inMonth -> 0
                cell.actualPeriod -> cPeriodSolid
                cell.predPeriod -> cPeriodLight
                cell.fertile -> cFertile
                else -> 0
            }
            if (bgColor != 0) {
                bgPaint.color = bgColor
                val pad = if (cell.actualPeriod || cell.predPeriod || cell.fertile) 2.5f * density else 0f
                rect.set(left + pad, top + pad, right - pad, bottom - pad)
                canvas.drawRoundRect(rect, 10f * density, 10f * density, bgPaint)
            }

            // 选中或今天的圆圈
            val centerX = left + cellSize / 2f
            val centerY = top + cellSize * 0.46f
            if (d == selectedDate) {
                bgPaint.color = cPrimary
                canvas.drawCircle(centerX, centerY, cellSize * 0.28f, bgPaint)
            } else if (d == today) {
                strokePaint.color = cPrimary
                canvas.drawCircle(centerX, centerY, cellSize * 0.28f, strokePaint)
            }

            // 日期数字
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.textSize = 15f * density
            textPaint.isFakeBoldText = (d == today || d == selectedDate)
            textPaint.color = when {
                d == selectedDate -> ContextCompat.getColor(context, android.R.color.white)
                !inMonth -> cTextMuted
                else -> cTextMain
            }
            val numBaseline = centerY - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(d.dayOfMonth.toString(), centerX, numBaseline, textPaint)

            // 右上角「排」标记
            if (inMonth && cell.ovulation) {
                textPaint.textAlign = Paint.Align.RIGHT
                textPaint.textSize = 10f * density
                textPaint.isFakeBoldText = true
                textPaint.color = cPurple
                canvas.drawText("排", right - 6 * density, top + 13 * density, textPaint)
            }

            // 底部标记：左❤、中服药圆点、右LH紫点
            val markerY = bottom - 10 * density
            if (inMonth && cell.intimacy) {
                textPaint.textAlign = Paint.Align.CENTER
                textPaint.textSize = 12f * density
                textPaint.isFakeBoldText = false
                textPaint.color = heartPink
                canvas.drawText("♥", left + cellSize * 0.26f, markerY + 4 * density, textPaint)
            }
            if (inMonth && (cell.medAll || cell.medPartial)) {
                bgPaint.color = if (cell.medAll) cGreen else cAmber
                canvas.drawCircle(left + cellSize * 0.50f, markerY, 3.2f * density, bgPaint)
            }
            if (inMonth && cell.lhStrong) {
                bgPaint.color = cPurple
                canvas.drawCircle(left + cellSize * 0.73f, markerY, 3.2f * density, bgPaint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(event)
        return true
    }
}
