package com.chuangge.yunyu

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.chuangge.yunyu.databinding.FragmentCalendarBinding
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

class CalendarFragment : Fragment() {

    private lateinit var binding: FragmentCalendarBinding
    private var displayedMonth: YearMonth = YearMonth.now()
    private var selectedDate: LocalDate = LocalDate.now()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = FragmentCalendarBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val cal = binding.calendarView
        cal.cellProvider = { d -> buildCellData(d) }
        cal.selectedDate = selectedDate
        cal.yearMonth = displayedMonth

        cal.onDateClick = { d ->
            selectedDate = d
            if (YearMonth.from(d) != displayedMonth) displayedMonth = YearMonth.from(d)
            refresh()
        }
        cal.onDateLongClick = { d ->
            val ds = CycleCalc.fmt(d)
            val r = Repo.recordFor(ds, true)!!
            r.menstruation = !r.menstruation
            Repo.saveRecord(requireContext(), ds, r)
            Toast.makeText(requireContext(), if (r.menstruation) "${mdText(d)} 已标记经期出血" else "${mdText(d)} 已取消经期出血标记", Toast.LENGTH_SHORT).show()
            refresh()
        }

        binding.btnPrevMonth.setOnClickListener {
            displayedMonth = displayedMonth.minusMonths(1)
            selectedDate = displayedMonth.atDay(1)
            refresh()
        }
        binding.btnNextMonth.setOnClickListener {
            displayedMonth = displayedMonth.plusMonths(1)
            selectedDate = displayedMonth.atDay(1)
            refresh()
        }
        binding.btnTodayMonth.setOnClickListener {
            displayedMonth = YearMonth.now()
            selectedDate = LocalDate.now()
            refresh()
        }
        binding.btnCycleSettings.setOnClickListener {
            CycleSettingsDialog().show(parentFragmentManager, "cycle_settings")
        }
        binding.btnEditDay.setOnClickListener {
            DayDetailBottomSheet.newInstance(CycleCalc.fmt(selectedDate)).show(parentFragmentManager, "day_detail")
        }

        parentFragmentManager.setFragmentResultListener("data_changed", viewLifecycleOwner) { _, _ ->
            if (isAdded) refresh()
        }
        refresh()
    }

    override fun onResume() {
        super.onResume()
        if (isAdded && ::binding.isInitialized) refresh()
    }

    private fun buildCellData(d: LocalDate): DayCellData {
        val info = CycleCalc.cycleInfo(d, Repo.settings)
        val r = Repo.records[CycleCalc.fmt(d)]
        val (done, total) = CycleCalc.countScheduledChecks(d, Repo.medications, Repo.checkSet(), null)
        return DayCellData(
            actualPeriod = r?.menstruation == true,
            predPeriod = info.isPeriodPred,
            ovulation = info.isOvulationPred,
            fertile = info.isFertile,
            intimacy = r?.intimacy == true,
            medAll = total > 0 && done == total,
            medPartial = done > 0 && done < total,
            lhStrong = r?.lh == "strong" || r?.lh == "pos"
        )
    }

    private fun refresh() {
        if (!isAdded || !::binding.isInitialized) return
        binding.tvMonthTitle.text = "${displayedMonth.year}年${displayedMonth.monthValue}月"
        val cal = binding.calendarView
        cal.yearMonth = displayedMonth
        cal.selectedDate = selectedDate
        cal.invalidate()

        val info = CycleCalc.cycleInfo(selectedDate, Repo.settings)
        binding.tvSelDateTitle.text = "${mdText(selectedDate)} ${weekdayCn(selectedDate)}"
        val actualPeriod = Repo.records[CycleCalc.fmt(selectedDate)]?.menstruation == true
        binding.tvSelPhase.text = if (actualPeriod) "经期出血中 · 周期第 ${info.dayOfCycle} 天" else "${info.phaseLabel} · 周期第 ${info.dayOfCycle} 天"

        val r = Repo.records[CycleCalc.fmt(selectedDate)]
        val lines = mutableListOf<String>()
        if (r != null) {
            if (r.temperature.isNotBlank()) lines.add("🌡 基础体温：${r.temperature} ℃")
            if (r.lh.isNotBlank()) lines.add("🧪 排卵试纸：${CycleCalc.lhLabel(r.lh)}")
            if (r.intimacy) lines.add("❤ 同房：是")
            if (r.menstruation) lines.add("🩸 经期出血：是")
            if (r.symptoms.isNotEmpty()) lines.add("🏷 状态：" + r.symptoms.joinToString("、"))
            if (r.note.isNotBlank()) lines.add("📝 备注：" + r.note)
        }
        binding.tvSelDetail.text = if (lines.isEmpty()) {
            "当天还未记录备孕详情，点击下面按钮添加"
        } else lines.joinToString("\n")

        val (done, total) = CycleCalc.countScheduledChecks(selectedDate, Repo.medications, Repo.checkSet(), null)
        binding.tvSelMeds.text = if (total > 0) "当日服药打卡：已完成 $done / $total 次（点下方按钮可直接打卡）" else "当天无排期服药项目"
    }
}
