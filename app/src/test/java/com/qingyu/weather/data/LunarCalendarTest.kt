package com.qingyu.weather.data

import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LunarCalendarTest {

    @Test
    fun lunarDisplay_knownSpringFestivalDates() {
        val cny2024 = LunarCalendar.display(LocalDate.of(2024, 2, 10))
        assertTrue("2024-02-10 应为农历正月初一，实际：$cny2024", cny2024.contains("正月") && cny2024.contains("初一"))

        val cny2025 = LunarCalendar.display(LocalDate.of(2025, 1, 29))
        assertTrue("2025-01-29 应为农历正月初一，实际：$cny2025", cny2025.contains("正月") && cny2025.contains("初一"))
    }

    @Test
    fun dateLine_containsGregorianWeekdayAndLunar() {
        val line = LunarCalendar.dateLine(LocalDate.of(2026, 12, 22), "周二")
        assertTrue("应包含公历：$line", line.contains("12月22日"))
        assertTrue("应包含星期：$line", line.contains("周二"))
        assertTrue("应包含农历：$line", line.contains("农历"))
        assertTrue("应包含节气冬至：$line", line.contains("冬至"))
        assertTrue("应带分隔符：$line", line.contains("·"))
    }

    @Test
    fun solarTerm_showsLatestTermPeriod() {
        // 2026 冬至为 12 月 22 日；12 月 21 日仍处于大雪节气，12 月 23 日仍显示当前节气冬至。
        org.junit.Assert.assertEquals("大雪", LunarCalendar.solarTerm(LocalDate.of(2026, 12, 21)))
        org.junit.Assert.assertEquals("冬至", LunarCalendar.solarTerm(LocalDate.of(2026, 12, 22)))
        org.junit.Assert.assertEquals("冬至", LunarCalendar.solarTerm(LocalDate.of(2026, 12, 23)))
        // 跨年：2027-01-03 尚未到小寒，仍显示上一年冬至。
        org.junit.Assert.assertEquals("冬至", LunarCalendar.solarTerm(LocalDate.of(2027, 1, 3)))
    }
}