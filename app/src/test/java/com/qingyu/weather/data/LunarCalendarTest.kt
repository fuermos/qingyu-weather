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
    fun solarTerm_onlyOnExactDay() {
        // 2026 冬至为 12 月 22 日；仅当天显示节气，12 月 21 日与 23 日都不显示。
        org.junit.Assert.assertEquals("", LunarCalendar.solarTerm(LocalDate.of(2026, 12, 21)))
        org.junit.Assert.assertEquals("冬至", LunarCalendar.solarTerm(LocalDate.of(2026, 12, 22)))
        org.junit.Assert.assertEquals("", LunarCalendar.solarTerm(LocalDate.of(2026, 12, 23)))
        // 跨年：2027-01-03 尚未到小寒，不沿用上一年冬至；小寒当天正常显示。
        org.junit.Assert.assertEquals("", LunarCalendar.solarTerm(LocalDate.of(2027, 1, 3)))
        org.junit.Assert.assertEquals("小寒", LunarCalendar.solarTerm(LocalDate.of(2027, 1, 5)))
        org.junit.Assert.assertEquals("", LunarCalendar.solarTerm(LocalDate.of(2027, 1, 6)))
    }

    @Test
    fun festival_containsMajorSolarAndLunarFestivals() {
        org.junit.Assert.assertEquals("元旦", LunarCalendar.festival(LocalDate.of(2026, 1, 1)))
        org.junit.Assert.assertEquals("国庆节", LunarCalendar.festival(LocalDate.of(2026, 10, 1)))
        assertTrue(LunarCalendar.festival(LocalDate.of(2025, 1, 29)).contains("春节"))
        assertTrue(LunarCalendar.festival(LocalDate.of(2025, 1, 28)).contains("除夕"))
        assertTrue(LunarCalendar.festival(LocalDate.of(2025, 10, 6)).contains("中秋节"))
        assertTrue(LunarCalendar.festival(LocalDate.of(2026, 6, 19)).contains("端午节"))
        // 国庆与中秋同日时两个节日都保留。
        org.junit.Assert.assertEquals("国庆节、中秋节", LunarCalendar.festival(LocalDate.of(2020, 10, 1)))
        // 闰月不算传统节日：2025 闰六月初七。
        org.junit.Assert.assertEquals("", LunarCalendar.festival(LocalDate.of(2025, 7, 31)))
    }

    @Test
    fun dateLine_usesFestivalInsteadOfWeekday() {
        val line = LunarCalendar.dateLine(LocalDate.of(2026, 10, 1), "周四")
        assertTrue("应包含国庆节：$line", line.contains("国庆节"))
        assertTrue("节日当天不再重复星期：$line", !line.contains("周四"))
        assertTrue("仍应包含农历：$line", line.contains("农历"))
        val onTerm = LunarCalendar.widgetDateLine(LocalDate.of(2026, 12, 22), "周二")
        assertTrue("冬至当天组件日期行应包含冬至：$onTerm", onTerm.contains("冬至"))
        val nextDay = LunarCalendar.widgetDateLine(LocalDate.of(2026, 12, 23), "周三")
        assertTrue("组件日期行应包含农历：$nextDay", nextDay.contains("农历"))
        assertTrue("冬至次日不应继续显示冬至：$nextDay", !nextDay.contains("冬至"))
    }
}