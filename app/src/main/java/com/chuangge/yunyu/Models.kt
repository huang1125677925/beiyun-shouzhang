package com.chuangge.yunyu

const val OWNER_HUSBAND = "husband"
const val OWNER_WIFE = "wife"

const val FREQ_DAILY = "daily"
const val FREQ_EVERY_OTHER = "every_other"
const val FREQ_WEEKLY = "weekly"

val LH_OPTIONS = linkedMapOf(
    "" to "未测",
    "neg" to "阴性",
    "weak" to "弱阳",
    "pos" to "阳性",
    "strong" to "强阳"
)

val USAGE_OPTIONS = listOf("饭后", "饭前", "随餐", "睡前", "外用", "无特殊要求")

val TIME_PRESETS = listOf("07:00", "08:00", "09:00", "12:00", "13:00", "18:30", "20:00", "22:00")

val SYMPTOM_OPTIONS = listOf(
    "白带拉丝", "腰酸", "小腹坠胀", "乳胀", "乏力", "睡眠好", "熬夜", "感冒不适", "心情好", "压力大"
)

val QUICK_MED_NAMES = listOf("叶酸", "维生素D", "复合维生素", "辅酶Q10", "锌硒片", "钙片", "中药汤剂", "铁剂")

data class Medication(
    val id: String,
    var owner: String,
    var name: String,
    var dosage: String,
    var usageTag: String,
    var times: MutableList<String>,
    var freqType: String,
    var weekDays: MutableSet<Int>, // 1=周一 ... 7=周日
    var startDate: String,         // yyyy-MM-dd
    var active: Boolean = true,
    var note: String = ""
)

data class DailyRecord(
    var temperature: String = "",
    var lh: String = "",
    var intimacy: Boolean = false,
    var menstruation: Boolean = false,
    var symptoms: MutableSet<String> = mutableSetOf(),
    var note: String = ""
) {
    fun isEmpty(): Boolean =
        temperature.isBlank() && lh.isBlank() && !intimacy && !menstruation &&
                symptoms.isEmpty() && note.isBlank()
}

data class CycleSettings(
    var lastPeriodStart: String = "",
    var cycleLength: Int = 28,
    var periodLength: Int = 5,
    var tryStartDate: String = "",
    var husbandName: String = "老公",
    var wifeName: String = "老婆"
)
