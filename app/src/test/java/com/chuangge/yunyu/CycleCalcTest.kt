package com.chuangge.yunyu

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class CycleCalcTest {

    private fun baseSettings() = CycleSettings(
        lastPeriodStart = "2026-12-01",
        cycleLength = 28,
        periodLength = 5,
        tryStartDate = "2026-11-01"
    )

    @Test
    fun testCycleAndOvulationPrediction() {
        val s = baseSettings()
        // 12-01 是周期第 1 天（预计经期第 1 天）
        val d1 = CycleCalc.cycleInfo(LocalDate.of(2026, 12, 1), s)
        assertEquals(1, d1.dayOfCycle)
        assertTrue(d1.isPeriodPred)
        assertFalse(d1.isFertile)

        // 周期长度 28 -> 排卵日为第 14 天（12-14）
        val ov = CycleCalc.cycleInfo(LocalDate.of(2026, 12, 14), s)
        assertEquals(14, ov.dayOfCycle)
        assertTrue(ov.isOvulationPred)
        assertTrue(ov.isFertile)
        assertEquals(LocalDate.of(2026, 12, 14), ov.ovulationDate)
        assertEquals(LocalDate.of(2026, 12, 29), ov.nextPeriodDate)

        // 易孕期从排卵日前 5 天开始：第 9 天（12-09）属于易孕期，第 8 天（12-08）不属于
        assertTrue(CycleCalc.cycleInfo(LocalDate.of(2026, 12, 9), s).isFertile)
        assertFalse(CycleCalc.cycleInfo(LocalDate.of(2026, 12, 8), s).isFertile)

        // 下个月周期第 1 天为 12-29
        assertEquals(1, CycleCalc.cycleInfo(LocalDate.of(2026, 12, 29), s).dayOfCycle)
    }

    @Test
    fun testDatesBeforeLastPeriodStart() {
        val s = baseSettings().copy(lastPeriodStart = "2026-12-10")
        // 11-12 比末次月经早 28 天，恰是上一个周期第 1 天
        val prevStart = CycleCalc.cycleInfo(LocalDate.of(2026, 11, 12), s)
        assertEquals(1, prevStart.dayOfCycle)
        assertTrue(prevStart.isPeriodPred)
        val prev2 = CycleCalc.cycleInfo(LocalDate.of(2026, 11, 13), s)
        assertEquals(2, prev2.dayOfCycle)
    }

    @Test
    fun testMedicationScheduling() {
        val daily = Medication(
            id = "1", owner = OWNER_HUSBAND, name = "叶酸", dosage = "0.4mg", usageTag = "饭后",
            times = mutableListOf("08:00"), freqType = FREQ_DAILY, weekDays = mutableSetOf(),
            startDate = "2026-12-01", active = true
        )
        assertTrue(CycleCalc.isScheduled(daily, LocalDate.of(2026, 12, 5)))
        assertFalse(CycleCalc.isScheduled(daily, LocalDate.of(2026, 11, 30)))

        val everyOther = daily.copy(freqType = FREQ_EVERY_OTHER, startDate = "2026-12-10")
        assertTrue(CycleCalc.isScheduled(everyOther, LocalDate.of(2026, 12, 10)))
        assertFalse(CycleCalc.isScheduled(everyOther, LocalDate.of(2026, 12, 11)))
        assertTrue(CycleCalc.isScheduled(everyOther, LocalDate.of(2026, 12, 12)))

        // 2026-12-14 是周一(1)，12-15 周二(2)
        val weekly = daily.copy(freqType = FREQ_WEEKLY, weekDays = mutableSetOf(1, 4))
        assertTrue(CycleCalc.isScheduled(weekly, LocalDate.of(2026, 12, 14)))
        assertFalse(CycleCalc.isScheduled(weekly, LocalDate.of(2026, 12, 15)))
        assertTrue(CycleCalc.isScheduled(weekly, LocalDate.of(2026, 12, 17)))

        // 停用后不排期
        daily.active = false
        assertFalse(CycleCalc.isScheduled(daily, LocalDate.of(2026, 12, 5)))
    }

    @Test
    fun testEstimateCycleLengthFromClusters() {
        val records = mutableMapOf<String, DailyRecord>()
        // 第一次月经 12-01 ~ 12-05，第二次月经 12-29 ~ 01-02（周期 28 天）
        for (d in listOf("2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04", "2026-12-05",
            "2026-12-29", "2026-12-30", "2026-12-31", "2027-01-01", "2027-01-02")) {
            records[d] = DailyRecord(menstruation = true)
        }
        assertEquals(28, CycleCalc.estimateCycleLength(records, 26))
        // 无足够记录时返回默认值
        assertEquals(26, CycleCalc.estimateCycleLength(emptyMap(), 26))
    }

    @Test
    fun testCheckCountsAndStreak() {
        val m1 = Medication(
            id = "m1", owner = OWNER_HUSBAND, name = "A", dosage = "1", usageTag = "饭后",
            times = mutableListOf("08:00", "20:00"), freqType = FREQ_DAILY, weekDays = mutableSetOf(),
            startDate = "2026-12-01", active = true
        )
        val m2 = Medication(
            id = "m2", owner = OWNER_WIFE, name = "B", dosage = "1", usageTag = "随餐",
            times = mutableListOf("08:00"), freqType = FREQ_DAILY, weekDays = mutableSetOf(),
            startDate = "2026-12-01", active = true
        )
        val meds = listOf(m1, m2)
        val checks = mutableSetOf<String>()
        val today = LocalDate.of(2026, 12, 10)
        // 全打今天
        checks.add("2026-12-10|m1|08:00"); checks.add("2026-12-10|m1|20:00"); checks.add("2026-12-10|m2|08:00")
        assertEquals(3 to 3, CycleCalc.countScheduledChecks(today, meds, checks, null))
        assertEquals(2 to 2, CycleCalc.countScheduledChecks(today, meds, checks, OWNER_HUSBAND))
        // 昨天全打，前天少打一次 -> 连续全勤为 2 天
        checks.add("2026-12-09|m1|08:00"); checks.add("2026-12-09|m1|20:00"); checks.add("2026-12-09|m2|08:00")
        checks.add("2026-12-08|m1|08:00")
        assertEquals(2, CycleCalc.consecutiveFullDays(meds, checks, today))
        // 今天完全没打 -> 从昨天算起为 1 天
        checks.remove("2026-12-10|m1|08:00")
        assertEquals(1, CycleCalc.consecutiveFullDays(meds, checks, today))
    }
}
