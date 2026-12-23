package com.chuangge.yunyu

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch

class MedsFragment : Fragment() {

    private var filterMode = 0 // 0=全部启用中, 1=老公, 2=老婆, 3=已停用
    private lateinit var adapter: MedsAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return inflater.inflate(R.layout.fragment_meds, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val ctx = requireContext()
        val rv = view.findViewById<RecyclerView>(R.id.rvMeds)
        rv.layoutManager = LinearLayoutManager(ctx)
        adapter = MedsAdapter()
        rv.adapter = adapter

        view.findViewById<View>(R.id.btnAddMed).setOnClickListener {
            val intent = Intent(ctx, MedEditActivity::class.java)
            startActivity(intent)
        }

        val chipH = view.findViewById<Chip>(R.id.chipMedHusband)
        val chipW = view.findViewById<Chip>(R.id.chipMedWife)
        chipH.text = Repo.ownerName(OWNER_HUSBAND)
        chipW.text = Repo.ownerName(OWNER_WIFE)

        view.findViewById<ChipGroup>(R.id.chipGroupMedFilter).setOnCheckedStateChangeListener { _, ids ->
            filterMode = when (ids.firstOrNull()) {
                R.id.chipMedHusband -> 1
                R.id.chipMedWife -> 2
                R.id.chipMedInactive -> 3
                else -> 0
            }
            refreshList()
        }

        refreshList()
    }

    override fun onResume() {
        super.onResume()
        if (::adapter.isInitialized) {
            view?.findViewById<Chip>(R.id.chipMedHusband)?.text = Repo.ownerName(OWNER_HUSBAND)
            view?.findViewById<Chip>(R.id.chipMedWife)?.text = Repo.ownerName(OWNER_WIFE)
            refreshList()
        }
    }

    private fun refreshList() {
        if (!isAdded || !::adapter.isInitialized) return
        val list = Repo.medications.filter { m ->
            when (filterMode) {
                1 -> m.active && m.owner == OWNER_HUSBAND
                2 -> m.active && m.owner == OWNER_WIFE
                3 -> !m.active
                else -> m.active
            }
        }.sortedWith(compareBy({ if (it.owner == OWNER_HUSBAND) 0 else 1 }, { it.name }))
        adapter.submit(list)
        view?.findViewById<TextView>(R.id.tvMedsEmpty)?.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
    }

    inner class MedsAdapter : RecyclerView.Adapter<MedsAdapter.VH>() {
        private val list = mutableListOf<Medication>()
        fun submit(newList: List<Medication>) {
            list.clear()
            list.addAll(newList)
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.item_med_manage, parent, false))

        override fun getItemCount(): Int = list.size

        override fun onBindViewHolder(h: VH, position: Int) {
            val m = list[position]
            styleOwnerBadge(h.badge, m.owner)
            h.name.text = m.name
            val dosageInfo = listOf(m.dosage, m.usageTag).filter { it.isNotBlank() && it != "无特殊要求" }.joinToString(" · ")
            h.info.text = "$dosageInfo｜${CycleCalc.freqSummary(m)}"
            h.note.text = m.note
            h.note.visibility = if (m.note.isBlank()) View.GONE else View.VISIBLE
            h.switchActive.setOnCheckedChangeListener(null)
            h.switchActive.isChecked = m.active
            h.switchActive.setOnCheckedChangeListener { _, checked ->
                m.active = checked
                Repo.save(requireContext())
                refreshList()
            }
            val open = {
                val intent = Intent(requireContext(), MedEditActivity::class.java)
                intent.putExtra(MedEditActivity.EXTRA_MED_ID, m.id)
                startActivity(intent)
            }
            h.editBtn.setOnClickListener { open() }
            h.itemView.setOnClickListener { open() }
        }

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val badge: TextView = v.findViewById(R.id.tvMedBadge)
            val name: TextView = v.findViewById(R.id.tvManageName)
            val info: TextView = v.findViewById(R.id.tvManageInfo)
            val note: TextView = v.findViewById(R.id.tvManageNote)
            val switchActive: MaterialSwitch = v.findViewById(R.id.switchActive)
            val editBtn: View = v.findViewById(R.id.btnEditMed)
        }
    }
}
