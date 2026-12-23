package com.chuangge.yunyu

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.chuangge.yunyu.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var currentTag: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Repo.init(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val tags = mapOf(
            R.id.nav_today to "today",
            R.id.nav_meds to "meds",
            R.id.nav_calendar to "calendar",
            R.id.nav_stats to "stats"
        )

        binding.bottomNav.setOnItemSelectedListener { item ->
            val tag = tags[item.itemId] ?: "today"
            switchTo(tag)
            true
        }

        if (savedInstanceState == null) {
            binding.bottomNav.selectedItemId = R.id.nav_today
        } else {
            val current = supportFragmentManager.findFragmentById(R.id.fragment_container)
            currentTag = current?.tag
        }
    }

    private fun switchTo(tag: String) {
        if (tag == currentTag && supportFragmentManager.findFragmentByTag(tag) != null) return
        currentTag = tag
        val frag: Fragment = when (tag) {
            "meds" -> MedsFragment()
            "calendar" -> CalendarFragment()
            "stats" -> StatsFragment()
            else -> TodayFragment()
        }
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, frag, tag)
            .commitAllowingStateLoss()
    }
}
