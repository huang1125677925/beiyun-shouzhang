package com.chuangge.yunyu

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.UUID

object Repo {
    private const val FILE_NAME = "yunyu_data.json"
    private const val BAK_NAME = "yunyu_data.bak.json"

    val medications = mutableListOf<Medication>()
    val records = mutableMapOf<String, DailyRecord>() // key: yyyy-MM-dd
    val checks = mutableMapOf<String, Long>()         // key: date|medId|time -> checkedAtMillis
    var settings = CycleSettings()
    private var initialized = false

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val f = File(context.filesDir, FILE_NAME)
        if (f.exists()) {
            try {
                fromJsonString(f.readText(Charsets.UTF_8))
                return
            } catch (e: Exception) {
                val bak = File(context.filesDir, BAK_NAME)
                if (bak.exists()) {
                    try {
                        fromJsonString(bak.readText(Charsets.UTF_8))
                        return
                    } catch (_: Exception) {
                    }
                }
            }
        }
        seedDefaults()
        save(context)
    }

    private fun seedDefaults() {
        val today = LocalDate.now()
        settings = CycleSettings(
            lastPeriodStart = CycleCalc.fmt(today.minusDays(8)),
            cycleLength = 28,
            periodLength = 5,
            tryStartDate = CycleCalc.fmt(today),
            husbandName = "老公",
            wifeName = "老婆"
        )
        medications.clear()
        medications.add(
            Medication(
                id = UUID.randomUUID().toString(), owner = OWNER_HUSBAND,
                name = "叶酸", dosage = "0.4mg", usageTag = "饭后",
                times = mutableListOf("08:00"), freqType = FREQ_DAILY,
                weekDays = mutableSetOf(), startDate = CycleCalc.fmt(today), active = true,
                note = "示例数据，可在「用药」中修改或删除，具体按医嘱调整"
            )
        )
        medications.add(
            Medication(
                id = UUID.randomUUID().toString(), owner = OWNER_WIFE,
                name = "叶酸", dosage = "0.4mg", usageTag = "饭后",
                times = mutableListOf("08:00"), freqType = FREQ_DAILY,
                weekDays = mutableSetOf(), startDate = CycleCalc.fmt(today), active = true,
                note = "示例数据，可在「用药」中修改或删除"
            )
        )
        medications.add(
            Medication(
                id = UUID.randomUUID().toString(), owner = OWNER_WIFE,
                name = "维生素D", dosage = "1粒", usageTag = "随餐",
                times = mutableListOf("12:00", "20:00"), freqType = FREQ_DAILY,
                weekDays = mutableSetOf(), startDate = CycleCalc.fmt(today), active = true,
                note = ""
            )
        )
    }

    fun ownerName(owner: String): String =
        if (owner == OWNER_HUSBAND) settings.husbandName.ifBlank { "老公" } else settings.wifeName.ifBlank { "老婆" }

    fun isChecked(dateStr: String, medId: String, time: String): Boolean =
        checks.containsKey(CycleCalc.checkKey(dateStr, medId, time))

    fun toggleCheck(context: Context, dateStr: String, medId: String, time: String): Boolean {
        val k = CycleCalc.checkKey(dateStr, medId, time)
        val nowChecked = if (checks.containsKey(k)) {
            checks.remove(k)
            false
        } else {
            checks[k] = System.currentTimeMillis()
            true
        }
        save(context)
        return nowChecked
    }

    fun setCheckAll(context: Context, dateStr: String, med: Medication, check: Boolean) {
        for (t in med.times) {
            val k = CycleCalc.checkKey(dateStr, med.id, t)
            if (check) checks[k] = System.currentTimeMillis() else checks.remove(k)
        }
        save(context)
    }

    fun recordFor(dateStr: String, create: Boolean = false): DailyRecord? {
        val existing = records[dateStr]
        if (existing != null || !create) return existing
        val r = DailyRecord()
        records[dateStr] = r
        return r
    }

    fun saveRecord(context: Context, dateStr: String, r: DailyRecord) {
        if (r.isEmpty()) records.remove(dateStr) else records[dateStr] = r
        save(context)
    }

    fun deleteMedication(context: Context, id: String) {
        medications.removeAll { it.id == id }
        val keysToRemove = checks.keys.filter { it.split("|").getOrNull(1) == id }
        keysToRemove.forEach { checks.remove(it) }
        save(context)
    }

    fun save(context: Context) {
        try {
            val text = toJsonString()
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            tmp.writeText(text, Charsets.UTF_8)
            val target = File(context.filesDir, FILE_NAME)
            if (target.exists()) {
                target.copyTo(File(context.filesDir, BAK_NAME), overwrite = true)
            }
            if (!tmp.renameTo(target)) {
                target.writeText(text, Charsets.UTF_8)
                tmp.delete()
            }
        } catch (_: Exception) {
            // 忽略磁盘瞬时异常，避免影响打卡操作
        }
    }

    fun checkSet(): Set<String> = checks.keys

    /** 返回 Pair(已完成, 应完成)。统计区间只算到今天为止。 */
    fun monthStats(yearMonth: YearMonth, owner: String?, includeInactiveCheckHistory: Boolean = false): Pair<Int, Int> {
        val today = LocalDate.now()
        val start = yearMonth.atDay(1)
        val endLimit = if (yearMonth == YearMonth.from(today)) today else yearMonth.atEndOfMonth()
        var total = 0
        var done = 0
        var d = start
        while (!d.isAfter(endLimit)) {
            val ds = CycleCalc.fmt(d)
            for (m in medications) {
                if (owner != null && m.owner != owner) continue
                if (!m.active) {
                    // 已停用的药只统计当天有打卡记录的项，避免历史完成率被拉低
                    val matchingTimes = m.times.filter { checks.containsKey(CycleCalc.checkKey(ds, m.id, it)) }
                    if (matchingTimes.isNotEmpty()) {
                        total += m.times.size
                        done += matchingTimes.size
                    }
                    continue
                }
                if (!CycleCalc.isScheduled(m, d)) continue
                for (t in m.times.toSet()) {
                    total++
                    if (checks.containsKey(CycleCalc.checkKey(ds, m.id, t))) done++
                }
            }
            d = d.plusDays(1)
        }
        return done to total
    }

    fun lastNDaysIntimacy(n: Int): Int {
        val today = LocalDate.now()
        var c = 0
        for (i in 0 until n) {
            val r = records[CycleCalc.fmt(today.minusDays(i.toLong()))]
            if (r?.intimacy == true) c++
        }
        return c
    }

    fun lastNDaysLhStrong(n: Int): Int {
        val today = LocalDate.now()
        var c = 0
        for (i in 0 until n) {
            val r = records[CycleCalc.fmt(today.minusDays(i.toLong()))]
            if (r?.lh == "strong" || r?.lh == "pos") c++
        }
        return c
    }

    fun exportJson(): String = toJsonString()

    fun importJson(context: Context, json: String) {
        // 先解析到临时结构校验，成功后替换并落盘
        val obj = JSONObject(json)
        val medsArr = obj.getJSONArray("medications")
        val tmpMeds = parseMeds(medsArr)
        val tmpRecords = parseRecords(obj.optJSONObject("records") ?: JSONObject())
        val tmpChecks = mutableMapOf<String, Long>()
        val cObj = obj.optJSONObject("checks")
        if (cObj != null) {
            val keys = cObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                tmpChecks[k] = cObj.optLong(k, System.currentTimeMillis())
            }
        }
        val tmpSettings = parseSettings(obj.getJSONObject("settings"))
        medications.clear(); medications.addAll(tmpMeds)
        records.clear(); records.putAll(tmpRecords)
        checks.clear(); checks.putAll(tmpChecks)
        settings = tmpSettings
        initialized = true
        save(context)
    }

    fun exportMedCheckCsv(): String {
        val sb = StringBuilder("\uFEFF日期,成员,药品名称,剂量,打卡时段,是否已打卡,打卡时间\n")
        val sortedDates = checks.keys.mapNotNull { it.split("|").getOrNull(0) }.distinct().sorted()
        val allKeys = checks.keys.toSet()
        val dateList = (sortedDates + listOf(CycleCalc.fmt(LocalDate.now()))).distinct().sortedDescending().take(90)
        val medMap = medications.associateBy { it.id }
        val lines = mutableListOf<String>()
        for (ds in dateList.sorted()) {
            val date = CycleCalc.parse(ds) ?: continue
            for (m in medications) {
                if (!CycleCalc.isScheduled(m, date)) continue
                for (t in m.times.toSet()) {
                    val key = CycleCalc.checkKey(ds, m.id, t)
                    val checked = allKeys.contains(key)
                    if (!checked) continue
                    val ts = checks[key] ?: 0L
                    val timeStr = java.time.Instant.ofEpochMilli(ts)
                        .atZone(java.time.ZoneId.systemDefault())
                        .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"))
                    lines.add("$ds,${csv(ownerName(m.owner))},${csv(m.name)},${csv(m.dosage)},$t,是,$timeStr")
                }
            }
        }
        sb.append(lines.joinToString("\n"))
        if (medMap.isEmpty()) sb.append("")
        return sb.toString()
    }

    fun exportPregCsv(): String {
        val sb = StringBuilder("\uFEFF日期,基础体温(℃),排卵试纸,同房,经期出血,症状,备注\n")
        val keys = records.keys.sorted()
        for (k in keys) {
            val r = records[k] ?: continue
            sb.append(
                "$k,${csv(r.temperature)},${CycleCalc.lhLabel(r.lh)},${if (r.intimacy) "是" else "否"},${if (r.menstruation) "是" else "否"},${csv(r.symptoms.sorted().joinToString("、"))},${csv(r.note)}\n"
            )
        }
        return sb.toString()
    }

    private fun csv(s: String): String = "\"" + s.replace("\"", "\"\"").replace("\n", " ") + "\""

    fun toJsonString(): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("savedAt", System.currentTimeMillis())

        val medsArr = JSONArray()
        for (m in medications) {
            val o = JSONObject()
            o.put("id", m.id)
            o.put("owner", m.owner)
            o.put("name", m.name)
            o.put("dosage", m.dosage)
            o.put("usageTag", m.usageTag)
            o.put("times", JSONArray(m.times))
            o.put("freqType", m.freqType)
            o.put("weekDays", JSONArray(m.weekDays.toList()))
            o.put("startDate", m.startDate)
            o.put("active", m.active)
            o.put("note", m.note)
            medsArr.put(o)
        }
        root.put("medications", medsArr)

        val recObj = JSONObject()
        for ((k, r) in records) {
            val o = JSONObject()
            o.put("temperature", r.temperature)
            o.put("lh", r.lh)
            o.put("intimacy", r.intimacy)
            o.put("menstruation", r.menstruation)
            o.put("symptoms", JSONArray(r.symptoms.toList()))
            o.put("note", r.note)
            recObj.put(k, o)
        }
        root.put("records", recObj)

        val cObj = JSONObject()
        for ((k, v) in checks) cObj.put(k, v)
        root.put("checks", cObj)

        val s = settings
        val sObj = JSONObject()
        sObj.put("lastPeriodStart", s.lastPeriodStart)
        sObj.put("cycleLength", s.cycleLength)
        sObj.put("periodLength", s.periodLength)
        sObj.put("tryStartDate", s.tryStartDate)
        sObj.put("husbandName", s.husbandName)
        sObj.put("wifeName", s.wifeName)
        root.put("settings", sObj)
        return root.toString(2)
    }

    private fun fromJsonString(json: String) {
        val root = JSONObject(json)
        medications.clear()
        medications.addAll(parseMeds(root.getJSONArray("medications")))
        records.clear()
        records.putAll(parseRecords(root.optJSONObject("records") ?: JSONObject()))
        checks.clear()
        val cObj = root.optJSONObject("checks")
        if (cObj != null) {
            val keys = cObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                checks[k] = cObj.optLong(k, System.currentTimeMillis())
            }
        }
        settings = parseSettings(root.getJSONObject("settings"))
    }

    private fun parseMeds(arr: JSONArray): MutableList<Medication> {
        val list = mutableListOf<Medication>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val times = mutableListOf<String>()
            val tArr = o.optJSONArray("times") ?: JSONArray()
            for (j in 0 until tArr.length()) times.add(tArr.getString(j))
            val wd = mutableSetOf<Int>()
            val wArr = o.optJSONArray("weekDays") ?: JSONArray()
            for (j in 0 until wArr.length()) wd.add(wArr.getInt(j))
            list.add(
                Medication(
                    id = o.getString("id"),
                    owner = o.optString("owner", OWNER_WIFE),
                    name = o.optString("name", ""),
                    dosage = o.optString("dosage", ""),
                    usageTag = o.optString("usageTag", ""),
                    times = times,
                    freqType = o.optString("freqType", FREQ_DAILY),
                    weekDays = wd,
                    startDate = o.optString("startDate", ""),
                    active = o.optBoolean("active", true),
                    note = o.optString("note", "")
                )
            )
        }
        return list
    }

    private fun parseRecords(obj: JSONObject): MutableMap<String, DailyRecord> {
        val map = mutableMapOf<String, DailyRecord>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val o = obj.getJSONObject(k)
            val syms = mutableSetOf<String>()
            val sArr = o.optJSONArray("symptoms") ?: JSONArray()
            for (j in 0 until sArr.length()) syms.add(sArr.getString(j))
            map[k] = DailyRecord(
                temperature = o.optString("temperature", ""),
                lh = o.optString("lh", ""),
                intimacy = o.optBoolean("intimacy", false),
                menstruation = o.optBoolean("menstruation", false),
                symptoms = syms,
                note = o.optString("note", "")
            )
        }
        return map
    }

    private fun parseSettings(o: JSONObject): CycleSettings = CycleSettings(
        lastPeriodStart = o.optString("lastPeriodStart", ""),
        cycleLength = o.optInt("cycleLength", 28),
        periodLength = o.optInt("periodLength", 5),
        tryStartDate = o.optString("tryStartDate", ""),
        husbandName = o.optString("husbandName", "老公"),
        wifeName = o.optString("wifeName", "老婆")
    )
}
