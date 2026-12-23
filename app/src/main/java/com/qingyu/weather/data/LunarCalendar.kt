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

    /** 首页日期行：公历日期 + 星期 + 农历 + 当前节气；任一农历信息计算失败时自动省略。 */
    fun dateLine(date: LocalDate, weekday: String): String {
        val parts = ArrayList<String>(4)
        parts.add("${date.monthValue}月${date.dayOfMonth}日 $weekday")
        display(date).takeIf { it.isNotBlank() }?.let { parts.add(it) }
        solarTerm(date).takeIf { it.isNotBlank() }?.let { parts.add(it) }
        return parts.joinToString(" · ")
    }
}