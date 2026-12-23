package com.chuangge.yunyu

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.chuangge.yunyu.databinding.FragmentStatsBinding
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

class StatsFragment : Fragment() {

    private lateinit var binding: FragmentStatsBinding
    private var pendingExportContent: String = ""

    private val createDocLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            try {
                requireContext().contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(pendingExportContent.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(requireContext(), "导出成功", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "导出失败：${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private val openDocLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = requireContext().contentResolver.openInputStream(uri)?.use {
                    it.readBytes().toString(Charsets.UTF_8)
                }.orEmpty()
                if (!text.trim().startsWith("{")) {
                    Toast.makeText(requireContext(), "这不是有效的备份 JSON 文件", Toast.LENGTH_LONG).show()
                    return@registerForActivityResult
                }
                AlertDialog.Builder(requireContext())
                    .setTitle("确认恢复备份？")
                    .setMessage("恢复后，当前手机上的记录将被备份文件中的数据覆盖。当前数据会自动保留一份 .bak 副本。")
                    .setPositiveButton("确认恢复") { _, _ ->
                        try {
                            Repo.importJson(requireContext(), text)
                            refresh()
                            Toast.makeText(requireContext(), "数据恢复成功", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Toast.makeText(requireContext(), "恢复失败：备份格式不完整", Toast.LENGTH_LONG).show()
                        }
                    }
                    .setNegativeButton("取消", null)
                    .show()
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "读取文件失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = FragmentStatsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnSaveNames.setOnClickListener {
            val h = binding.etHusbandName.text?.toString()?.trim().orEmpty()
            val w = binding.etWifeName.text?.toString()?.trim().orEmpty()
            if (h.isNotEmpty()) Repo.settings.husbandName = h
            if (w.isNotEmpty()) Repo.settings.wifeName = w
            Repo.save(requireContext())
            Toast.makeText(requireContext(), "昵称已保存", Toast.LENGTH_SHORT).show()
        }

        binding.btnExportJson.setOnClickListener {
            pendingExportContent = Repo.exportJson()
            createDocLauncher.launch("备孕手账完整备份_${CycleCalc.fmt(LocalDate.now())}.json")
        }
        binding.btnImportJson.setOnClickListener {
            openDocLauncher.launch(arrayOf("*/*"))
        }
        binding.btnExportPregCsv.setOnClickListener {
            pendingExportContent = Repo.exportPregCsv()
            createDocLauncher.launch("备孕体温记录_${CycleCalc.fmt(LocalDate.now())}.csv")
        }
        binding.btnExportMedCsv.setOnClickListener {
            pendingExportContent = Repo.exportMedCheckCsv()
            createDocLauncher.launch("服药打卡记录_${CycleCalc.fmt(LocalDate.now())}.csv")
        }

        refresh()
    }

    override fun onResume() {
        super.onResume()
        if (isAdded && ::binding.isInitialized) refresh()
    }

    private fun refresh() {
        if (!isAdded || !::binding.isInitialized) return
        val ym = YearMonth.now()
        val today = LocalDate.now()
        val (hd, ht) = Repo.monthStats(ym, OWNER_HUSBAND)
        val (wd, wt) = Repo.monthStats(ym, OWNER_WIFE)
        val hp = if (ht > 0) (hd * 100 / ht) else 0
        val wp = if (wt > 0) (wd * 100 / wt) else 0
        binding.tvStatsMonthTitle.text = "${ym.monthValue} 月服药打卡完成率"
        binding.tvHStatsLabel.text = "${Repo.ownerName(OWNER_HUSBAND)}：$hd / $ht 次（$hp%）"
        binding.progressH.max = 100
        binding.progressH.setProgress(hp, true)
        binding.tvWStatsLabel.text = "${Repo.ownerName(OWNER_WIFE)}：$wd / $wt 次（$wp%）"
        binding.progressW.max = 100
        binding.progressW.setProgress(wp, true)
        val streak = CycleCalc.consecutiveFullDays(Repo.medications, Repo.checkSet(), today)
        binding.tvStreak.text = "两人连续全勤打卡：$streak 天（今天未打全不中断昨日连续记录）"

        // 近14天体温
        val pts = (13 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            val r = Repo.records[CycleCalc.fmt(d)]
            TempPoint(
                date = d,
                temp = r?.temperature?.toFloatOrNull(),
                lhPositive = r?.lh == "strong" || r?.lh == "pos"
            )
        }
        binding.tempChart.setData(pts)

        // 近30天小结
        val periodDays = (0 until 30).count { Repo.records[CycleCalc.fmt(today.minusDays(it.toLong()))]?.menstruation == true }
        val intimacyCnt = Repo.lastNDaysIntimacy(30)
        val lhCnt = Repo.lastNDaysLhStrong(30)
        val estCycle = CycleCalc.estimateCycleLength(Repo.records, Repo.settings.cycleLength)
        val tryText = CycleCalc.tryMonthsText(CycleCalc.parse(Repo.settings.tryStartDate), today)
        binding.tvFertilitySummary.text = buildString {
            append("同房：$intimacyCnt 次　｜　排卵试纸阳性/强阳：$lhCnt 天\n")
            append("经期出血记录：$periodDays 天\n")
            append("平均周期：当前设置 ${Repo.settings.cycleLength} 天，经期记录估算约 $estCycle 天\n")
            if (tryText.isNotEmpty()) append("备孕时长：$tryText\n")
            append("提示：黄体期高温一般持续 12~14 天，高温超过 18 天建议验孕排查。")
        }

        // 昵称编辑框只在未聚焦/首次填充时同步，避免打断输入
        if (!binding.etHusbandName.isFocused) binding.etHusbandName.setText(Repo.settings.husbandName)
        if (!binding.etWifeName.isFocused) binding.etWifeName.setText(Repo.settings.wifeName)
    }
}
