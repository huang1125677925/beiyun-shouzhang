package com.chuangge.yunyu

import android.app.DatePickerDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.chip.Chip
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

fun dp(ctx: Context, v: Float): Int = (v * ctx.resources.displayMetrics.density).toInt()



fun makeFilterChip(ctx: Context, text: String, checked: Boolean = false): Chip {
    val c = Chip(ctx, null, com.google.android.material.R.attr.chipStyle)
    c.isCheckable = true
    c.isChipIconVisible = false
    c.text = text
    c.isChecked = checked
    c.id = View.generateViewId()
    return c
}

fun makeAssistChip(ctx: Context, text: String): Chip {
    val c = Chip(ctx, null, com.google.android.material.R.attr.chipStyle)
    c.isCheckable = false
    c.isChipIconVisible = false
    c.text = text
    c.id = View.generateViewId()
    return c
}

fun styleOwnerBadge(tv: TextView, owner: String) {
    val ctx = tv.context
    tv.text = Repo.ownerName(owner)
    if (owner == OWNER_HUSBAND) {
        tv.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.husbandBg))
        tv.setTextColor(ContextCompat.getColor(ctx, R.color.husbandColor))
    } else {
        tv.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.wifeBg))
        tv.setTextColor(ContextCompat.getColor(ctx, R.color.wifeColor))
    }
}

fun weekdayCn(date: LocalDate): String {
    val names = arrayOf("星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日")
    return names[date.dayOfWeek.value - 1]
}

fun showDatePicker(ctx: Context, initial: LocalDate, onPicked: (LocalDate) -> Unit) {
    DatePickerDialog(
        ctx,
        { _, year, month, day -> onPicked(LocalDate.of(year, month + 1, day)) },
        initial.year,
        initial.monthValue - 1,
        initial.dayOfMonth
    ).show()
}

fun mdText(d: LocalDate): String = "${d.monthValue}月${d.dayOfMonth}日"
