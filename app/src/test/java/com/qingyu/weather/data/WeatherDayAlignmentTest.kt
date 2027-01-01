package com.qingyu.weather.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class WeatherDayAlignmentTest {
    private fun city() = City(
        id = "om:28.23,112.94",
        name = "长沙",
        affiliation = "湖南 · 中国",
        lat = 28.23,
        lon = 112.94,
        locationKey = "om:28.23,112.94"
    )

    private fun shanghaiMillis(date: LocalDate, hour: Int = 10, minute: Int = 0): Long =
        LocalDateTime.of(date, java.time.LocalTime.of(hour, minute))
            .toInstant(ZoneOffset.ofHours(8))
            .toEpochMilli()

    private fun openMeteoRaw(): String = """
        {
          "forecast": {
            "utc_offset_seconds": 28800,
            "current": {
              "time": "2027-01-01T10:00",
              "temperature_2m": 18.0,
              "weather_code": 1
            },
            "daily": {
              "time": ["2027-01-01", "2027-01-02", "2027-01-03"],
              "weather_code": [1, 2, 3],
              "temperature_2m_max": [24, 22, 20],
              "temperature_2m_min": [15, 13, 11],
              "precipitation_probability_max": [10, 20, 30]
            }
          },
          "air": null
        }
    """.trimIndent()

    private fun xiaomiRaw(): String = """
        {
          "current": {
            "pubTime": "2027-01-01T08:00:00+08:00",
            "weather": "1",
            "temperature": {"value": "18"}
          },
          "forecastDaily": {
            "pubTime": "2027-01-01T08:00:00+08:00",
            "weather": {"value": [{"from": "1", "to": "2"}, {"from": "2", "to": "3"}, {"from": "3", "to": "4"}]},
            "temperature": {
              "value": [
                {"from": "24", "to": "15"},
                {"from": "22", "to": "13"},
                {"from": "20", "to": "11"}
              ]
            }
          }
        }
    """.trimIndent()

    @Test
    fun openMeteoCache_realignsLabelsAndTakesTodayByDateAfterMidnight() {
        val day1 = LocalDate.of(2027, 1, 1)
        val day2 = LocalDate.of(2027, 1, 2)
        val day3 = LocalDate.of(2027, 1, 3)
        val raw = openMeteoRaw()
        val fetchedAt = shanghaiMillis(day1)
        val original = OpenMeteoWeatherApi.parse(city(), raw, fetchedAt)!!
        assertEquals(day1.toEpochDay(), original.todayEpochDay)
        assertEquals(24, original.today?.high)
        assertEquals(3, original.daily.size)

        val nextDay = WeatherDayAlignment.align(original, shanghaiMillis(day2, hour = 0, minute = 5))
        assertEquals(day2.toEpochDay(), nextDay.todayEpochDay)
        assertEquals(2, nextDay.daily.size)
        assertEquals(day2.toEpochDay(), nextDay.daily.first().dateEpochDay)
        assertEquals("1/2", nextDay.daily.first().dateLabel)
        assertEquals("今天", nextDay.daily.first().weekdayLabel)
        assertEquals("明天", nextDay.daily.last().weekdayLabel)
        assertEquals(22, nextDay.today?.high)
        assertEquals(13, nextDay.today?.low)

        val viaProvider = WeatherProvider.parseCached(
            WeatherSource.OPEN_METEO,
            city(),
            raw,
            fetchedAt,
            nowMillis = shanghaiMillis(day3, hour = 9)
        )!!
        assertEquals(1, viaProvider.daily.size)
        assertEquals(day3.toEpochDay(), viaProvider.daily.single().dateEpochDay)
        assertEquals("今天", viaProvider.daily.single().weekdayLabel)
        assertEquals(20, viaProvider.today?.high)

        val expired = WeatherDayAlignment.align(viaProvider, shanghaiMillis(day3.plusDays(1)))
        assertTrue(expired.daily.isEmpty())
        assertNull(expired.today)
    }

    @Test
    fun xiaomiCache_filtersYesterdayAndUsesAlignedToday() {
        val day2 = LocalDate.of(2027, 1, 2)
        val raw = xiaomiRaw()
        val parsed = WeatherProvider.parseCached(
            WeatherSource.XIAOMI,
            city(),
            raw,
            fetchedAt = shanghaiMillis(LocalDate.of(2027, 1, 1)),
            nowMillis = shanghaiMillis(day2, hour = 6)
        )!!
        assertEquals(2, parsed.daily.size)
        assertEquals("1/2", parsed.daily.first().dateLabel)
        assertEquals("今天", parsed.daily.first().weekdayLabel)
        assertEquals("明天", parsed.daily.last().weekdayLabel)
        assertEquals(22, parsed.today?.high)
        assertEquals(13, parsed.today?.low)
        assertEquals(day2.toEpochDay(), parsed.todayEpochDay)
        assertTrue(parsed.daily.all { (it.dateEpochDay ?: Long.MIN_VALUE) >= day2.toEpochDay() })
    }

    @Test
    fun alignment_usesCityOffsetInsteadOfUtcDate() {
        val day1 = LocalDate.of(2027, 1, 1)
        val original = OpenMeteoWeatherApi.parse(city(), openMeteoRaw(), shanghaiMillis(day1))!!
        // 2027-01-01 16:30 UTC 已是北京时间 2027-01-02 00:30。
        val now = Instant.parse("2027-01-01T16:30:00Z").toEpochMilli()
        val aligned = WeatherDayAlignment.align(original, now)
        assertEquals(LocalDate.of(2027, 1, 2).toEpochDay(), aligned.todayEpochDay)
        assertEquals("1/2", aligned.daily.first().dateLabel)
        assertEquals("今天", aligned.daily.first().weekdayLabel)
        assertEquals(22, aligned.today?.high)
    }

    @Test
    fun weekdayLabel_recomputesForFutureDays() {
        val today = LocalDate.of(2027, 1, 1).toEpochDay()
        assertEquals("今天", WeatherDayAlignment.weekdayLabel(today, today))
        assertEquals("明天", WeatherDayAlignment.weekdayLabel(today + 1, today))
        assertEquals("后天", WeatherDayAlignment.weekdayLabel(today + 2, today))
        // 2027-01-05 为周二。
        assertEquals("周二", WeatherDayAlignment.weekdayLabel(today + 4, today))
    }
}
