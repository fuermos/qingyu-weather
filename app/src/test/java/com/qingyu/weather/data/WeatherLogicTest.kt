package com.qingyu.weather.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class WeatherLogicTest {

    private fun city() = City(
        id = "open_meteo:28.23,112.94",
        name = "长沙",
        affiliation = "湖南 · 中国",
        lat = 28.23,
        lon = 112.94,
        locationKey = "open_meteo:28.23,112.94"
    )

    private fun current(code: Int = 0) = Current(
        temp = 20.0,
        feelsLike = 20.0,
        code = code,
        text = WeatherCodes.text(code),
        humidity = 55,
        pressure = 1013,
        windDeg = 90.0,
        windSpeedKmh = 8.0,
        uvIndex = 2,
        visibilityKm = 10.0,
        pubTime = "2026-12-22T14:00+08:00"
    )

    private fun hourly(
        label: String,
        code: Int = 1,
        precipProb: Int? = null,
        temp: Int = 20
    ): HourlyItem {
        val hour = label.substringBefore(":").toIntOrNull() ?: 0
        return HourlyItem(
            timeLabel = label,
            hourLabel = "${hour}时",
            temp = temp,
            code = code,
            windSpeedKmh = 8.0,
            windDeg = 90.0,
            aqi = null,
            precipProb = precipProb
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
        current: Current = current(),
        hourly: List<HourlyItem> = listOf(hourly("14:00")),
        daily: List<DailyItem> = listOf(daily()),
        aqi: AirQualityData? = null,
        alerts: List<AlertItem> = emptyList(),
        minutely: MinutelyData? = null,
        utcOffsetSeconds: Int = 28_800
    ) = WeatherData(
        city = city(),
        current = current,
        hourly = hourly,
        daily = daily,
        aqi = aqi,
        alerts = alerts,
        minutely = minutely,
        updatedAt = 1_800_000_000_000L,
        fetchedAt = 1_800_000_000_000L,
        source = WeatherSource.OPEN_METEO,
        utcOffsetSeconds = utcOffsetSeconds
    )

    @Test
    fun rainReminder_skipsDryOrAlreadyRaining() {
        val dry = weatherData(
            current = current(code = 0),
            hourly = listOf(
                hourly("14:00", precipProb = 20),
                hourly("15:00", precipProb = 30),
                hourly("16:00", precipProb = 40),
                hourly("17:00", precipProb = 50)
            )
        )
        assertNull(RainReminderAdvisor.findUpcoming(dry))

        val rainingNow = weatherData(
            current = current(code = 7),
            hourly = listOf(
                hourly("14:00", code = 7, precipProb = 90),
                hourly("15:00", code = 1, precipProb = 90)
            )
        )
        assertNull(RainReminderAdvisor.findUpcoming(rainingNow))
    }

    @Test
    fun rainReminder_findsFirstHighProbabilityRainOrSnow() {
        val rainData = weatherData(
            current = current(code = 0),
            hourly = listOf(
                hourly("14:00", precipProb = 20),
                hourly("15:00", precipProb = 40),
                hourly("16:00", code = 1, precipProb = 75),
                hourly("17:00", code = 1, precipProb = 90)
            )
        )
        val rain = RainReminderAdvisor.findUpcoming(rainData)
        assertNotNull(rain)
        assertEquals("open-meteo-prob:16时:false", rain!!.key)
        assertTrue(rain.text.contains("16时"))
        assertTrue(rain.text.contains("75%"))
        assertTrue(rain.text.contains("降雨"))

        val snowData = weatherData(
            current = current(code = 0),
            hourly = listOf(
                hourly("14:00", precipProb = 10),
                hourly("15:00", code = 13, precipProb = 85)
            )
        )
        val snow = RainReminderAdvisor.findUpcoming(snowData)
        assertNotNull(snow)
        assertEquals("open-meteo-prob:15时:true", snow!!.key)
        assertTrue(snow.text.contains("降雪"))
    }

    @Test
    fun rainCooldown_respectsSameAndDifferentEventGaps() {
        val now = 10_000_000_000L
        assertTrue(RainReminderCooldown.canNotify(now, 0L, null, "event-a"))
        // 同一事件 3 小时内不重复
        assertFalse(
            RainReminderCooldown.canNotify(
                now,
                now - RainReminderCooldown.SAME_EVENT_MS + 1,
                "event-a",
                "event-a"
            )
        )
        assertTrue(
            RainReminderCooldown.canNotify(
                now,
                now - RainReminderCooldown.SAME_EVENT_MS,
                "event-a",
                "event-a"
            )
        )
        // 不同事件至少间隔 30 分钟
        assertFalse(
            RainReminderCooldown.canNotify(
                now,
                now - RainReminderCooldown.DIFFERENT_EVENT_MS + 1,
                "event-a",
                "event-b"
            )
        )
        assertTrue(
            RainReminderCooldown.canNotify(
                now,
                now - RainReminderCooldown.DIFFERENT_EVENT_MS,
                "event-a",
                "event-b"
            )
        )
        // 不同城市的冷却状态独立存储，旧城市的 lastKey 不影响新城市事件。
        assertTrue(RainReminderCooldown.canNotify(now, 0L, "other-city-event", "event-b"))
    }

    @Test
    fun walkingAdvice_doesNotTreatCurrentHourAsTomorrow() {
        val labels = listOf("14:00", "15:00", "16:00", "17:00", "18:00", "19:00") +
            listOf(
                "06:00", "07:00", "08:00", "09:00", "10:00", "11:00",
                "12:00", "13:00", "14:00", "15:00", "16:00", "17:00"
            )
        val data = weatherData(
            hourly = labels.map { hourly(it, precipProb = 10) },
            daily = listOf(daily(weekday = "今天"), daily(weekday = "明天"))
        )
        val plan = WalkingAdvisor.compute(data, LocalDateTime.of(2026, 12, 22, 14, 20))
        val todayWindows = plan.windows.filter { it.dayLabel == "今天" }
        assertTrue("当前 14:20 时，今天 15:00 之后仍应有散步推荐", todayWindows.isNotEmpty())
        assertTrue(todayWindows.all { it.start >= "15:00" })
        assertFalse(plan.windows.any { it.dayLabel == "今天" && it.start == "14:00" })
        assertEquals("适合散步", plan.verdict)
        assertEquals("06:30", plan.sunrise)
        assertEquals("18:00", plan.sunset)
        assertEquals("日照 11小时30分", plan.daylight)
    }

    private fun forecastJson(offsetSeconds: Int, localTime: String): String = """
        {
          "forecast": {
            "utc_offset_seconds": $offsetSeconds,
            "current": {
              "time": "$localTime",
              "temperature_2m": 20.0,
              "apparent_temperature": 19.0,
              "relative_humidity_2m": 50,
              "pressure_msl": 1013,
              "weather_code": 1,
              "wind_speed_10m": 8.0,
              "wind_direction_10m": 90
            },
            "hourly": {
              "time": ["2026-12-22T08:00", "2026-12-22T09:00"],
              "temperature_2m": [19, 21],
              "weather_code": [1, 2],
              "wind_speed_10m": [5, 6],
              "wind_direction_10m": [90, 100],
              "precipitation_probability": [10, 65],
              "precipitation": [0.0, 1.8]
            },
            "daily": {
              "time": ["2026-12-22", "2026-12-23"],
              "weather_code": [1, 3],
              "temperature_2m_max": [24, 22],
              "temperature_2m_min": [15, 14],
              "sunrise": ["2026-12-22T07:10", "2026-12-23T07:11"],
              "sunset": ["2026-12-22T17:30", "2026-12-23T17:30"],
              "precipitation_probability_max": [20, 60],
              "wind_speed_10m_max": [10, 12],
              "wind_direction_10m_dominant": [90, 90]
            }
          },
          "air": {
            "current": {
              "time": "$localTime",
              "us_aqi": 42,
              "pm2_5": 10,
              "pm10": 20,
              "carbon_monoxide": 300,
              "nitrogen_dioxide": 10,
              "sulphur_dioxide": 5,
              "ozone": 30
            }
          }
        }
    """.trimIndent()

    @Test
    fun openMeteoParse_handlesNegativeDstOffsetAndHalfHourOffset() {
        val cases = listOf(
            Triple(19_800, "2026-12-22T10:15", "+05:30"), // 印度：非整点时区
            Triple(-18_000, "2026-12-22T08:30", "-05:00"), // 纽约：标准时间
            Triple(-14_400, "2026-12-22T09:30", "-04:00") // 纽约：夏令时
        )
        for ((offsetSeconds, localTime, suffix) in cases) {
            val data = OpenMeteoWeatherApi.parse(
                city(),
                forecastJson(offsetSeconds, localTime),
                fetchedAt = 1_800_000_000_000L
            )
            assertNotNull("offset=$offsetSeconds 应能解析", data)
            data!!
            assertEquals(offsetSeconds, data.utcOffsetSeconds)
            assertTrue(
                "pubTime 应带响应时区偏移：${data.current.pubTime}",
                data.current.pubTime.startsWith(localTime) && data.current.pubTime.endsWith(suffix)
            )
            val expectedUpdatedAt = LocalDateTime.parse(localTime)
                .toInstant(ZoneOffset.ofTotalSeconds(offsetSeconds))
                .toEpochMilli()
            assertEquals(expectedUpdatedAt, data.updatedAt)
            assertEquals("今天", data.daily.first().weekdayLabel)
            assertEquals("明天", data.daily.getOrNull(1)?.weekdayLabel)
            assertEquals("07:10", data.daily.first().sunrise)
            assertEquals("17:30", data.daily.first().sunset)
            assertTrue(
                "解析出的逐小时数据应保留降水概率：${data.hourly}",
                data.hourly.any { it.precipProb == 65 }
            )
            assertTrue(
                "解析出的逐小时数据应保留降水量：${data.hourly}",
                data.hourly.any { it.precipMm == 1.8 }
            )
            assertEquals(42, data.aqi?.aqi)
        }
    }

    @Test
    fun openMeteoParse_nullPrecipitationIsTolerated() {
        val json = forecastJson(28_800, "2026-12-22T10:15")
            .replace("\"precipitation\": [0.0, 1.8]", "\"precipitation\": [null, null]")
        val data = OpenMeteoWeatherApi.parse(city(), json, fetchedAt = 1_800_000_000_000L)
        assertNotNull(data)
        assertTrue(data!!.hourly.isNotEmpty())
        assertTrue("null 降水量应解析为空：${data.hourly}", data.hourly.all { it.precipMm == null })
    }
}