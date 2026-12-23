package com.qingyu.weather.data

import com.nlf.calendar.Solar
import java.time.LocalDate

/** 农历显示：只依赖纯 Java 的 lunar-java，不联网、不打包额外资源。 */
object LunarCalendar {
    /** 返回如「农历正月初一」；闰月显示为「农历闰六月初一」。 */
    fun display(date: LocalDate): String {
        return try {
            val lunar = Solar.fromYmd(date.year, date.monthValue, date.dayOfMonth).lunar
            val month = lunar.monthInChinese
            val day = lunar.dayInChinese
            val leap = if (lunar.month < 0) "闰" else ""
            "农历$leap${month}月$day"
        } catch (_: Exception) {
            ""
        }
    }

    /** 返回当前所处节气（当天或最近一个已交节气，如「冬至」）；非节气日显示最近节气。 */
    fun solarTerm(date: LocalDate): String {
        return try {
            // 节气间隔约 14–16 天，向前找 20 天足够覆盖。跨年时也能找到上一年冬至。
            for (back in 0..20) {
                val d = date.minusDays(back.toLong())
                val term = Solar.fromYmd(d.year, d.monthValue, d.dayOfMonth).lunar.jieQi
                if (!term.isNullOrBlank()) return term
            }
            ""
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
        if (solarName.isNotBlank()) names.add(solarName)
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
                if (lunarName.isNotBlank()) names.add(lunarName)
            }
            val next = Solar.fromYmd(
                date.plusDays(1).year, date.plusDays(1).monthValue, date.plusDays(1).dayOfMonth
            ).lunar
            if (next.month == 1 && next.day == 1) names.add("除夕")
        } catch (_: Exception) {
        }
        return names.joinToString("、")
    }

    /** 首页日期行：公历日期 + 节日（或星期）+ 农历 + 当前节气；计算失败时自动省略。 */
    fun dateLine(date: LocalDate, weekday: String): String {
        val parts = ArrayList<String>(4)
        val fest = festival(date)
        parts.add(
            if (fest.isNotBlank()) "${date.monthValue}月${date.dayOfMonth}日 $fest"
            else "${date.monthValue}月${date.dayOfMonth}日 $weekday"
        )
        display(date).takeIf { it.isNotBlank() }?.let { parts.add(it) }
        solarTerm(date).takeIf { it.isNotBlank() }?.let { parts.add(it) }
        return parts.joinToString(" · ")
    }

    /** 桌面小组件用的紧凑日期行：`12/23 周三 · 农历冬月十五 · 冬至`，节日优先替换星期。 */
    fun widgetDateLine(date: LocalDate, weekday: String): String {
        val parts = ArrayList<String>(4)
        val fest = festival(date)
        parts.add(
            if (fest.isNotBlank()) "${date.monthValue}/${date.dayOfMonth} $fest"
            else "${date.monthValue}/${date.dayOfMonth} $weekday"
        )
        display(date).takeIf { it.isNotBlank() }?.let { parts.add(it) }
        solarTerm(date).takeIf { it.isNotBlank() }?.let { parts.add(it) }
        return parts.joinToString(" · ")
    }
}