package com.qingyu.weather.data

import org.json.JSONArray
import org.json.JSONObject

data class City(
    val id: String,
    val name: String,
    val affiliation: String,
    val lat: Double,
    val lon: Double,
    val locationKey: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("affiliation", affiliation)
        put("lat", lat)
        put("lon", lon)
        put("locationKey", locationKey)
    }

    companion object {
        fun fromJson(o: JSONObject): City? {
            val id = o.optString("id")
            val locationKey = o.optString("locationKey")
            if (id.isBlank() || locationKey.isBlank()) return null
            return City(
                id = id,
                name = o.optString("name", "未知城市"),
                affiliation = o.optString("affiliation", ""),
                lat = o.optDouble("lat", 0.0),
                lon = o.optDouble("lon", 0.0),
                locationKey = locationKey
            )
        }

        fun listFromJson(raw: String?): List<City> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { fromJson(it) }?.let { add(it) }
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        fun listToJson(cities: List<City>): String {
            val arr = JSONArray()
            cities.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }
    }
}

data class Current(
    val temp: Double?,
    val feelsLike: Double?,
    val code: Int,
    val text: String,
    val humidity: Int?,
    val pressure: Int?,
    val windDeg: Double?,
    val windSpeedKmh: Double?,
    val uvIndex: Int?,
    val visibilityKm: Double?,
    val pubTime: String
) {
    val windDirText: String get() = WeatherCodes.windDirectionText(windDeg)
    val windLevel: Int get() = WeatherCodes.windLevel(windSpeedKmh)
}

data class HourlyItem(
    val timeLabel: String,
    val hourLabel: String,
    val temp: Int?,
    val code: Int,
    val windSpeedKmh: Double?,
    val windDeg: Double?,
    val aqi: Int?,
    /** 逐小时降水概率（%），目前 Open-Meteo 提供；小米源可能为空。 */
    val precipProb: Int? = null,
    /** 逐小时降水量（mm），目前 Open-Meteo 提供；小米源与旧缓存可能为空。 */
    val precipMm: Double? = null
)

data class DailyItem(
    val dateLabel: String,
    val weekdayLabel: String,
    val codeDay: Int,
    val codeNight: Int,
    val textDay: String,
    val textNight: String,
    val high: Int?,
    val low: Int?,
    val precipProb: Int?,
    val aqi: Int?,
    val sunrise: String,
    val sunset: String,
    val windDegDay: Double?,
    val windSpeedDayKmh: Double?,
    /** 该日预报对应的本地日期（epoch day）；旧缓存/测试数据可能为空。 */
    val dateEpochDay: Long? = null
)

data class AirQualityData(
    val aqi: Int,
    val category: String,
    val primary: String,
    val pm25: Int?,
    val pm10: Int?,
    val so2: Int?,
    val no2: Int?,
    val o3: Int?,
    val co: Double?,
    val suggest: String,
    val src: String,
    val pubTime: String
)

data class AlertItem(
    val title: String,
    val type: String,
    val level: String,
    val detail: String,
    val pubTime: String
)

data class MinutelyData(
    val description: String,
    val shortDescription: String,
    val values: List<Double>,
    val isShow: Boolean,
    val isRainOrSnow: Int
) {
    val maxValue: Double get() = values.maxOrNull() ?: 0.0
}

data class WeatherFetch(val data: WeatherData, val raw: String)

enum class WeatherSource(
    val id: String,
    val label: String,
    val description: String
) {
    OPEN_METEO(
        "open_meteo",
        "Open-Meteo（推荐，开放许可）",
        "无需 API Key，非商业使用免费，天气数据采用 CC BY 4.0 许可；空气质量为 US AQI 参考值，不提供国内气象预警与分钟级降水。"
    ),
    XIAOMI(
        "xiaomi",
        "小米天气（国内聚合，非官方接口）",
        "国内城市聚合数据，含气象预警、分钟级降水与国内 AQI；接口并非官方开放 API，仅供个人学习与自用，请勿商用。"
    );

    companion object {
        fun fromId(id: String?): WeatherSource =
            entries.firstOrNull { it.id == id } ?: OPEN_METEO
    }
}

data class WeatherData(
    val city: City,
    val current: Current,
    val hourly: List<HourlyItem>,
    val daily: List<DailyItem>,
    val aqi: AirQualityData?,
    val alerts: List<AlertItem>,
    val minutely: MinutelyData?,
    val updatedAt: Long,
    val fetchedAt: Long,
    val source: WeatherSource = WeatherSource.XIAOMI,
    /** 当前城市数据所使用的 UTC 偏移（秒）；默认国内北京时间 +08:00。 */
    val utcOffsetSeconds: Int = 28_800,
    /** 当前天气数据所属的本地日期（epoch day），用于跨天缓存时正确取“今天”。 */
    val todayEpochDay: Long? = null
) {
    val today: DailyItem?
        get() {
            val todayDay = todayEpochDay ?: return daily.firstOrNull()
            return daily.firstOrNull { it.dateEpochDay == todayDay }
        }
}

/** 时间显示时区设置：国内用户默认北京时间，海外城市可切换为跟随城市当地时间。 */
enum class TimeZoneMode(val id: String, val label: String) {
    CHINA("china", "国内时区（北京时间）"),
    AUTO("auto", "跟随城市（自动）");

    companion object {
        fun fromId(id: String?): TimeZoneMode =
            entries.firstOrNull { it.id == id } ?: CHINA
    }
}

data class LifeIndex(
    val emoji: String,
    val title: String,
    val level: String,
    val advice: String
)

object WeatherCodes {
    private val textMap = mapOf(
        0 to "晴", 1 to "多云", 2 to "阴", 3 to "阵雨", 4 to "雷阵雨",
        5 to "雷阵雨伴冰雹", 6 to "雨夹雪", 7 to "小雨", 8 to "中雨", 9 to "大雨",
        10 to "暴雨", 11 to "大暴雨", 12 to "特大暴雨", 13 to "阵雪", 14 to "小雪",
        15 to "中雪", 16 to "大雪", 17 to "暴雪", 18 to "雾", 19 to "冻雨",
        20 to "沙尘暴", 21 to "小到中雨", 22 to "中到大雨", 23 to "大到暴雨",
        24 to "暴雨到大暴雨", 25 to "大暴雨到特大暴雨", 26 to "小到中雪",
        27 to "中到大雪", 28 to "大到暴雪", 29 to "浮尘", 30 to "扬沙",
        31 to "强沙尘暴", 53 to "霾", 54 to "霾", 55 to "霾", 56 to "霾"
    )

    fun text(code: Int): String = textMap[code] ?: "未知"

    fun emoji(code: Int, isNight: Boolean = false): String = when (code) {
        0 -> if (isNight) "🌙" else "☀️"
        1 -> if (isNight) "☁️" else "⛅"
        2 -> "☁️"
        3, 7, 8, 9, 10, 11, 12, 21, 22, 23, 24, 25 -> "🌧️"
        4 -> "⛈️"
        5 -> "⛈️"
        6, 19 -> "🌨️"
        13, 14, 15, 16, 17, 26, 27, 28 -> "❄️"
        18 -> "🌫️"
        20, 29, 30, 31 -> "🌪️"
        53, 54, 55, 56 -> "🌫️"
        else -> "🌤️"
    }

    fun isRainy(code: Int): Boolean =
        code in listOf(3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 19, 21, 22, 23, 24, 25)

    fun isSnowy(code: Int): Boolean =
        code in listOf(6, 13, 14, 15, 16, 17, 19, 26, 27, 28)

    fun isThunder(code: Int): Boolean = code == 4 || code == 5

    fun isDusty(code: Int): Boolean = code in listOf(20, 29, 30, 31)

    fun isHazy(code: Int): Boolean = code in listOf(53, 54, 55, 56)

    fun isSevere(code: Int): Boolean = code in listOf(
        4, 5, 10, 11, 12, 16, 17, 20, 24, 25, 28, 31
    )

    fun windDirectionText(deg: Double?): String {
        if (deg == null) return "—"
        val d = ((deg % 360) + 360) % 360
        return when {
            d >= 337.5 || d < 22.5 -> "北风"
            d < 67.5 -> "东北风"
            d < 112.5 -> "东风"
            d < 157.5 -> "东南风"
            d < 202.5 -> "南风"
            d < 247.5 -> "西南风"
            d < 292.5 -> "西风"
            else -> "西北风"
        }
    }

    fun windLevel(kmh: Double?): Int {
        if (kmh == null) return 0
        return when {
            kmh < 1 -> 0
            kmh < 6 -> 1
            kmh < 12 -> 2
            kmh < 20 -> 3
            kmh < 29 -> 4
            kmh < 39 -> 5
            kmh < 50 -> 6
            kmh < 62 -> 7
            kmh < 75 -> 8
            kmh < 89 -> 9
            kmh < 103 -> 10
            kmh < 118 -> 11
            else -> 12
        }
    }

    fun aqiCategory(aqi: Int): String = when {
        aqi <= 50 -> "优"
        aqi <= 100 -> "良"
        aqi <= 150 -> "轻度污染"
        aqi <= 200 -> "中度污染"
        aqi <= 300 -> "重度污染"
        else -> "严重污染"
    }

    fun uvLevel(uv: Int): String = when {
        uv <= 2 -> "弱"
        uv <= 5 -> "中等"
        uv <= 7 -> "强"
        uv <= 10 -> "很强"
        else -> "极强"
    }

    fun uvAdvice(uv: Int): String = when {
        uv <= 2 -> "无需特别防护"
        uv <= 5 -> "外出建议涂防晒"
        uv <= 7 -> "避免正午暴晒，注意防晒"
        else -> "尽量减少正午外出，做好硬防晒"
    }
}