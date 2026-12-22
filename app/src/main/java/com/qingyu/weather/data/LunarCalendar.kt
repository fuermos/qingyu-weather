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

    /** 首页日期行：公历日期 + 星期 + 农历；农历计算失败时自动省略。 */
    fun dateLine(date: LocalDate, weekday: String): String {
        val base = "${date.monthValue}月${date.dayOfMonth}日 $weekday"
        val lunar = display(date)
        return if (lunar.isBlank()) base else "$base · $lunar"
    }
}