package com.chuangge.yunyu

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.time.LocalDate

class TodayFragment : Fragment() {

    private var filterOwner: String? = null
    private lateinit var adapter: TodayAdapter
    private val today: LocalDate get() = LocalDate.now()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return inflater.inflate(R.layout.fragment_today, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val ctx = requireContext()
        val rv = view.findViewById<RecyclerView>(R.id.rvToday)
        rv.layoutManager = LinearLayoutManager(ctx)
        adapter = TodayAdapter()
        rv.adapter = adapter

        view.findViewById<TextView>(R.id.tvDateSubtitle).text =
            "${today.year}年${today.monthValue}月${today.dayOfMonth}日 ${weekdayCn(today)}"

        view.findViewById<View>(R.id.btnCycleQuick).setOnClickListener {
            CycleSettingsDialog().show(parentFragmentManager, "cycle_settings")
        }

        val chipH = view.findViewById<Chip>(R.id.chipHusband)
        val chipW = view.findViewById<Chip>(R.id.chipWife)
        chipH.text = Repo.ownerName(OWNER_HUSBAND)
        chipW.text = Repo.ownerName(OWNER_WIFE)
        view.findViewById<ChipGroup>(R.id.chipGroupFilter).setOnCheckedStateChangeListener { _, checkedIds ->
            filterOwner = when (checkedIds.firstOrNull()) {
                R.id.chipHusband -> OWNER_HUSBAND
                R.id.chipWife -> OWNER_WIFE
                else -> null
            }
            refresh()
        }

        parentFragmentManager.setFragmentResultListener("data_changed", viewLifecycleOwner) { _, _ ->
            refresh()
        }

        refresh()
    }

    override fun onResume() {
        super.onResume()
        if (::adapter.isInitialized) refresh()
    }

    fun refresh() {
        if (!isAdded || !::adapter.isInitialized) return
        val ctx = requireContext()
        val info = CycleCalc.cycleInfo(today, Repo.settings)
        val meds = Repo.medications
            .filter { it.active && CycleCalc.isScheduled(it, today) }
            .filter { filterOwner == null || it.owner == filterOwner }
            .sortedWith(compareBy({ it.times.minOrNull() ?: "99:99" }, { if (it.owner == OWNER_HUSBAND) 0 else 1 }))

        val items = mutableListOf<Any>()
        items.add(info)
        items.add(today)
        items.addAll(meds)
        adapter.submit(items)

        val empty = view?.findViewById<TextView>(R.id.tvTodayEmpty)
        val hasMeds = meds.isNotEmpty()
        empty?.text = if (Repo.medications.none { it.active }) "还没有启用的药品\n点击「用药」页右上角「＋ 添加」" else "当前筛选下今天无需服药的项目"
        empty?.visibility = if (hasMeds) View.GONE else View.VISIBLE

        view?.findViewById<Chip>(R.id.chipHusband)?.text = Repo.ownerName(OWNER_HUSBAND)
        view?.findViewById<Chip>(R.id.chipWife)?.text = Repo.ownerName(OWNER_WIFE)
    }

    private fun openDaySheet(dateStr: String) {
        DayDetailBottomSheet.newInstance(dateStr).show(parentFragmentManager, "day_detail")
    }

    private fun quickToggleToday(type: String) {
        val ds = CycleCalc.fmt(today)
        when (type) {
            "intimacy" -> {
                val r = Repo.recordFor(ds, true)!!
                r.intimacy = !r.intimacy
                Repo.saveRecord(requireContext(), ds, r)
                Toast.makeText(requireContext(), if (r.intimacy) "已记录今日同房 ❤" else "已取消今日同房标记", Toast.LENGTH_SHORT).show()
            }
            "period" -> {
                val r = Repo.recordFor(ds, true)!!
                r.menstruation = !r.menstruation
                Repo.saveRecord(requireContext(), ds, r)
                if (r.menstruation && Repo.settings.lastPeriodStart != ds) {
                    AlertDialog.Builder(requireContext())
                        .setTitle("已标记今日经期出血")
                        .setMessage("是否同时将今天设为新的「末次月经开始日」？这会重新推算排卵期和下次经期。")
                        .setPositiveButton("设为末次月经") { _, _ ->
                            Repo.settings.lastPeriodStart = ds
                            Repo.save(requireContext())
                            parentFragmentManager.setFragmentResult("data_changed", Bundle())
                        }
                        .setNegativeButton("仅保留出血记录", null)
                        .show()
                } else {
                    Toast.makeText(requireContext(), if (r.menstruation) "已标记今日经期出血" else "已取消今日经期标记", Toast.LENGTH_SHORT).show()
                }
            }
        }
        refresh()
    }

    private fun openMedEdit(med: Medication) {
        val intent = android.content.Intent(requireContext(), MedEditActivity::class.java)
        intent.putExtra(MedEditActivity.EXTRA_MED_ID, med.id)
        startActivity(intent)
    }

    inner class TodayAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private val items = mutableListOf<Any>()
        private val TYPE_CYCLE = 0
        private val TYPE_SUMMARY = 1
        private val TYPE_MED = 2

        fun submit(newItems: List<Any>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int): Int = when (items[position]) {
            is CycleInfo -> TYPE_CYCLE
            is LocalDate -> TYPE_SUMMARY
            else -> TYPE_MED
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inf = LayoutInflater.from(parent.context)
            return when (viewType) {
                TYPE_CYCLE -> CycleVH(inf.inflate(R.layout.item_today_cycle, parent, false))
                TYPE_SUMMARY -> SummaryVH(inf.inflate(R.layout.item_today_summary, parent, false))
                else -> MedVH(inf.inflate(R.layout.item_med_today, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (holder) {
                is CycleVH -> bindCycle(holder, items[position] as CycleInfo)
                is SummaryVH -> bindSummary(holder)
                is MedVH -> bindMed(holder, items[position] as Medication)
            }
        }

        private fun bindCycle(h: CycleVH, info: CycleInfo) {
            val ctx = h.itemView.context
            h.tvPhaseTag.text = info.phaseLabel
            h.tvCycleDay.text = "周期第 ${info.dayOfCycle} 天 · 周期约 ${Repo.settings.cycleLength} 天"
            val ovDiff = java.time.temporal.ChronoUnit.DAYS.between(today, info.nextOvulationDate).toInt()
            h.tvCycleMain.text = when {
                info.isPeriodPred -> "预计处于月经期，注意保暖休息"
                ovDiff == 0 -> "今天是预计排卵日，建议结合试纸监测"
                ovDiff in 1..5 -> "距离下次预计排卵还有 $ovDiff 天（易孕窗口）"
                else -> "距下次预计排卵约 $ovDiff 天，规律作息轻松备孕"
            }
            h.tvCycleSub.text = "预计排卵：${mdText(info.nextOvulationDate)} · 预计下次经期：${mdText(info.nextPeriodDate)}"
        }

        private fun bindSummary(h: SummaryVH) {
            val ctx = h.itemView.context
            val (done, total) = CycleCalc.countScheduledChecks(today, Repo.medications, Repo.checkSet(), null)
            h.tvProgressText.text = "已完成 $done / $total 次"
            h.progress.max = maxOf(1, total)
            h.progress.setProgress(done, true)

            val (hd, ht) = CycleCalc.countScheduledChecks(today, Repo.medications, Repo.checkSet(), OWNER_HUSBAND)
            val (wd, wt) = CycleCalc.countScheduledChecks(today, Repo.medications, Repo.checkSet(), OWNER_WIFE)
            h.tvH.text = "${Repo.ownerName(OWNER_HUSBAND)}：$hd / $ht 次"
            h.tvW.text = "${Repo.ownerName(OWNER_WIFE)}：$wd / $wt 次"

            val r = Repo.records[CycleCalc.fmt(today)]
            h.tvBrief.text = if (r == null) {
                "今日暂无备孕记录，点击上方按钮快速记录"
            } else {
                val parts = mutableListOf<String>()
                if (r.temperature.isNotBlank()) parts.add("体温 ${r.temperature}℃")
                if (r.lh.isNotBlank()) parts.add("试纸 ${CycleCalc.lhLabel(r.lh)}")
                if (r.intimacy) parts.add("❤ 已同房")
                if (r.menstruation) parts.add("🩸 经期出血")
                if (r.symptoms.isNotEmpty()) parts.add(r.symptoms.take(3).joinToString("、"))
                if (parts.isEmpty()) "今日暂无备孕记录" else "今日已记：" + parts.joinToString(" · ")
            }

            h.btnTemp.setOnClickListener { openDaySheet(CycleCalc.fmt(today)) }
            h.btnLh.setOnClickListener { openDaySheet(CycleCalc.fmt(today)) }
            h.btnIntimacy.setOnClickListener { quickToggleToday("intimacy") }
            h.btnPeriod.setOnClickListener { quickToggleToday("period") }
        }

        private fun bindMed(h: MedVH, med: Medication) {
            val ctx = h.itemView.context
            val ds = CycleCalc.fmt(today)
            styleOwnerBadge(h.badge, med.owner)
            h.name.text = med.name
            h.dosage.text = listOf(med.dosage, med.usageTag).filter { it.isNotBlank() && it != "无特殊要求" }.joinToString(" · ")
            val sub = mutableListOf<String>()
            sub.add(CycleCalc.freqSummary(med))
            if (med.note.isNotBlank()) sub.add(med.note)
            h.freqNote.text = sub.joinToString("｜")

            h.chipGroup.removeAllViews()
            val sortedTimes = med.times.distinct().sorted()
            for (t in sortedTimes) {
                val chip = makeFilterChip(ctx, t, Repo.isChecked(ds, med.id, t))
                chip.layoutParams = ChipGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(ctx, 8f) }
                chip.textSize = 14f
                chip.setOnClickListener {
                    val target = chip.isChecked
                    if (target != Repo.isChecked(ds, med.id, t)) {
                        Repo.toggleCheck(ctx, ds, med.id, t)
                    }
                    updateAllBtnState(h, med)
                    refreshHeaderProgressOnly()
                }
                h.chipGroup.addView(chip)
            }
            updateAllBtnState(h, med)
            h.btnMarkAll.setOnClickListener {
                val allDone = med.times.all { Repo.isChecked(ds, med.id, it) }
                Repo.setCheckAll(ctx, ds, med, !allDone)
                notifyItemChanged(h.adapterPosition, true)
                refreshHeaderProgressOnly()
            }
        }

        private fun updateAllBtnState(h: MedVH, med: Medication) {
            val ds = CycleCalc.fmt(today)
            val allDone = med.times.isNotEmpty() && med.times.all { Repo.isChecked(ds, med.id, it) }
            h.btnMarkAll.text = if (allDone) "已全部打卡（点此撤销）" else "一键打卡全部时段"
        }

        private fun refreshHeaderProgressOnly() {
            for (i in 0 until items.size) {
                if (items[i] is LocalDate) {
                    notifyItemChanged(i)
                    break
                }
            }
            // 同步更新其余卡片的按钮文案
            for (i in 0 until items.size) {
                if (items[i] is Medication) notifyItemChanged(i, true)
            }
        }

        private inner class CycleVH(v: View) : RecyclerView.ViewHolder(v) {
            val tvPhaseTag: TextView = v.findViewById(R.id.tvPhaseTag)
            val tvCycleDay: TextView = v.findViewById(R.id.tvCycleDay)
            val tvCycleMain: TextView = v.findViewById(R.id.tvCycleMain)
            val tvCycleSub: TextView = v.findViewById(R.id.tvCycleSub)
        }

        private inner class SummaryVH(v: View) : RecyclerView.ViewHolder(v) {
            val tvProgressText: TextView = v.findViewById(R.id.tvProgressText)
            val progress: LinearProgressIndicator = v.findViewById(R.id.progressToday)
            val tvH: TextView = v.findViewById(R.id.tvHusbandRate)
            val tvW: TextView = v.findViewById(R.id.tvWifeRate)
            val btnTemp: MaterialButton = v.findViewById(R.id.btnQuickTemp)
            val btnLh: MaterialButton = v.findViewById(R.id.btnQuickLh)
            val btnIntimacy: MaterialButton = v.findViewById(R.id.btnQuickIntimacy)
            val btnPeriod: MaterialButton = v.findViewById(R.id.btnQuickPeriod)
            val tvBrief: TextView = v.findViewById(R.id.tvTodayBrief)
        }

        private inner class MedVH(v: View) : RecyclerView.ViewHolder(v) {
            val badge: TextView = v.findViewById(R.id.tvOwnerBadge)
            val name: TextView = v.findViewById(R.id.tvMedName)
            val dosage: TextView = v.findViewById(R.id.tvDosage)
            val freqNote: TextView = v.findViewById(R.id.tvFreqNote)
            val chipGroup: ChipGroup = v.findViewById(R.id.chipGroupTimes)
            val btnMarkAll: MaterialButton = v.findViewById(R.id.btnMarkAll)

            init {
                v.setOnLongClickListener {
                    val pos = bindingAdapterPosition
                    if (pos >= 0) openMedEdit(items[pos] as Medication)
                    true
                }
            }
        }
    }
}
