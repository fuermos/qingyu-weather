package com.qingyu.weather.data

import android.content.Context
import android.location.Geocoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Open-Meteo 开放天气接口：无需 API Key，非商业使用免费，天气数据采用 CC BY 4.0 许可。
 * 数据来自 ECMWF、GFS、ICON 等数值预报模式；空气质量为 Open-Meteo 提供的 US AQI 参考值。
 * 该数据源不提供中国气象预警与分钟级降水；如需这些功能，可在设置中切回国内聚合源。
 */
object OpenMeteoWeatherApi {
    private const val GEO_BASE = "https://geocoding-api.open-meteo.com/v1/"
    private const val PHOTON_SEARCH = "https://photon.komoot.io/api/"
    private const val FORECAST_BASE = "https://api.open-meteo.com/v1/forecast"
    private const val AIR_BASE = "https://air-quality-api.open-meteo.com/v1/air-quality"
    private const val CHINA_TIMEZONE = "Asia/Shanghai"
    private const val DEFAULT_OFFSET_SECONDS = 28_800
    private val hmFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val pubFormatter: DateTimeFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    suspend fun searchCity(query: String): List<City> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext emptyList()
        // Photon 基于 OpenStreetMap，支持中国县级市 / 区县（如宁乡市）及中文拼音；
        // Open-Meteo Geocoding 在中文区县覆盖和重名排序上不可靠，仅作兜底。
        val photon = searchCityPhoton(q)
        if (photon.isNotEmpty()) return@withContext photon
        searchCityOpenMeteo(q)
    }

    private fun searchCityPhoton(q: String): List<City> {
        val url = PHOTON_SEARCH.toHttpUrl().newBuilder()
            .addQueryParameter("q", q)
            .addQueryParameter("limit", "15")
            .addQueryParameter("osm_tag", "place")
            .build()
        val root = try {
            JSONObject(get(url.toString()))
        } catch (_: Exception) {
            return emptyList()
        }
        val arr = root.optJSONArray("features") ?: return emptyList()
        val ranked = ArrayList<RankedCity>()
        val seen = HashSet<String>()
        for (i in 0 until arr.length()) {
            val f = arr.optJSONObject(i) ?: continue
            val props = f.optJSONObject("properties") ?: continue
            val geom = f.optJSONObject("geometry") ?: continue
            val coords = geom.optJSONArray("coordinates") ?: continue
            val lon = coords.optDoubleOrNull(0) ?: continue
            val lat = coords.optDoubleOrNull(1) ?: continue
            val rawName = props.optString("name").trim()
            if (rawName.isEmpty()) continue
            val osmValue = props.optString("osm_value", "").lowercase(Locale.US)
            val score = photonPlaceScore(rawName, q, osmValue, i)
            if (score < 0) continue
            val name = cleanCityName(rawName)
            val state = props.optString("state", "")
            val country = props.optString("country", "")
            val affiliation = listOf(state, country)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" · ")
            val key = coordKey(lat, lon)
            if (!seen.add(key)) continue
            val city = City(
                id = key,
                name = name,
                affiliation = affiliation,
                lat = lat,
                lon = lon,
                locationKey = key
            )
            ranked.add(RankedCity(city, score, i))
        }
        return ranked
            .sortedWith(compareByDescending<RankedCity> { it.score }.thenBy { it.order })
            .take(12)
            .map { it.city }
    }

    private fun searchCityOpenMeteo(q: String): List<City> {
        val terms = LinkedHashSet<String>()
        terms.add(q)
        if (q.length <= 4 && q.none { it in "市县区州盟" }) terms.add(q + "市")

        val byId = LinkedHashMap<String, Pair<City, Long>>()
        for (term in terms) {
            val url = GEO_BASE.toHttpUrl().newBuilder()
                .addPathSegment("search")
                .addQueryParameter("name", term)
                .addQueryParameter("count", "10")
                .addQueryParameter("language", "zh")
                .addQueryParameter("format", "json")
                .build()
            val root = try {
                JSONObject(get(url.toString()))
            } catch (_: Exception) {
                continue
            }
            val arr = root.optJSONArray("results") ?: continue
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val lat = o.optDoubleOrNull("latitude") ?: continue
                val lon = o.optDoubleOrNull("longitude") ?: continue
                val name = cleanCityName(o.optString("name").ifBlank { q })
                val admin1 = o.optString("admin1", "")
                val country = o.optString("country", "")
                val affiliation = listOf(admin1, country)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(" · ")
                val key = coordKey(lat, lon)
                val city = City(
                    id = key,
                    name = name,
                    affiliation = affiliation,
                    lat = lat,
                    lon = lon,
                    locationKey = key
                )
                val pop = o.optDoubleOrNull("population")?.toLong() ?: 0L
                val old = byId[key]
                if (old == null || pop > old.second) byId[key] = city to pop
            }
        }
        return byId.values.sortedByDescending { it.second }.take(12).map { it.first }
    }

    private fun photonPlaceScore(rawName: String, query: String, osmValue: String, index: Int): Double {
        var baseScore = when (osmValue) {
            "city" -> 90.0
            "county" -> 80.0
            "district" -> 70.0
            "town" -> 55.0
            "village" -> 35.0
            "suburb", "quarter", "neighbourhood", "locality" -> 25.0
            "hamlet" -> 20.0
            "province", "state", "region", "country", "continent",
            "island", "islet", "archipelago", "sea", "ocean" -> return -1.0
            else -> 15.0
        }
        val q = query.trim()
        val n = rawName.trim()
        baseScore += when {
            n == q -> 40.0
            n == q + "市" || n == q + "区" -> 35.0
            n.startsWith(q) -> 10.0
            else -> 0.0
        }
        baseScore += maxOf(0, 15 - index) * 0.1
        return baseScore
    }

    internal fun cleanCityName(raw: String): String {
        val name = raw.trim()
        return if (name.length > 1 && name.endsWith("市")) name.dropLast(1) else name
    }

    suspend fun geoCity(context: Context, lat: Double, lon: Double): City? = withContext(Dispatchers.IO) {
        val key = coordKey(lat, lon)
        // 先用 Photon 反查到区县层级（宁乡市、长沙县、芙蓉区等），避免系统 Geocoder 只返回地级市“长沙市”。
        val photon = PhotonReverse.reverse(lat, lon)
        if (photon != null && photon.name.isNotBlank()) {
            val affiliation = listOf(photon.detail, photon.affiliation)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" · ")
            return@withContext City(
                id = key,
                name = cleanCityName(photon.name),
                affiliation = affiliation,
                lat = lat,
                lon = lon,
                locationKey = key
            )
        }

        // Photon 无结果或网络不可用时回退系统 Geocoder；subAdminArea 通常是区县（如宁乡市），优先于地级市 locality。
        var name = ""
        var affiliation = ""
        try {
            @Suppress("DEPRECATION")
            val geocoder = Geocoder(context, Locale.CHINA)
            @Suppress("DEPRECATION")
            val address = geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
            if (address != null) {
                val sub = address.subAdminArea?.trim().orEmpty()
                val locality = address.locality?.trim().orEmpty()
                val admin = address.adminArea?.trim().orEmpty()
                name = listOf(sub, locality, admin)
                    .firstOrNull { it.isNotBlank() && !PhotonReverse.isStreetLevel(it) }
                    ?: locality.ifBlank { admin }
                val detail = address.subLocality?.trim().orEmpty()
                    .takeIf { it.isNotBlank() && it != name && PhotonReverse.isStreetLevel(it) }
                    .orEmpty()
                affiliation = listOfNotNull(detail, address.adminArea, address.countryName)
                    .map { it.trim() }
                    .filter { it.isNotBlank() && it != name }
                    .distinct()
                    .joinToString(" · ")
            }
        } catch (_: Exception) {
            // 部分国产系统没有系统级 Geocoder，回退为“当前位置”，天气仍按经纬度获取。
        }
        City(
            id = key,
            name = cleanCityName(name).ifBlank { "当前位置" },
            affiliation = affiliation,
            lat = lat,
            lon = lon,
            locationKey = key
        )
    }

    suspend fun fetchWeather(
        city: City,
        timeZoneMode: TimeZoneMode = TimeZoneMode.CHINA
    ): WeatherFetch = withContext(Dispatchers.IO) {
        val forecastUrl = FORECAST_BASE.toHttpUrl().newBuilder()
            .addQueryParameter("latitude", city.lat.toString())
            .addQueryParameter("longitude", city.lon.toString())
            .addQueryParameter(
                "current",
                "temperature_2m,relative_humidity_2m,apparent_temperature,is_day," +
                    "weather_code,pressure_msl,wind_speed_10m,wind_direction_10m"
            )
            .addQueryParameter(
                "hourly",
                "temperature_2m,weather_code,precipitation_probability,precipitation,visibility,uv_index," +
                    "wind_speed_10m,wind_direction_10m"
            )
            .addQueryParameter(
                "daily",
                "weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset," +
                    "precipitation_probability_max,wind_speed_10m_max,wind_direction_10m_dominant"
            )
            .addQueryParameter(
                "timezone",
                if (timeZoneMode == TimeZoneMode.AUTO) "auto" else CHINA_TIMEZONE
            )
            .addQueryParameter("forecast_days", "15")
            .addQueryParameter("wind_speed_unit", "kmh")
            .addQueryParameter("precipitation_unit", "mm")
            .build()
        val forecastText = get(forecastUrl.toString())

        val airText = try {
            val airUrl = AIR_BASE.toHttpUrl().newBuilder()
                .addQueryParameter("latitude", city.lat.toString())
                .addQueryParameter("longitude", city.lon.toString())
                .addQueryParameter(
                    "current",
                    "us_aqi,pm10,pm2_5,carbon_monoxide,nitrogen_dioxide,sulphur_dioxide,ozone"
                )
                .addQueryParameter(
                    "timezone",
                    if (timeZoneMode == TimeZoneMode.AUTO) "auto" else CHINA_TIMEZONE
                )
                .build()
            get(airUrl.toString())
        } catch (_: Exception) {
            null
        }

        val wrapper = JSONObject().apply {
            put("forecast", JSONObject(forecastText))
            if (airText != null) put("air", JSONObject(airText)) else put("air", JSONObject.NULL)
        }
        val raw = wrapper.toString()
        val data = parse(city, raw, System.currentTimeMillis())
            ?: throw IOException("天气接口返回异常")
        WeatherFetch(data, raw)
    }

    fun parse(city: City, raw: String, fetchedAt: Long = System.currentTimeMillis()): WeatherData? {
        return try {
            val wrapper = JSONObject(raw)
            val root = wrapper.optJSONObject("forecast") ?: return null
            val currentObj = root.optJSONObject("current") ?: return null
            val hourlyObj = root.optJSONObject("hourly")
            val dailyObj = root.optJSONObject("daily")
            val airObj = wrapper.optJSONObject("air")

            val currentTimeStr = currentObj.optString("time", "")
            val currentTime = parseLocal(currentTimeStr)
            val hourKey = if (currentTimeStr.length >= 13) currentTimeStr.substring(0, 13) else currentTimeStr
            val hourlyTimes = hourlyObj?.optJSONArray("time") ?: JSONArray()
            var currentIndex = 0
            for (i in 0 until hourlyTimes.length()) {
                if (hourlyTimes.optString(i).startsWith(hourKey)) {
                    currentIndex = i
                    break
                }
            }

            val code = wmoToCode(currentObj.optIntOrNull("weather_code") ?: 0)
            val utcOffsetSeconds = root.optInt("utc_offset_seconds", DEFAULT_OFFSET_SECONDS)
            val offset = ZoneOffset.ofTotalSeconds(utcOffsetSeconds)
            val localNow = currentTime
                ?: Instant.ofEpochMilli(fetchedAt).atOffset(offset).toLocalDateTime()
            val uv = hourlyObj?.optJSONArray("uv_index")?.optDoubleOrNull(currentIndex)?.roundToInt()
            val visibilityM = hourlyObj?.optJSONArray("visibility")?.optDoubleOrNull(currentIndex)

            val current = Current(
                temp = currentObj.optDoubleOrNull("temperature_2m"),
                feelsLike = currentObj.optDoubleOrNull("apparent_temperature"),
                code = code,
                text = WeatherCodes.text(code),
                humidity = currentObj.optIntOrNull("relative_humidity_2m"),
                pressure = currentObj.optIntOrNull("pressure_msl"),
                windDeg = currentObj.optDoubleOrNull("wind_direction_10m"),
                windSpeedKmh = currentObj.optDoubleOrNull("wind_speed_10m"),
                uvIndex = uv,
                visibilityKm = visibilityM?.div(1000.0),
                pubTime = localNow.atOffset(offset).format(pubFormatter)
            )

            val hourly = parseHourly(hourlyObj, hourlyTimes, currentIndex, currentTime)
            val daily = parseDaily(dailyObj, localNow)
            val aqi = parseAirQuality(airObj)
            val updatedAt = localNow.toInstant(offset).toEpochMilli()

            WeatherData(
                city = city,
                current = current,
                hourly = hourly,
                daily = daily,
                aqi = aqi,
                alerts = emptyList(),
                minutely = null,
                updatedAt = updatedAt,
                fetchedAt = fetchedAt,
                source = WeatherSource.OPEN_METEO,
                utcOffsetSeconds = utcOffsetSeconds,
                todayEpochDay = localNow.toLocalDate().toEpochDay()
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseHourly(
        o: JSONObject?,
        times: JSONArray,
        startIndex: Int,
        currentTime: LocalDateTime?
    ): List<HourlyItem> {
        if (o == null || times.length() == 0) return emptyList()
        val tempArr = o.optJSONArray("temperature_2m")
        val codeArr = o.optJSONArray("weather_code")
        val windArr = o.optJSONArray("wind_speed_10m")
        val windDirArr = o.optJSONArray("wind_direction_10m")
        val precipArr = o.optJSONArray("precipitation_probability")
        val precipMmArr = o.optJSONArray("precipitation")

        val start = startIndex.coerceIn(0, maxOf(0, times.length() - 1))
        val end = minOf(times.length(), start + 24)
        val result = ArrayList<HourlyItem>(maxOf(0, end - start))
        for (i in start until end) {
            val dt = parseLocal(times.optString(i))
            result.add(
                HourlyItem(
                    timeLabel = dt?.format(hmFormatter) ?: "--:--",
                    hourLabel = dt?.let { "${it.hour}时" } ?: "--时",
                    temp = tempArr?.optDoubleOrNull(i)?.roundToInt(),
                    code = wmoToCode(codeArr?.optIntOrNull(i) ?: 0),
                    windSpeedKmh = windArr?.optDoubleOrNull(i),
                    windDeg = windDirArr?.optDoubleOrNull(i),
                    aqi = null,
                    precipProb = precipArr?.optIntOrNull(i),
                    precipMm = precipMmArr?.optDoubleOrNull(i)?.takeIf { it >= 0.0 }
                )
            )
        }
        if (result.isNotEmpty() && currentTime != null) {
            result[0] = result[0].copy(timeLabel = result[0].timeLabel.ifBlank { currentTime.format(hmFormatter) })
        }
        return result
    }

    private fun parseDaily(o: JSONObject?, now: LocalDateTime): List<DailyItem> {
        if (o == null) return emptyList()
        val times = o.optJSONArray("time") ?: return emptyList()
        val codeArr = o.optJSONArray("weather_code")
        val maxArr = o.optJSONArray("temperature_2m_max")
        val minArr = o.optJSONArray("temperature_2m_min")
        val sunriseArr = o.optJSONArray("sunrise")
        val sunsetArr = o.optJSONArray("sunset")
        val precipArr = o.optJSONArray("precipitation_probability_max")
        val windSpeedArr = o.optJSONArray("wind_speed_10m_max")
        val windDirArr = o.optJSONArray("wind_direction_10m_dominant")

        val today = now.toLocalDate()
        val count = minOf(15, times.length())
        val result = ArrayList<DailyItem>(count)
        for (i in 0 until count) {
            val date = try {
                LocalDate.parse(times.optString(i))
            } catch (_: Exception) {
                continue
            }
            val code = wmoToCode(codeArr?.optIntOrNull(i) ?: 0)
            val diff = ChronoUnit.DAYS.between(today, date)
            val weekday = when (diff) {
                0L -> "今天"
                1L -> "明天"
                2L -> "后天"
                else -> weekdayName(date.dayOfWeek)
            }
            result.add(
                DailyItem(
                    dateLabel = "${date.monthValue}/${date.dayOfMonth}",
                    weekdayLabel = weekday,
                    codeDay = code,
                    codeNight = code,
                    textDay = WeatherCodes.text(code),
                    textNight = WeatherCodes.text(code),
                    high = maxArr?.optDoubleOrNull(i)?.roundToInt(),
                    low = minArr?.optDoubleOrNull(i)?.roundToInt(),
                    precipProb = precipArr?.optIntOrNull(i),
                    aqi = null,
                    sunrise = formatIsoTime(sunriseArr?.optString(i)),
                    sunset = formatIsoTime(sunsetArr?.optString(i)),
                    windDegDay = windDirArr?.optDoubleOrNull(i),
                    windSpeedDayKmh = windSpeedArr?.optDoubleOrNull(i),
                    dateEpochDay = date.toEpochDay()
                )
            )
        }
        return result
    }

    private fun parseAirQuality(airRoot: JSONObject?): AirQualityData? {
        val c = airRoot?.optJSONObject("current") ?: return null
        val aqi = c.optIntOrNull("us_aqi") ?: return null
        val pm25 = c.optIntOrNull("pm2_5")
        val pm10 = c.optIntOrNull("pm10")
        val so2 = c.optIntOrNull("sulphur_dioxide")
        val no2 = c.optIntOrNull("nitrogen_dioxide")
        val o3 = c.optIntOrNull("ozone")
        val co = c.optDoubleOrNull("carbon_monoxide")?.div(1000.0)
        val primary = when {
            pm25 != null && pm25 > 35 -> "PM2.5"
            pm10 != null && pm10 > 50 -> "PM10"
            o3 != null && o3 > 160 -> "O₃"
            no2 != null && no2 > 80 -> "NO₂"
            else -> "无"
        }
        val category = WeatherCodes.aqiCategory(aqi)
        val suggest = when {
            aqi <= 50 -> "空气质量优，适合户外活动"
            aqi <= 100 -> "空气质量良，敏感人群可适当减少户外运动"
            aqi <= 150 -> "轻度污染，敏感人群减少长时间户外活动"
            aqi <= 200 -> "中度污染，外出建议佩戴口罩"
            aqi <= 300 -> "重度污染，尽量减少户外活动"
            else -> "严重污染，避免户外活动"
        }
        return AirQualityData(
            aqi = aqi,
            category = category,
            primary = primary,
            pm25 = pm25,
            pm10 = pm10,
            so2 = so2,
            no2 = no2,
            o3 = o3,
            co = co,
            suggest = suggest,
            src = "Open-Meteo（US AQI 参考）",
            pubTime = c.optString("time", "")
        )
    }

    private fun wmoToCode(code: Int): Int = when (code) {
        0 -> 0
        1, 2 -> 1
        3 -> 2
        45, 48 -> 18
        51, 53, 55, 61 -> 7
        56, 57, 66, 67 -> 19
        63 -> 8
        65 -> 9
        71 -> 14
        73 -> 15
        75 -> 16
        77, 85 -> 13
        80 -> 3
        81 -> 21
        82 -> 22
        86 -> 26
        95 -> 4
        96, 99 -> 5
        else -> 1
    }

    private fun weekdayName(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "周一"
        DayOfWeek.TUESDAY -> "周二"
        DayOfWeek.WEDNESDAY -> "周三"
        DayOfWeek.THURSDAY -> "周四"
        DayOfWeek.FRIDAY -> "周五"
        DayOfWeek.SATURDAY -> "周六"
        DayOfWeek.SUNDAY -> "周日"
    }

    private fun formatIsoTime(value: String?): String {
        val dt = parseLocal(value) ?: return "--:--"
        return dt.format(hmFormatter)
    }

    private fun parseLocal(value: String?): LocalDateTime? {
        if (value.isNullOrBlank()) return null
        return try {
            LocalDateTime.parse(value)
        } catch (_: Exception) {
            try {
                LocalDateTime.parse(value.replace(" ", "T"))
            } catch (_: Exception) {
                null
            }
        }
    }

    private data class RankedCity(val city: City, val score: Double, val order: Int)

    private fun coordKey(lat: Double, lon: Double): String =
        "om:" + String.format(Locale.US, "%.4f,%.4f", lat, lon)

    private fun get(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "QingyuWeather/1.0 (https://github.com/fuermos/qingyu-weather)")
            .build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            return HttpBodyLimit.readUtf8(resp)
        }
    }

    private fun JSONObject.optDoubleOrNull(key: String): Double? =
        if (!has(key) || isNull(key)) null else optDouble(key).takeIf { !it.isNaN() }

    private fun JSONObject.optIntOrNull(key: String): Int? =
        optDoubleOrNull(key)?.roundToInt()

    private fun JSONArray.optDoubleOrNull(index: Int): Double? {
        if (index < 0 || index >= length()) return null
        if (opt(index) == JSONObject.NULL) return null
        return optDouble(index).takeIf { !it.isNaN() }
    }

    private fun JSONArray.optIntOrNull(index: Int): Int? =
        optDoubleOrNull(index)?.roundToInt()
}