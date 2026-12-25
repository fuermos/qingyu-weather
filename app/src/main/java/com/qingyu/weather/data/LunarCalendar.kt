package com.qingyu.weather.data

import com.nlf.calendar.Solar
import com.qingyu.weather.i18n.I18n
import java.time.LocalDate

/** 农历显示：只依赖纯 Java 的 lunar-java，不联网、不打包额外资源。 */
object LunarCalendar {
    /** 返回如「农历正月初一」；闰月显示为「农历闰六月初一」。 */
    fun display(date: LocalDate): String {
        return try {
            val lunar = Solar.fromYmd(date.year, date.monthValue, date.dayOfMonth).lunar
            if (I18n.isEnglish) {
                val leap = if (lunar.month < 0) "leap " else ""
                "Lunar $leap${kotlin.math.abs(lunar.month)}/${lunar.day}"
            } else {
                val month = lunar.monthInChinese
                val day = lunar.dayInChinese
                val leap = if (lunar.month < 0) "闰" else ""
                "农历$leap${month}月$day"
            }
        } catch (_: Exception) {
            ""
        }
    }

    /** 返回当天节气名称；仅交节气当天返回，非节气日返回空（避免把昨天的节气显示成今天）。 */
    fun solarTerm(date: LocalDate): String {
        return try {
            val term = Solar.fromYmd(date.year, date.monthValue, date.dayOfMonth).lunar.jieQi
            if (term.isNullOrBlank()) return ""
            if (I18n.isEnglish) {
                // “小雪 / 大雪”在天气词条里是 Light/Heavy snow，节气日必须显示节气译名。
                if (term == "小雪") return "Minor Snow"
                if (term == "大雪") return "Major Snow"
            }
            I18n.tr(term)
        } catch (_: Exception) {
            ""
        }
    }

    /** 返回当天节日（公历节日 + 农历传统节日）；同一天可返回多个，如「国庆节、中秋节」。 */
    fun festival(date: LocalDate): String {
        val names = ArrayList<String>(2)
        val solarName = when (date.monthValue to date.dayOfMonth) {
            1 to 1 -> "元旦"
            2 to 14 -> "情人节"
            3 to 8 -> "妇女节"
            3 to 12 -> "植树节"
            5 to 1 -> "劳动节"
            5 to 4 -> "青年节"
            6 to 1 -> "儿童节"
            9 to 10 -> "教师节"
            10 to 1 -> "国庆节"
            12 to 24 -> "平安夜"
            12 to 25 -> "圣诞节"
            else -> ""
        }
        if (solarName.isNotBlank()) names.add(if (I18n.isEnglish) I18n.tr(solarName) else solarName)
        try {
            val lunar = Solar.fromYmd(date.year, date.monthValue, date.dayOfMonth).lunar
            // 闰月不计入传统节日（如闰五月初五不算端午）。
            if (lunar.month > 0) {
                val lunarName = when (lunar.month to lunar.day) {
                    1 to 1 -> "春节"
                    1 to 15 -> "元宵节"
                    5 to 5 -> "端午节"
                    7 to 7 -> "七夕节"
                    8 to 15 -> "中秋节"
                    9 to 9 -> "重阳节"
                    12 to 8 -> "腊八节"
                    else -> ""
                }
                if (lunarName.isNotBlank()) names.add(if (I18n.isEnglish) I18n.tr(lunarName) else lunarName)
            }
            val next = Solar.fromYmd(
                date.plusDays(1).year, date.plusDays(1).monthValue, date.plusDays(1).dayOfMonth
            ).lunar
            if (next.month == 1 && next.day == 1) names.add(if (I18n.isEnglish) "New Year's Eve" else "除夕")
        } catch (_: Exception) {
        }
        return names.joinToString(if (I18n.isEnglish) ", " else "、")
    }

    /** 首页日期行：公历日期 + 节日（或星期）+ 农历，当天交节气时追加节气；计算失败时自动省略。 */
    fun dateLine(date: LocalDate, weekday: String): String {
        val parts = ArrayList<String>(4)
        val fest = festival(date)
        if (I18n.isEnglish) {
            parts.add("${monthShort(date.monthValue)} ${date.dayOfMonth} ${fest.ifBlank { I18n.formatWeekday(weekday) }}")
        } else {
            parts.add(
                if (fest.isNotBlank()) "${date.monthValue}月${date.dayOfMonth}日 $fest"
                else "${date.monthValue}月${date.dayOfMonth}日 $weekday"
            )
        }
        display(date).takeIf { it.isNotBlank() }?.let { parts.add(it) }
        solarTerm(date).takeIf { it.isNotBlank() }?.let { parts.add(it) }
        return parts.joinToString(" · ")
    }

    /** 桌面小组件用的紧凑日期行：`12/22 周二 · 农历冬月十四 · 冬至`，仅节气当天显示节气；节日优先替换星期。 */
    fun widgetDateLine(date: LocalDate, weekday: String): String {
        val parts = ArrayList<String>(4)
        val fest = festival(date)
        parts.add(
            if (I18n.isEnglish) {
                val head = if (fest.isNotBlank()) fest else I18n.formatWeekday(weekday)
                "${date.monthValue}/${date.dayOfMonth} $head"
            } else if (fest.isNotBlank()) {
                "${date.monthValue}/${date.dayOfMonth} $fest"
            } else {
                "${date.monthValue}/${date.dayOfMonth} $weekday"
            }
        )
        display(date).takeIf { it.isNotBlank() }?.let { parts.add(it) }
        solarTerm(date).takeIf { it.isNotBlank() }?.let { parts.add(it) }
        return parts.joinToString(" · ")
    }

    private fun monthShort(month: Int): String = when (month) {
        1 -> "Jan"; 2 -> "Feb"; 3 -> "Mar"; 4 -> "Apr"; 5 -> "May"; 6 -> "Jun"
        7 -> "Jul"; 8 -> "Aug"; 9 -> "Sep"; 10 -> "Oct"; 11 -> "Nov"; 12 -> "Dec"
        else -> month.toString()
    }
}