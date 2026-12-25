package com.qingyu.weather.data

import com.qingyu.weather.alarm.WeatherAlarmScheduler
import com.qingyu.weather.tts.WeatherBroadcastText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Calendar

class V180LogicTest {

    private fun city(name: String = "长沙", lat: Double = 28.23, lon: Double = 112.94) = City(
        id = "open_meteo:$lat,$lon",
        name = name,
        affiliation = "湖南 · 中国",
        lat = lat,
        lon = lon,
        locationKey = "open_meteo:$lat,$lon"
    )

    private fun current(
        code: Int = 0,
        temp: Double = 20.0,
        wind: Double = 8.0
    ) = Current(
        temp = temp,
        feelsLike = temp,
        code = code,
        text = WeatherCodes.text(code),
        humidity = 55,
        pressure = 1013,
        windDeg = 90.0,
        windSpeedKmh = wind,
        uvIndex = 2,
        visibilityKm = 10.0,
        pubTime = "2026-12-22T08:00+08:00"
    )

    private fun hourly(
        hour: Int,
        code: Int = 1,
        precipProb: Int? = null,
        temp: Int = 20,
        wind: Double = 8.0
    ) = HourlyItem(
        timeLabel = "$hour:00",
        hourLabel = "${hour}时",
        temp = temp,
        code = code,
        windSpeedKmh = wind,
        windDeg = 90.0,
        aqi = null,
        precipProb = precipProb
    )

    private fun daily(
        high: Int? = 24,
        low: Int? = 15,
        precip: Int? = 10,
        wind: Double = 8.0,
        textCode: Int = 1
    ) = DailyItem(
        dateLabel = "12/22",
        weekdayLabel = "今天",
        codeDay = textCode,
        codeNight = textCode,
        textDay = WeatherCodes.text(textCode),
        textNight = WeatherCodes.text(textCode),
        high = high,
        low = low,
        precipProb = precip,
        aqi = null,
        sunrise = "06:30",
        sunset = "18:00",
        windDegDay = 90.0,
        windSpeedDayKmh = wind
    )

    private fun weatherData(
        current: Current = current(),
        hourly: List<HourlyItem> = listOf(hourly(8)),
        daily: List<DailyItem> = listOf(daily()),
        alerts: List<AlertItem> = emptyList(),
        source: WeatherSource = WeatherSource.OPEN_METEO
    ) = WeatherData(
        city = city(),
        current = current,
        hourly = hourly,
        daily = daily,
        aqi = null,
        alerts = alerts,
        minutely = null,
        updatedAt = LocalDateTime.of(2026, 12, 22, 8, 0)
            .toInstant(ZoneOffset.ofHours(8)).toEpochMilli(),
        fetchedAt = 1_800_000_000_000L,
        source = source,
        utcOffsetSeconds = 28_800
    )

    @Test
    fun alertPolicy_filtersByLevelAndType() {
        val blue = AlertItem("暴雨蓝色预警", "暴雨", "蓝色", "详情", "1")
        val orange = AlertItem("高温橙色预警", "高温", "橙色", "详情", "2")
        val red = AlertItem("大风红色预警", "大风", "红色", "详情", "3")

        val byLevel = AlertPolicy.filter(listOf(blue, orange, red), "orange", emptySet())
        assertEquals(listOf("高温橙色预警", "大风红色预警"), byLevel.map { it.title })

        val byType = AlertPolicy.filter(listOf(blue, orange, red), "blue", setOf("暴雨", "高温"))
        assertEquals(listOf("暴雨蓝色预警", "高温橙色预警"), byType.map { it.title })

        assertEquals("红色", AlertPolicy.levelLabel("red"))
        assertEquals(3, AlertPolicy.rankOfLevelId("orange"))
        assertEquals("大风", AlertPolicy.canonicalType(red))
        assertEquals("其他", AlertPolicy.canonicalType(AlertItem("台风黄色预警", "台风", "黄色", "", "1")))
    }

    @Test
    fun extremeWeatherAdvisor_numericFallback() {
        val hot = weatherData(daily = listOf(daily(high = 38, low = 27)))
        val hotAlerts = ExtremeWeatherAdvisor.find(hot)
        val high = hotAlerts.firstOrNull { it.type == "高温" }
        assertNotNull(high)
        assertEquals("橙色", high!!.level)
        assertTrue(high.title.contains("数值参考"))
        assertTrue(high.detail.contains("非官方"))

        val extreme = ExtremeWeatherAdvisor.find(weatherData(daily = listOf(daily(high = 41, low = 27))))
        assertEquals("红色", extreme.first { it.type == "高温" }.level)

        val windy = ExtremeWeatherAdvisor.find(weatherData(daily = listOf(daily(high = 20, low = 10, wind = 65.0))))
        val wind = windy.firstOrNull { it.type == "大风" }
        assertNotNull(wind)
        assertEquals("橙色", wind!!.level)

        val stormy = weatherData(
            daily = listOf(daily(high = 20, low = 10)),
            hourly = listOf(hourly(8, code = 10), hourly(9, code = 4))
        )
        val stormTypes = ExtremeWeatherAdvisor.find(stormy).map { it.type }
        assertTrue(stormTypes.contains("暴雨"))
        assertTrue(stormTypes.contains("雷电"))
    }

    @Test
    fun weatherChangeAdvisor_detectsTempDropAndPrecipJump() {
        val drop = weatherData(
            current = current(temp = 20.0),
            hourly = listOf(
                hourly(8, temp = 20, precipProb = 20),
                hourly(9, temp = 19, precipProb = 25),
                hourly(10, temp = 14, precipProb = 30),
                hourly(11, temp = 15, precipProb = 35)
            )
        )
        val reminder = WeatherChangeAdvisor.findUpcoming(drop, 6, 40)
        assertNotNull(reminder)
        assertTrue(reminder!!.text.contains("骤降"))
        assertTrue(reminder.text.contains("6°C"))
        assertNull(WeatherChangeAdvisor.findUpcoming(drop, 8, 40))

        val rainJump = weatherData(
            current = current(temp = 20.0),
            hourly = listOf(
                hourly(8, precipProb = 20),
                hourly(9, precipProb = 30),
                hourly(10, precipProb = 70)
            )
        )
        val jump = WeatherChangeAdvisor.findUpcoming(rainJump, 6, 40)
        assertNotNull(jump)
        assertTrue(jump!!.text.contains("降水概率升至 70%"))
        assertTrue(jump.text.contains("+50%"))
        assertNull(WeatherChangeAdvisor.findUpcoming(rainJump, 6, 60))

        val alreadyRaining = weatherData(
            current = current(code = 7, temp = 20.0),
            hourly = listOf(
                hourly(8, code = 7, precipProb = 20),
                hourly(9, precipProb = 90)
            )
        )
        assertNull(WeatherChangeAdvisor.findUpcoming(alreadyRaining, 6, 40))
    }

    @Test
    fun rainReminder_customThreshold() {
        val data = weatherData(
            current = current(code = 0),
            hourly = listOf(
                hourly(8, precipProb = 20),
                hourly(9, precipProb = 45),
                hourly(10, precipProb = 70)
            )
        )
        val hit = RainReminderAdvisor.findUpcoming(data, 70)
        assertNotNull(hit)
        assertEquals("open-meteo-prob:10时:false", hit!!.key)
        assertNull(RainReminderAdvisor.findUpcoming(data, 80))
    }

    @Test
    fun earthquakeParseAndMatching() {
        val json = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "id": "quake_event_1",
                  "properties": {
                    "mag": 5.6,
                    "place": "98 km east of Changsha",
                    "time": 1797897600000,
                    "type": "earthquake"
                  },
                  "geometry": { "type": "Point", "coordinates": [113.94, 28.23, 10.0] }
                },
                {
                  "type": "Feature",
                  "id": "blast_1",
                  "properties": {
                    "mag": 3.0,
                    "place": "quarry blast",
                    "time": 1797897600000,
                    "type": "quarry blast"
                  },
                  "geometry": { "type": "Point", "coordinates": [113.94, 28.23, 0.0] }
                },
                {
                  "type": "Feature",
                  "id": "quake_far",
                  "properties": {
                    "mag": 6.1,
                    "place": "far away",
                    "time": 1797897600000,
                    "type": "earthquake"
                  },
                  "geometry": { "type": "Point", "coordinates": [-120.0, 35.0, 10.0] }
                }
              ]
            }
        """.trimIndent()
        val events = EarthquakeApi.parse(json)
        assertEquals(2, events.size)
        assertTrue(events.none { it.id == "blast_1" })

        val hits = EarthquakeApi.matching(events, city(), 5.0, 500.0)
        assertEquals(1, hits.size)
        assertEquals("quake_event_1", hits.first().event.id)
        assertTrue("长沙到东经113.94约100公里，实际 ${hits.first().distanceKm}", hits.first().distanceKm in 80.0..120.0)

        val text = EarthquakeApi.formatText("长沙", hits.first())
        assertTrue(text.contains("5.6"))
        assertTrue(text.contains("非官方地震预警"))
        val speech = EarthquakeApi.formatSpeech("长沙", hits.first())
        assertTrue(speech.contains("地震速报"))
        assertTrue(speech.contains("仅供参考"))
    }

    @Test
    fun alarmScheduler_nextTriggerRespectsTimeAndRepeat() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 22, 6, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val sameDay = WeatherAlarmScheduler.nextTriggerMillis(7, 0, WeatherAlarmScheduler.REPEAT_DAILY, cal.timeInMillis)
        val sameCal = Calendar.getInstance().apply { timeInMillis = sameDay }
        assertEquals(7, sameCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, sameCal.get(Calendar.MINUTE))
        assertEquals(22, sameCal.get(Calendar.DAY_OF_MONTH))

        val afterCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 22, 7, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nextDay = WeatherAlarmScheduler.nextTriggerMillis(7, 0, WeatherAlarmScheduler.REPEAT_DAILY, afterCal.timeInMillis)
        val nextCal = Calendar.getInstance().apply { timeInMillis = nextDay }
        assertEquals(23, nextCal.get(Calendar.DAY_OF_MONTH))

        val friday = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 25, 8, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertEquals(Calendar.FRIDAY, friday.get(Calendar.DAY_OF_WEEK))
        val weekdayNext = WeatherAlarmScheduler.nextTriggerMillis(7, 0, WeatherAlarmScheduler.REPEAT_WEEKDAYS, friday.timeInMillis)
        assertEquals(Calendar.MONDAY, Calendar.getInstance().apply { timeInMillis = weekdayNext }.get(Calendar.DAY_OF_WEEK))

        val weekendNext = WeatherAlarmScheduler.nextTriggerMillis(7, 0, WeatherAlarmScheduler.REPEAT_WEEKEND, friday.timeInMillis)
        val weekendCal = Calendar.getInstance().apply { timeInMillis = weekendNext }
        assertEquals(Calendar.SATURDAY, weekendCal.get(Calendar.DAY_OF_WEEK))
        assertEquals(26, weekendCal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun alarmScheduler_defersEarlyDeliveryAndRearmsConfiguredTime() {
        // 设定 06:20，系统在 06:12 提前触发：不能播报，应重新预约到当天 06:20。
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 25, 6, 12, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val now = nowCal.timeInMillis
        val target = WeatherAlarmScheduler.todayTargetMillis(6, 20, now)
        val targetCal = Calendar.getInstance().apply { timeInMillis = target }
        assertEquals(6, targetCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(20, targetCal.get(Calendar.MINUTE))
        assertEquals(25, targetCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(target, WeatherAlarmScheduler.earlyRearmTarget(now, target, target))

        // 旧预约残留（scheduledAt 尚未写入）：按设定时间判断同样会延后到 06:20。
        assertEquals(target, WeatherAlarmScheduler.earlyRearmTarget(now, target, 0L))

        // 系统时钟被回调 8 分钟：记录的 epoch 恰为当前时间，但墙上时钟仍是 06:12，也应延后。
        assertEquals(target, WeatherAlarmScheduler.earlyRearmTarget(now, target, now))

        // 正常到点或迟到几分钟：正常播报，不重排。
        assertNull(WeatherAlarmScheduler.earlyRearmTarget(target, target, target))
        assertNull(WeatherAlarmScheduler.earlyRearmTarget(target, target, target - 1000L))
        assertNull(WeatherAlarmScheduler.earlyRearmTarget(target + 5 * 60_000L, target, target))

        // 跨午夜提前到前一天 23:59（设定次日 00:10）：按已预约时间识别并重排。
        val lateNight = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 25, 23, 59, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val tomorrowTarget = WeatherAlarmScheduler.todayTargetMillis(0, 10, lateNight + 11 * 60_000L)
        val todayTarget = WeatherAlarmScheduler.todayTargetMillis(0, 10, lateNight)
        assertEquals(tomorrowTarget, WeatherAlarmScheduler.earlyRearmTarget(lateNight, todayTarget, tomorrowTarget))
    }

    @Test
    fun alarmScheduler_preRefreshesOneMinuteBeforeConfiguredTime() {
        val targetCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 25, 6, 20, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val target = targetCal.timeInMillis
        val pre = WeatherAlarmScheduler.preAlarmTriggerMillis(target)
        val preCal = Calendar.getInstance().apply { timeInMillis = pre }
        assertEquals(6, preCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(19, preCal.get(Calendar.MINUTE))
        assertEquals(0, preCal.get(Calendar.SECOND))

        // 06:17（系统提前 2 分钟触发）仍会执行本次提前刷新，随后 06:20 正式播报。
        val earlyByTwoMinutes = pre - 2 * 60_000L
        assertTrue(WeatherAlarmScheduler.isPreAlarmDue(earlyByTwoMinutes, target))
        // 正常 06:19 及 06:20 前 10 秒都视为本次提前刷新。
        assertTrue(WeatherAlarmScheduler.isPreAlarmDue(pre, target))
        assertTrue(WeatherAlarmScheduler.isPreAlarmDue(target - 10_000L, target))
        // 06:12 提前 8 分钟触发、06:20 之后到达的旧广播都不刷新，交给 sync 重排。
        assertFalse(WeatherAlarmScheduler.isPreAlarmDue(target - 8 * 60_000L, target))
        assertFalse(WeatherAlarmScheduler.isPreAlarmDue(target + 1000L, target))
    }

    @Test
    fun broadcastText_containsGreetingWeatherRainAndAlert() {
        val data = weatherData(
            current = current(temp = 18.0),
            hourly = listOf(
                hourly(8, temp = 18, precipProb = 20),
                hourly(9, temp = 18, precipProb = 75),
                hourly(10, temp = 17, precipProb = 60)
            ),
            daily = listOf(daily(high = 24, low = 15, precip = 20, textCode = 1)),
            alerts = listOf(AlertItem("暴雨橙色预警", "暴雨", "橙色", "详情", "1"))
        )
        val now = LocalDateTime.of(2026, 12, 22, 8, 0)
            .toInstant(ZoneOffset.ofHours(8)).toEpochMilli()
        val text = WeatherBroadcastText.build(data, now)
        assertTrue(text, text.startsWith("早上好，长沙今天"))
        assertTrue(text, text.contains("15到24度"))
        assertTrue(text, text.contains("降水概率") || text.contains("降雨"))
        assertTrue(text, text.contains("暴雨橙色预警"))
        assertFalse(text.contains("null"))
    }
}