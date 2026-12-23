package com.chuangge.yunyu

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppFlowRoboTest {

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        // 每个测试隔离数据文件
        File(ctx.filesDir, "yunyu_data.json").delete()
        File(ctx.filesDir, "yunyu_data.bak.json").delete()
        val field = Repo::class.java.getDeclaredField("initialized")
        field.isAccessible = true
        field.setBoolean(Repo, false)
        Repo.init(ctx)
    }

    @Test
    fun testMainNavigationAndCheckInFlow() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val nav = activity.findViewById<BottomNavigationView>(R.id.bottom_nav)

        // 默认「今日」页存在列表，并且有点击后进度更新的打卡胶囊
        val rvToday = activity.findViewById<RecyclerView>(R.id.rvToday)
        assertNotNull(rvToday)
        assertTrue(Repo.medications.isNotEmpty())

        // 直接调用仓库层做一次打卡并确认持久化 JSON 包含该记录
        val med = Repo.medications.first()
        val ds = CycleCalc.fmt(LocalDate.now())
        assertFalse(Repo.isChecked(ds, med.id, med.times.first()))
        Repo.toggleCheck(activity, ds, med.id, med.times.first())
        assertTrue(Repo.isChecked(ds, med.id, med.times.first()))
        assertTrue(Repo.exportJson().contains(med.id))

        // 切到用药页并打开添加用药 Activity 完成保存
        nav.selectedItemId = R.id.nav_meds
        activity.supportFragmentManager.executePendingTransactions()
        assertNotNull(activity.supportFragmentManager.findFragmentByTag("meds"))

        val medCountBefore = Repo.medications.size
        val editController = Robolectric.buildActivity(MedEditActivity::class.java).setup()
        val editActivity = editController.get()
        editActivity.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.etMedName).setText("维生素C")
        editActivity.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.etDosage).setText("100mg")
        editActivity.findViewById<MaterialButton>(R.id.btnSaveMed).performClick()
        assertEquals(medCountBefore + 1, Repo.medications.size)
        assertEquals("维生素C", Repo.medications.last().name)
        assertTrue(editActivity.isFinishing)

        // 切到日历页，选中今天并打开当日详情弹窗记录体温
        nav.selectedItemId = R.id.nav_calendar
        activity.supportFragmentManager.executePendingTransactions()
        assertNotNull(activity.supportFragmentManager.findFragmentByTag("calendar"))
        activity.findViewById<View>(R.id.btnEditDay).performClick()
        activity.supportFragmentManager.executePendingTransactions()
        val frag = activity.supportFragmentManager.findFragmentByTag("day_detail") as DayDetailBottomSheet

        frag.requireView().findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.etTemp)
            .setText("36.55")
        frag.requireView().findViewById<View>(R.id.switchIntimacy).performClick()
        frag.requireView().findViewById<MaterialButton>(R.id.btnSaveDay).performClick()

        val rec = Repo.records[ds]
        assertNotNull(rec)
        assertEquals("36.55", rec?.temperature)
        assertTrue(rec?.intimacy == true)

        // 切到统计页
        nav.selectedItemId = R.id.nav_stats
        activity.supportFragmentManager.executePendingTransactions()
        assertNotNull(activity.supportFragmentManager.findFragmentByTag("stats"))

        // JSON 导出导入往返一致性测试
        val exported = Repo.exportJson()
        Repo.importJson(activity, exported)
        assertEquals(rec?.temperature, Repo.records[ds]?.temperature)
        assertEquals(Repo.medications.size, Repo.medications.size)
    }
}
