package com.chuangge.yunyu

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class CycleInfo(
    val cycleStart: LocalDate,
    val dayOfCycle: Int,
    val ovulationDay: Int,
    val ovulationDate: LocalDate,      // 本周期预计排卵日
    val nextOvulationDate: LocalDate,  // 下一次预计排卵日（含今天）
    val nextPeriodDate: LocalDate,     // 下一次预计经期开始日
    val isPeriodPred: Boolean,
    val isFertile: Boolean,            // 易孕期（排卵日前5天至排卵日，且非经期）
    val isOvulationPred: Boolean,
    val phaseLabel: String
)

object CycleCalc {
    val FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    fun fmt(d: LocalDate): String = d.format(FMT)
    fun parse(s: String): LocalDate? = try {
        if (s.isBlank()) null else LocalDate.parse(s, FMT)
    } catch (_: Exception) {
        null
    }

    /**
     * 周期推算：黄体期按 14 天计，排卵日 = 周期长度 - 14（从周期第 1 天起算）。
     * 易孕期 = 排卵日前 5 天至排卵日当天，且排除预计月经期。
     */
    fun cycleInfo(date: LocalDate, s: CycleSettings): CycleInfo {
        val cycleLength = s.cycleLength.coerceIn(15, 60)
        val periodLength = s.periodLength.coerceIn(1, 14)
        val lps = parse(s.lastPeriodStart) ?: date.minusDays(8)
        val ovulationDay = (cycleLength - 14).coerceIn(periodLength + 2, cycleLength - 1)
        val fertileStart = ovulationDay - 5

        val daysSince = ChronoUnit.DAYS.between(lps, date)
        val idx = Math.floorMod(daysSince, cycleLength.toLong()).toInt()
        val dayOfCycle = idx + 1
        val cycleStart = date.minusDays(idx.toLong())
        val ovulationDate = cycleStart.plusDays((ovulationDay - 1).toLong())
        val nextOvulationDate = if (ovulationDate.isBefore(date)) {
            ovulationDate.plusDays(cycleLength.toLong())
        } else ovulationDate
        val nextPeriodDate = cycleStart.plusDays(cycleLength.toLong())

        val isPeriodPred = dayOfCycle <= periodLength
        val isOvulationPred = dayOfCycle == ovulationDay
        val isFertile = dayOfCycle in fertileStart..ovulationDay && !isPeriodPred
        val phaseLabel = when {
            isPeriodPred -> "预计月经期"
            isOvulationPred -> "预计排卵日"
            isFertile -> "易孕期"
            dayOfCycle < fertileStart -> "卵泡期"
            else -> "黄体期"
        }
        return CycleInfo(
            cycleStart, dayOfCycle, ovulationDay, ovulationDate, nextOvulationDate,
            nextPeriodDate, isPeriodPred, isFertile, isOvulationPred, phaseLabel
        )
    }

    /** 判断某天是否应服用某药 */
    fun isScheduled(med: Medication, date: LocalDate): Boolean {
        if (!med.active) return false
        val start = parse(med.startDate)
        if (start != null && date.isBefore(start)) return false
        return when (med.freqType) {
            FREQ_DAILY -> true
            FREQ_EVERY_OTHER -> {
                if (start == null) true
                else ChronoUnit.DAYS.between(start, date) % 2L == 0L
            }
            FREQ_WEEKLY -> med.weekDays.contains(date.dayOfWeek.value)
            else -> true
        }
    }

    fun freqSummary(med: Medication): String {
        val base = when (med.freqType) {
            FREQ_DAILY -> "每天"
            FREQ_EVERY_OTHER -> "隔天一次"
            FREQ_WEEKLY -> {
                if (med.weekDays.isEmpty()) "未指定周几"
                else {
                    val names = mapOf(1 to "一", 2 to "二", 3 to "三", 4 to "四", 5 to "五", 6 to "六", 7 to "日")
                    "每周" + med.weekDays.sorted().joinToString("、") { names[it] ?: "" }
                }
            }
            else -> "每天"
        }
        val times = med.times.sorted().joinToString(" / ")
        return if (times.isEmpty()) base else "$base · $times"
    }

    fun lhLabel(code: String): String = LH_OPTIONS[code] ?: "未测"

    /** 根据记录的经期出血聚类（连续出血算一次月经），估算平均周期长度 */
    fun estimateCycleLength(records: Map<String, DailyRecord>, fallback: Int): Int {
        val periodDays = records.filterValues { it.menstruation }.keys
            .mapNotNull { parse(it) }.sorted()
        if (periodDays.size < 2) return fallback
        val starts = mutableListOf<LocalDate>()
        for (d in periodDays) {
            val prev = starts.lastOrNull()
            if (prev == null || ChronoUnit.DAYS.between(prev, d) > 5) {
                starts.add(d)
            }
        }
        if (starts.size < 2) return fallback
        val gaps = mutableListOf<Int>()
        for (i in 1 until starts.size) {
            val g = ChronoUnit.DAYS.between(starts[i - 1], starts[i]).toInt()
            if (g in 18..45) gaps.add(g)
        }
        if (gaps.isEmpty()) return fallback
        return gaps.average().roundToInt().coerceIn(15, 60)
    }

    fun checkKey(date: String, medId: String, time: String): String = "$date|$medId|$time"

    /** 计算指定日期、指定成员（owner=null 表示全部）的应服次数与已打卡次数 */
    fun countScheduledChecks(
        date: LocalDate,
        meds: List<Medication>,
        checks: Set<String>,
        owner: String? = null
    ): Pair<Int, Int> {
        var total = 0
        var done = 0
        val ds = fmt(date)
        for (m in meds) {
            if (!m.active) continue
            if (owner != null && m.owner != owner) continue
            if (!isScheduled(m, date)) continue
            for (t in m.times.toSet()) {
                total++
                if (checks.contains(checkKey(ds, m.id, t))) done++
            }
        }
        return done to total
    }

    /** 连续两人全部服药全勤的天数（今天若还未全勤，从昨天往前算） */
    fun consecutiveFullDays(meds: List<Medication>, checks: Set<String>, today: LocalDate): Int {
        var day = today
        val (done0, total0) = countScheduledChecks(day, meds, checks, null)
        if (total0 == 0 || done0 < total0) day = day.minusDays(1)
        var streak = 0
        while (streak < 3650) {
            val (d, t) = countScheduledChecks(day, meds, checks, null)
            if (t > 0 && d == t) {
                streak++
                day = day.minusDays(1)
            } else break
        }
        return streak
    }

    fun tryMonthsText(tryStart: LocalDate?, today: LocalDate): String {
        if (tryStart == null) return ""
        if (today.isBefore(tryStart)) return "备孕准备中"
        val months = ChronoUnit.MONTHS.between(tryStart, today).toInt()
        val years = months / 12
        val remM = months % 12
        return when {
            years > 0 && remM > 0 -> "备孕第 ${years}年${remM}个月"
            years > 0 -> "备孕第 ${years}年"
            remM >= 1 -> "备孕第 ${remM + 1}个月"
            else -> "备孕第 ${max(1, (ChronoUnit.DAYS.between(tryStart, today) + 1).toInt())}天"
        }
    }

    fun clamp(v: Int, lo: Int, hi: Int) = max(lo, min(hi, v))
}
