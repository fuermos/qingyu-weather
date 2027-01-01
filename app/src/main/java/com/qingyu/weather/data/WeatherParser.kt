package com.qingyu.weather.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object WeatherParser {
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val hmFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun parse(city: City, raw: String, fetchedAt: Long = System.currentTimeMillis()): WeatherData? {
        return try {
            val root = JSONObject(raw)
            val currentObj = root.optJSONObject("current") ?: return null
            val dailyObj = root.optJSONObject("forecastDaily")
            val hourlyObj = root.optJSONObject("forecastHourly")

            val current = parseCurrent(currentObj)

            val aqi = root.optJSONObject("aqi")?.let { parseAirQuality(it) }
                ?: currentObj.optJSONObject("aqi")?.let { parseAirQuality(it) }

            val todayDate = LocalDate.now(zone)
            val daily = parseDaily(dailyObj, current.pubTime, todayDate)
            val hourly = parseHourly(hourlyObj, current.pubTime)
            val alerts = parseAlerts(root.optJSONArray("alerts"))
            val minutely = parseMinutely(root.optJSONObject("minutely"))
            val updatedAt = root.optLong("updateTime", 0L).takeIf { it > 0L } ?: fetchedAt

            WeatherData(
                city = city,
                current = current,
                hourly = hourly,
                daily = daily,
                aqi = aqi,
                alerts = alerts,
                minutely = minutely,
                updatedAt = updatedAt,
                fetchedAt = fetchedAt,
                source = WeatherSource.XIAOMI,
                todayEpochDay = todayDate.toEpochDay()
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseCurrent(o: JSONObject): Current {
        val wind = o.optJSONObject("wind")
        val windDir = wind?.optJSONObject("direction")?.optString("value")?.toDoubleOrNull()
        val windSpeed = wind?.optJSONObject("speed")?.optString("value")?.toDoubleOrNull()
        val code = o.optString("weather").toIntOrNull() ?: 0
        return Current(
            temp = o.optJSONObject("temperature")?.optString("value")?.toDoubleOrNull(),
            feelsLike = o.optJSONObject("feelsLike")?.optString("value")?.toDoubleOrNull(),
            code = code,
            text = WeatherCodes.text(code),
            humidity = o.optJSONObject("humidity")?.optString("value")?.toDoubleOrNull()?.toInt(),
            pressure = o.optJSONObject("pressure")?.optString("value")?.toDoubleOrNull()?.toInt(),
            windDeg = windDir,
            windSpeedKmh = windSpeed,
            uvIndex = o.optString("uvIndex").toIntOrNull(),
            visibilityKm = o.optJSONObject("visibility")?.optString("value")?.toDoubleOrNull(),
            pubTime = o.optString("pubTime", "")
        )
    }

    private fun parseDaily(
        o: JSONObject?,
        currentPubTime: String,
        today: LocalDate
    ): List<DailyItem> {
        if (o == null) return emptyList()
        val weatherArr = o.optJSONObject("weather")?.optJSONArray("value") ?: return emptyList()
        if (weatherArr.length() == 0) return emptyList()

        val tempArr = o.optJSONObject("temperature")?.optJSONArray("value")
        val precipArr = o.optJSONObject("precipitationProbability")?.optJSONArray("value")
        val aqiArr = o.optJSONObject("aqi")?.optJSONArray("value")
        val sunArr = o.optJSONObject("sunRiseSet")?.optJSONArray("value")
        val windObj = o.optJSONObject("wind")
        val windDirArr = windObj?.optJSONObject("direction")?.optJSONArray("value")
        val windSpeedArr = windObj?.optJSONObject("speed")?.optJSONArray("value")

        val baseDate: LocalDate = parseOffset(o.optString("pubTime"))
            ?.toLocalDate()
            ?: parseOffset(currentPubTime)?.toLocalDate()
            ?: today

        val result = ArrayList<DailyItem>(weatherArr.length())
        for (i in 0 until weatherArr.length()) {
            val w = weatherArr.optJSONObject(i)
            val dayCode = w?.optString("from")?.toIntOrNull() ?: 0
            val nightCode = w?.optString("to")?.toIntOrNull() ?: dayCode
            val t = tempArr?.optJSONObject(i)
            val high = t?.optString("from")?.toDoubleOrNull()?.toInt()
            val low = t?.optString("to")?.toDoubleOrNull()?.toInt()
            val sun = sunArr?.optJSONObject(i)
            val windDir = windDirArr?.optJSONObject(i)?.optString("from")?.toDoubleOrNull()
            val windSpeed = windSpeedArr?.optJSONObject(i)?.optString("from")?.toDoubleOrNull()
            val date = baseDate.plusDays(i.toLong())
            val diff = java.time.temporal.ChronoUnit.DAYS.between(today, date)
            val weekday = when (diff) {
                0L -> "今天"
                1L -> "明天"
                2L -> "后天"
                else -> when (date.dayOfWeek) {
                    DayOfWeek.MONDAY -> "周一"
                    DayOfWeek.TUESDAY -> "周二"
                    DayOfWeek.WEDNESDAY -> "周三"
                    DayOfWeek.THURSDAY -> "周四"
                    DayOfWeek.FRIDAY -> "周五"
                    DayOfWeek.SATURDAY -> "周六"
                    DayOfWeek.SUNDAY -> "周日"
                }
            }
            result.add(
                DailyItem(
                    dateLabel = "${date.monthValue}/${date.dayOfMonth}",
                    weekdayLabel = weekday,
                    codeDay = dayCode,
                    codeNight = nightCode,
                    textDay = WeatherCodes.text(dayCode),
                    textNight = WeatherCodes.text(nightCode),
                    high = high,
                    low = low,
                    precipProb = precipArr?.optString(i)?.toIntOrNull(),
                    aqi = aqiArr?.optString(i)?.toIntOrNull(),
                    sunrise = formatTime(sun?.optString("from")),
                    sunset = formatTime(sun?.optString("to")),
                    windDegDay = windDir,
                    windSpeedDayKmh = windSpeed,
                    dateEpochDay = date.toEpochDay()
                )
            )
        }
        return result
    }

    private fun parseHourly(o: JSONObject?, currentPubTime: String): List<HourlyItem> {
        if (o == null) return emptyList()
        val tempObj = o.optJSONObject("temperature")
        val weatherObj = o.optJSONObject("weather")
        val tempArr = tempObj?.optJSONArray("value") ?: return emptyList()
        val weatherArr = weatherObj?.optJSONArray("value") ?: return emptyList()
        val windArr = o.optJSONObject("wind")?.optJSONArray("value")
        val aqiArr = o.optJSONObject("aqi")?.optJSONArray("value")

        val base = parseOffset(tempObj.optString("pubTime"))
            ?: parseOffset(weatherObj.optString("pubTime"))
            ?: parseOffset(currentPubTime)

        val count = minOf(tempArr.length(), weatherArr.length(), 24)
        val result = ArrayList<HourlyItem>(count)
        for (i in 0 until count) {
            val wind = windArr?.optJSONObject(i)
            val offset = parseOffset(wind?.optString("datetime")) ?: base?.plusHours(i.toLong())
            val timeLabel = offset?.format(hmFormatter) ?: "--:--"
            val hourLabel = offset?.let { "${it.hour}时" } ?: "--时"
            result.add(
                HourlyItem(
                    timeLabel = timeLabel,
                    hourLabel = hourLabel,
                    temp = tempArr.optString(i).toDoubleOrNull()?.toInt(),
                    code = weatherArr.optString(i).toIntOrNull() ?: 0,
                    windSpeedKmh = wind?.optString("speed")?.toDoubleOrNull(),
                    windDeg = wind?.optString("direction")?.toDoubleOrNull(),
                    aqi = aqiArr?.optString(i)?.toIntOrNull()
                )
            )
        }
        return result
    }

    private fun parseAirQuality(o: JSONObject): AirQualityData? {
        val aqi = o.optString("aqi").toIntOrNull() ?: return null
        return AirQualityData(
            aqi = aqi,
            category = WeatherCodes.aqiCategory(aqi),
            primary = o.optString("primary", "").takeIf { it.isNotBlank() && it != "null" } ?: "无",
            pm25 = o.optString("pm25").toDoubleOrNull()?.toInt(),
            pm10 = o.optString("pm10").toDoubleOrNull()?.toInt(),
            so2 = o.optString("so2").toDoubleOrNull()?.toInt(),
            no2 = o.optString("no2").toDoubleOrNull()?.toInt(),
            o3 = o.optString("o3").toDoubleOrNull()?.toInt(),
            co = o.optString("co").toDoubleOrNull(),
            suggest = o.optString("suggest", ""),
            src = o.optString("src", ""),
            pubTime = o.optString("pubTime", "")
        )
    }

    private fun parseAlerts(arr: JSONArray?): List<AlertItem> {
        if (arr == null) return emptyList()
        val result = ArrayList<AlertItem>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title", "")
            if (title.isBlank()) continue
            result.add(
                AlertItem(
                    title = title,
                    type = o.optString("type", ""),
                    level = o.optString("level", ""),
                    detail = o.optString("detail", ""),
                    pubTime = o.optString("pubTime", "")
                )
            )
        }
        return result
    }

    private fun parseMinutely(o: JSONObject?): MinutelyData? {
        val p = o?.optJSONObject("precipitation") ?: return null
        val desc = p.optString("description", "")
        val shortDesc = p.optString("shortDescription", "")
        val arr = p.optJSONArray("value") ?: JSONArray()
        val values = ArrayList<Double>(arr.length())
        for (i in 0 until arr.length()) {
            values.add(arr.optDouble(i, 0.0))
        }
        if (desc.isBlank() && values.isEmpty()) return null
        return MinutelyData(
            description = desc.ifBlank { shortDesc },
            shortDescription = shortDesc.ifBlank { desc },
            values = values,
            isShow = p.optBoolean("isShow", false),
            isRainOrSnow = p.optInt("isRainOrSnow", 0)
        )
    }

    private fun parseOffset(time: String?): OffsetDateTime? {
        if (time.isNullOrBlank()) return null
        return try {
            OffsetDateTime.parse(time)
        } catch (_: Exception) {
            try {
                OffsetDateTime.parse(time.replace(" ", "T"))
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun formatTime(time: String?): String {
        val dt = parseOffset(time) ?: return "--:--"
        return dt.format(hmFormatter)
    }
}