package com.chuangge.yunyu

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.chuangge.yunyu.databinding.SheetDayDetailBinding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.chip.Chip
import java.time.LocalDate

class DayDetailBottomSheet : BottomSheetDialogFragment() {

    companion object {
        private const val ARG_DATE = "arg_date"
        fun newInstance(dateStr: String): DayDetailBottomSheet {
            return DayDetailBottomSheet().apply {
                arguments = Bundle().apply { putString(ARG_DATE, dateStr) }
            }
        }
    }

    private lateinit var binding: SheetDayDetailBinding
    private lateinit var date: LocalDate
    private val selectedSymptoms = mutableSetOf<String>()
    private var originalLh = ""

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = SheetDayDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        val dialog = dialog as? BottomSheetDialog
        dialog?.behavior?.apply {
            state = BottomSheetBehavior.STATE_EXPANDED
            skipCollapsed = true
        }
        dialog?.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        date = CycleCalc.parse(arguments?.getString(ARG_DATE) ?: "") ?: LocalDate.now()
        val ds = CycleCalc.fmt(date)
        val ctx = requireContext()

        val info = CycleCalc.cycleInfo(date, Repo.settings)
        binding.tvSheetTitle.text = "${date.year}年${date.monthValue}月${date.dayOfMonth}日 ${weekdayCn(date)}"
        binding.tvSheetPhase.text = "周期第 ${info.dayOfCycle} 天 · ${info.phaseLabel}（按周期推算）"

        val r = Repo.records[ds]
        binding.switchMenstruation.isChecked = r?.menstruation == true
        binding.etTemp.setText(r?.temperature.orEmpty())
        originalLh = r?.lh.orEmpty()
        binding.switchIntimacy.isChecked = r?.intimacy == true
        selectedSymptoms.addAll(r?.symptoms ?: emptySet())
        binding.etDayNote.setText(r?.note.orEmpty())

        // LH 单选标签
        binding.chipGroupLh.isSingleSelection = true
        binding.chipGroupLh.isSelectionRequired = true
        for ((code, label) in LH_OPTIONS) {
            val chip = makeFilterChip(ctx, label, code == originalLh)
            chip.tag = code
            binding.chipGroupLh.addView(chip)
        }
        if (binding.chipGroupLh.checkedChipId == View.NO_ID) {
            (binding.chipGroupLh.getChildAt(0) as? Chip)?.isChecked = true
        }

        // 症状多选标签
        for (s in SYMPTOM_OPTIONS) {
            val chip = makeFilterChip(ctx, s, selectedSymptoms.contains(s))
            chip.setOnCheckedChangeListener { _, checked ->
                if (checked) selectedSymptoms.add(s) else selectedSymptoms.remove(s)
            }
            binding.chipGroupSymptoms.addView(chip)
        }

        renderDayMeds()

        binding.btnSetLps.setOnClickListener {
            Repo.settings.lastPeriodStart = ds
            Repo.save(ctx)
            binding.switchMenstruation.isChecked = true
            val nr = Repo.recordFor(ds, true)!!
            nr.menstruation = true
            Repo.saveRecord(ctx, ds, nr)
            Toast.makeText(ctx, "已设为末次月经开始日（${mdText(date)}）", Toast.LENGTH_SHORT).show()
            notifyChanged()
        }

        binding.btnClearDay.setOnClickListener {
            AlertDialog.Builder(ctx)
                .setTitle("清空这天备孕记录？")
                .setMessage("将清除当天的体温、试纸、同房、经期与备注记录（不影响服药打卡）。")
                .setPositiveButton("清空") { _, _ ->
                    Repo.records.remove(ds)
                    Repo.save(ctx)
                    notifyChanged()
                    dismissAllowingStateLoss()
                }
                .setNegativeButton("取消", null)
                .show()
        }

        binding.btnSaveDay.setOnClickListener {
            val tempText = binding.etTemp.text?.toString()?.trim().orEmpty()
            if (tempText.isNotEmpty()) {
                val t = tempText.toFloatOrNull()
                if (t == null || t < 34.0f || t > 42.5f) {
                    Toast.makeText(ctx, "体温格式有误，请输入 34.0~42.5 之间的数值", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
            }
            var lhCode = ""
            for (i in 0 until binding.chipGroupLh.childCount) {
                val c = binding.chipGroupLh.getChildAt(i) as? Chip
                if (c != null && c.isChecked) {
                    lhCode = c.tag?.toString() ?: ""
                    break
                }
            }
            val nr = DailyRecord(
                temperature = tempText,
                lh = lhCode,
                intimacy = binding.switchIntimacy.isChecked,
                menstruation = binding.switchMenstruation.isChecked,
                symptoms = selectedSymptoms.toMutableSet(),
                note = binding.etDayNote.text?.toString()?.trim().orEmpty()
            )
            Repo.saveRecord(ctx, ds, nr)
            Toast.makeText(ctx, "已保存 ${mdText(date)} 的记录", Toast.LENGTH_SHORT).show()
            notifyChanged()
            dismissAllowingStateLoss()
        }
    }

    private fun renderDayMeds() {
        val ctx = requireContext()
        val ds = CycleCalc.fmt(date)
        val container = binding.layoutDayMeds
        container.removeAllViews()

        val relevant = Repo.medications.filter { m ->
            CycleCalc.isScheduled(m, date) || m.times.any { Repo.isChecked(ds, m.id, it) }
        }
        if (relevant.isEmpty()) {
            val tv = TextView(ctx)
            tv.text = "当天没有排期服药项目"
            tv.textSize = 12f
            tv.setTextColor(resources.getColor(R.color.textSub, null))
            container.addView(tv)
            return
        }
        for (m in relevant) {
            val label = TextView(ctx)
            label.text = "${Repo.ownerName(m.owner)} · ${m.name} ${m.dosage}".trim()
            label.textSize = 14f
            label.setTextColor(resources.getColor(R.color.textMain, null))
            label.setPadding(0, dp(ctx, 6f), 0, dp(ctx, 2f))
            container.addView(label)

            val cg = com.google.android.material.chip.ChipGroup(ctx)
            for (t in m.times.sorted()) {
                val chip = makeFilterChip(ctx, t, Repo.isChecked(ds, m.id, t))
                chip.setOnClickListener {
                    if (chip.isChecked != Repo.isChecked(ds, m.id, t)) {
                        Repo.toggleCheck(ctx, ds, m.id, t)
                    }
                    notifyChangedSilently()
                }
                cg.addView(chip)
            }
            container.addView(cg)
        }
    }

    private fun notifyChangedSilently() {
        parentFragmentManager.setFragmentResult("data_changed", Bundle())
    }

    private fun notifyChanged() {
        parentFragmentManager.setFragmentResult("data_changed", Bundle())
        // 重新绑定当前弹窗顶部状态显示，方便继续编辑
        if (isAdded && ::binding.isInitialized) {
            binding.tvSheetTitle.text = binding.tvSheetTitle.text
        }
    }
}
