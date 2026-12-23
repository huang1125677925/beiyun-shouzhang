package com.chuangge.yunyu

import android.app.Dialog
import android.os.Bundle
import android.view.Window
import android.widget.Toast
import androidx.fragment.app.DialogFragment
import com.chuangge.yunyu.databinding.DialogCycleSettingsBinding
import java.time.LocalDate

class CycleSettingsDialog : DialogFragment() {

    private lateinit var binding: DialogCycleSettingsBinding
    private var lpsDate: LocalDate = LocalDate.now()
    private var tryStartDate: LocalDate = LocalDate.now()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val ctx = requireContext()
        Repo.init(ctx)
        val dialog = Dialog(ctx)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        binding = DialogCycleSettingsBinding.inflate(layoutInflater)
        dialog.setContentView(binding.root)

        val s = Repo.settings
        lpsDate = CycleCalc.parse(s.lastPeriodStart) ?: LocalDate.now().minusDays(8)
        tryStartDate = CycleCalc.parse(s.tryStartDate) ?: LocalDate.now()
        binding.btnLpsDate.text = "末次月经开始日：${CycleCalc.fmt(lpsDate)}"
        binding.btnTryStartDate.text = "开始备孕日期：${CycleCalc.fmt(tryStartDate)}"
        binding.etCycleLength.setText(s.cycleLength.toString())
        binding.etPeriodLength.setText(s.periodLength.toString())

        binding.btnLpsDate.setOnClickListener {
            showDatePicker(ctx, lpsDate) { d ->
                lpsDate = d
                binding.btnLpsDate.text = "末次月经开始日：${CycleCalc.fmt(d)}"
            }
        }
        binding.btnTryStartDate.setOnClickListener {
            showDatePicker(ctx, tryStartDate) { d ->
                tryStartDate = d
                binding.btnTryStartDate.text = "开始备孕日期：${CycleCalc.fmt(d)}"
            }
        }
        binding.btnCancelCycle.setOnClickListener { dismissAllowingStateLoss() }
        binding.btnSaveCycle.setOnClickListener {
            val cl = binding.etCycleLength.text?.toString()?.toIntOrNull() ?: 28
            val pl = binding.etPeriodLength.text?.toString()?.toIntOrNull() ?: 5
            if (cl !in 15..60) {
                Toast.makeText(ctx, "周期长度建议在 15~60 天之间", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (pl !in 1..14 || pl >= cl - 5) {
                Toast.makeText(ctx, "经期持续天数应在 1~14 天且小于周期长度", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            Repo.settings.lastPeriodStart = CycleCalc.fmt(lpsDate)
            Repo.settings.cycleLength = cl
            Repo.settings.periodLength = pl
            Repo.settings.tryStartDate = CycleCalc.fmt(tryStartDate)
            Repo.save(ctx)
            parentFragmentManager.setFragmentResult("data_changed", Bundle())
            dismissAllowingStateLoss()
        }

        dialog.window?.setBackgroundDrawableResource(R.drawable.bg_dialog)
        dialog.setOnShowListener {
            val w = (ctx.resources.displayMetrics.widthPixels * 0.9).toInt()
            dialog.window?.setLayout(w, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        return dialog
    }
}
