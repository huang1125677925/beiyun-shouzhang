package com.chuangge.yunyu

import android.app.TimePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.chuangge.yunyu.databinding.ActivityMedEditBinding
import com.google.android.material.chip.Chip
import java.time.LocalDate
import java.util.UUID

class MedEditActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_MED_ID = "extra_med_id"
    }

    private lateinit var binding: ActivityMedEditBinding
    private var editingId: String? = null
    private var selectedStartDate: LocalDate = LocalDate.now()
    private val selectedTimes = linkedSetOf<String>()
    private val selectedWeekDays = mutableSetOf<Int>()
    private val usageValues = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Repo.init(this)
        binding = ActivityMedEditBinding.inflate(layoutInflater)
        setContentView(binding.root)

        editingId = intent.getStringExtra(EXTRA_MED_ID)
        val existing = Repo.medications.find { it.id == editingId }

        binding.rbHusband.text = Repo.ownerName(OWNER_HUSBAND)
        binding.rbWife.text = Repo.ownerName(OWNER_WIFE)

        if (existing != null) {
            binding.tvEditTitle.text = "编辑用药"
            binding.btnDeleteMed.visibility = View.VISIBLE
            if (existing.owner == OWNER_HUSBAND) binding.rbHusband.isChecked = true else binding.rbWife.isChecked = true
            binding.etMedName.setText(existing.name)
            binding.etDosage.setText(existing.dosage)
            selectedTimes.addAll(existing.times)
            selectedWeekDays.addAll(existing.weekDays)
            selectedStartDate = CycleCalc.parse(existing.startDate) ?: LocalDate.now()
            binding.etMedNote.setText(existing.note)
            when (existing.freqType) {
                FREQ_EVERY_OTHER -> binding.rbEveryOther.isChecked = true
                FREQ_WEEKLY -> binding.rbWeekly.isChecked = true
                else -> binding.rbDaily.isChecked = true
            }
        } else {
            binding.rbHusband.isChecked = true
            binding.rbDaily.isChecked = true
            selectedTimes.add("08:00")
            selectedStartDate = LocalDate.now()
        }
        binding.btnStartDate.text = "起始日期：${CycleCalc.fmt(selectedStartDate)}"

        // 快捷名称标签
        for (name in QUICK_MED_NAMES) {
            val chip = makeAssistChip(this, name)
            chip.setOnClickListener {
                binding.etMedName.setText(name)
                binding.etMedName.setSelection(name.length)
            }
            binding.chipGroupNamePresets.addView(chip)
        }

        // 用法标签（单选）
        binding.chipGroupUsage.isSingleSelection = true
        usageValues.clear()
        usageValues.addAll(USAGE_OPTIONS)
        val currentUsage = existing?.usageTag ?: "饭后"
        for (u in usageValues) {
            val chip = makeFilterChip(this, u, u == currentUsage)
            binding.chipGroupUsage.addView(chip)
        }

        // 周几多选
        val dayNames = mapOf(1 to "周一", 2 to "周二", 3 to "周三", 4 to "周四", 5 to "周五", 6 to "周六", 7 to "周日")
        for (i in 1..7) {
            val chip = makeFilterChip(this, dayNames[i]!!, selectedWeekDays.contains(i))
            chip.tag = i
            chip.setOnCheckedChangeListener { c, checked ->
                val d = c.tag as Int
                if (checked) selectedWeekDays.add(d) else selectedWeekDays.remove(d)
            }
            binding.chipGroupWeekDays.addView(chip)
        }

        binding.chipGroupTimes.isSingleSelection = false
        renderTimeChips()

        binding.rgFreq.setOnCheckedChangeListener { _: RadioGroup, checkedId ->
            binding.chipGroupWeekDays.visibility = if (checkedId == R.id.rbWeekly) View.VISIBLE else View.GONE
        }
        binding.chipGroupWeekDays.visibility =
            if (binding.rgFreq.checkedRadioButtonId == R.id.rbWeekly) View.VISIBLE else View.GONE

        binding.btnStartDate.setOnClickListener {
            showDatePicker(this, selectedStartDate) { d ->
                selectedStartDate = d
                binding.btnStartDate.text = "起始日期：${CycleCalc.fmt(d)}"
            }
        }

        binding.btnAddCustomTime.setOnClickListener {
            TimePickerDialog(this, { _, hour, minute ->
                val t = String.format("%02d:%02d", hour, minute)
                selectedTimes.add(t)
                renderTimeChips()
            }, 21, 0, true).show()
        }

        binding.btnBack.setOnClickListener { finish() }
        binding.btnDeleteMed.setOnClickListener {
            val id = editingId ?: return@setOnClickListener
            AlertDialog.Builder(this)
                .setTitle("删除该用药项目？")
                .setMessage("删除后该项目及其历史打卡记录将不再显示。若只是暂时不吃，可在列表关闭「启用」开关。")
                .setPositiveButton("确认删除") { _, _ ->
                    Repo.deleteMedication(this, id)
                    finish()
                }
                .setNegativeButton("取消", null)
                .show()
        }

        binding.btnSaveMed.setOnClickListener {
            val name = binding.etMedName.text?.toString()?.trim().orEmpty()
            if (name.isEmpty()) {
                Toast.makeText(this, "请填写药品或补剂名称", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (selectedTimes.isEmpty()) {
                Toast.makeText(this, "请至少勾选一个每日服药时段", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val freq = when (binding.rgFreq.checkedRadioButtonId) {
                R.id.rbEveryOther -> FREQ_EVERY_OTHER
                R.id.rbWeekly -> FREQ_WEEKLY
                else -> FREQ_DAILY
            }
            if (freq == FREQ_WEEKLY && selectedWeekDays.isEmpty()) {
                Toast.makeText(this, "每周服用请至少选择一个星期", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val usage = findSelectedUsage()

            val owner = if (binding.rbHusband.isChecked) OWNER_HUSBAND else OWNER_WIFE
            val dosage = binding.etDosage.text?.toString()?.trim().orEmpty()
            val note = binding.etMedNote.text?.toString()?.trim().orEmpty()
            val timesSorted = selectedTimes.sorted().toMutableList()

            if (existing != null) {
                existing.owner = owner
                existing.name = name
                existing.dosage = dosage
                existing.usageTag = usage
                existing.times.clear()
                existing.times.addAll(timesSorted)
                existing.freqType = freq
                existing.weekDays.clear()
                existing.weekDays.addAll(selectedWeekDays)
                existing.startDate = CycleCalc.fmt(selectedStartDate)
                existing.note = note
                if (existing.times.isEmpty()) existing.times.add("08:00")
            } else {
                Repo.medications.add(
                    Medication(
                        id = UUID.randomUUID().toString(),
                        owner = owner,
                        name = name,
                        dosage = dosage,
                        usageTag = usage,
                        times = timesSorted,
                        freqType = freq,
                        weekDays = selectedWeekDays.toMutableSet(),
                        startDate = CycleCalc.fmt(selectedStartDate),
                        active = true,
                        note = note
                    )
                )
            }
            Repo.save(this)
            Toast.makeText(this, "已保存", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun findSelectedUsage(): String {
        for (i in 0 until binding.chipGroupUsage.childCount) {
            val child = binding.chipGroupUsage.getChildAt(i)
            if (child is Chip && child.isChecked) return child.text.toString()
        }
        return ""
    }

    private fun renderTimeChips() {
        binding.chipGroupTimes.removeAllViews()
        val all = (TIME_PRESETS + selectedTimes).distinct().sorted()
        for (t in all) {
            val chip = makeFilterChip(this, t, selectedTimes.contains(t))
            chip.setOnCheckedChangeListener { _, checked ->
                if (checked) selectedTimes.add(t) else selectedTimes.remove(t)
            }
            binding.chipGroupTimes.addView(chip)
        }
    }
}
