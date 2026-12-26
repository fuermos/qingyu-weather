package com.qingyu.weather.data

import com.qingyu.weather.i18n.I18n
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class RidingAdvisorTest {

    private fun city() = City(
        id = "open_meteo:28.23,112.94",
        name = "长沙",
        affiliation = "湖南 · 中国",
        lat = 28.23,
        lon = 112.94,
        locationKey = "open_meteo:28.23,112.94"
    )

    private fun hourly(
        label: String,
        code: Int = 1,
        precipProb: Int? = 10,
        temp: Int = 20,
        wind: Double = 8.0,
        precipMm: Double? = 0.0,
        aqi: Int? = null
    ): HourlyItem {
        val hour = label.substringBefore(":").toIntOrNull() ?: 0
        return HourlyItem(
            timeLabel = label,
            hourLabel = "${hour}时",
            temp = temp,
            code = code,
            windSpeedKmh = wind,
            windDeg = 90.0,
            aqi = aqi,
            precipProb = precipProb,
            precipMm = precipMm
        )
    }

    private fun daily(
        weekday: String = "今天",
        sunrise: String = "06:30",
        sunset: String = "18:00",
        code: Int = 1
    ) = DailyItem(
        dateLabel = "12/22",
        weekdayLabel = weekday,
        codeDay = code,
        codeNight = code,
        textDay = WeatherCodes.text(code),
        textNight = WeatherCodes.text(code),
        high = 24,
        low = 15,
        precipProb = 10,
        aqi = null,
        sunrise = sunrise,
        sunset = sunset,
        windDegDay = 90.0,
        windSpeedDayKmh = 8.0
    )

    private fun weatherData(
        hourly: List<HourlyItem>,
        daily: List<DailyItem> = listOf(daily(), daily(weekday = "明天")),
        currentCode: Int = 1,
        aqi: Int? = null
    ) = WeatherData(
        city = city(),
        current = Current(
            temp = 20.0,
            feelsLike = 20.0,
            code = currentCode,
            text = WeatherCodes.text(currentCode),
            humidity = 55,
            pressure = 1013,
            windDeg = 90.0,
            windSpeedKmh = 8.0,
            uvIndex = 2,
            visibilityKm = 10.0,
            pubTime = "2026-12-22T14:00+08:00"
        ),
        hourly = hourly,
        daily = daily,
        aqi = aqi?.let {
            AirQualityData(
                aqi = it, category = "良", primary = "—", pm25 = 20, pm10 = 30,
                so2 = 5, no2 = 10, o3 = 40, co = 0.5, suggest = "", src = "test", pubTime = ""
            )
        },
        alerts = emptyList(),
        minutely = null,
        updatedAt = 1_800_000_000_000L,
        fetchedAt = 1_800_000_000_000L,
        source = WeatherSource.OPEN_METEO,
        utcOffsetSeconds = 28_800
    )

    @Test
    fun riding_recommendsDaytimeWindowsAndSkipsNightAndBadWeather() {
        val labels = listOf(
            "07:00", "08:00", "09:00", "10:00", "11:00", "12:00", "13:00", "14:00",
            "15:00", "16:00", "17:00", "18:00", "19:00",
            "06:00", "07:00", "08:00", "09:00", "10:00", "11:00", "12:00", "13:00",
            "14:00", "15:00", "16:00"
        )
        val hourly = labels.mapIndexed { i, label ->
            when (i) {
                5 -> hourly(label, code = 18) // 12:00 雾
                7 -> hourly(label, code = 1, precipProb = 45) // 14:00 降水概率偏高
                9 -> hourly(label, code = 1, wind = 40.0) // 16:00 大风
                else -> hourly(label, temp = 21)
            }
        }
        val data = weatherData(hourly = hourly)
        val plan = RidingAdvisor.compute(data, LocalDateTime.of(2026, 12, 22, 8, 20))
        assertTrue("应有骑行推荐窗口", plan.windows.isNotEmpty())
        assertEquals("适合骑行", plan.verdict)
        assertTrue("不能推荐夜间或清晨过早时段", plan.windows.all { it.start >= "07:30" && it.end <= "17:00" })
        assertTrue("不能推荐雾时段", plan.windows.none { it.start == "12:00" || it.end == "13:00" })
        assertTrue("不能推荐高降水概率时段", plan.windows.none { it.start == "14:00" || it.end == "15:00" })
        assertTrue("不能推荐大风时段", plan.windows.none { it.start == "16:00" || it.end == "17:00" })
        assertTrue(plan.windows.all { it.start >= "08:00" || it.dayLabel == "明天" })
        assertTrue(plan.headline.contains("推荐"))
        assertTrue(plan.tip.contains("头盔"))
    }

    @Test
    fun riding_currentHourIsNotTreatedAsTomorrow() {
        val labels = listOf("14:00", "15:00", "16:00", "17:00", "18:00", "19:00") +
            listOf("07:00", "08:00", "09:00", "10:00", "11:00", "12:00", "13:00", "14:00", "15:00", "16:00", "17:00")
        val data = weatherData(hourly = labels.map { hourly(it) })
        val plan = RidingAdvisor.compute(data, LocalDateTime.of(2026, 12, 22, 14, 20))
        val today = plan.windows.filter { it.dayLabel == "今天" }
        assertTrue("14:20 后今天仍应有骑行窗口", today.isNotEmpty())
        assertTrue(today.all { it.start >= "15:00" })
        assertEquals("适合骑行", plan.verdict)
    }

    @Test
    fun riding_afterSunsetSuggestsTomorrowAndExplainsBadWeather() {
        val rainy = weatherData(
            hourly = listOf("15:00", "16:00", "17:00").map {
                hourly(it, code = 8, precipProb = 80, precipMm = 2.0)
            }
        )
        val rainPlan = RidingAdvisor.compute(rainy, LocalDateTime.of(2026, 12, 22, 15, 0))
        assertTrue(rainPlan.windows.isEmpty())
        assertEquals("暂不建议", rainPlan.verdict)
        assertEquals("今天暂不建议骑摩托", rainPlan.headline)
        assertTrue(rainPlan.tip.contains("有降水"))
        assertTrue(rainPlan.tip.contains("改乘其他交通方式"))

        val clear = weatherData(hourly = listOf("18:00", "19:00", "20:00").map { hourly(it) })
        val afterSunset = RidingAdvisor.compute(clear, LocalDateTime.of(2026, 12, 22, 18, 30))
        assertEquals("今晚已过", afterSunset.verdict)
        assertTrue(afterSunset.headline.contains("明天再骑车"))
        assertTrue(afterSunset.tip.contains("明天日出时间 06:30"))
    }

    @Test
    fun riding_englishTranslationsHaveNoCjk() {
        I18n.setLanguage("en")
        try {
            val labels = listOf("08:00", "09:00", "10:00", "15:00", "16:00", "17:00")
            val data = weatherData(hourly = labels.map { hourly(it) })
            val plan = RidingAdvisor.compute(data, LocalDateTime.of(2026, 12, 22, 8, 0))
            val planText = listOf(plan.verdict, plan.headline, plan.tip).joinToString(" | ") { I18n.tr(it) }
            assertFalse("英文骑行建议不应残留中文：$planText", I18n.hasCjk(planText))
            plan.windows.forEach { w ->
                val line = "${I18n.tr(w.dayLabel)} ${w.start}–${w.end} ${I18n.tr(w.reason)}"
                assertFalse("英文窗口行不应残留中文：$line", I18n.hasCjk(line))
            }

            val rainy = weatherData(
                hourly = listOf("15:00", "16:00").map {
                    hourly(it, code = 8, precipProb = 80, precipMm = 2.0)
                }
            )
            val bad = RidingAdvisor.compute(rainy, LocalDateTime.of(2026, 12, 22, 15, 0))
            assertFalse(I18n.hasCjk(I18n.tr(bad.headline)))
            assertFalse("英文无窗口说明不应残留中文：${I18n.tr(bad.tip)}", I18n.hasCjk(I18n.tr(bad.tip)))
            val clear = weatherData(hourly = listOf("18:00", "19:00").map { hourly(it) })
            val evening = RidingAdvisor.compute(clear, LocalDateTime.of(2026, 12, 22, 18, 30))
            assertFalse(I18n.hasCjk(I18n.tr(evening.headline)))
            assertFalse(I18n.hasCjk(I18n.tr(evening.tip)))
        } finally {
            I18n.setLanguage(null)
        }
    }
}