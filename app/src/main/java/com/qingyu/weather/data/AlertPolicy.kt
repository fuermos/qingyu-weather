package com.qingyu.weather.data

import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.roundToInt

/** 气象预警级别与类型过滤策略（蓝 < 黄 < 橙 < 红）。 */
object AlertPolicy {
    val LEVELS = listOf(
        "blue" to "蓝色",
        "yellow" to "黄色",
        "orange" to "橙色",
        "red" to "红色"
    )

    val ALERT_TYPES = listOf(
        "暴雨", "暴雪", "大风", "高温", "寒潮", "雷电",
        "冰雹", "大雾", "道路结冰", "其他"
    )

    fun normalizeLevel(id: String?): String {
        val key = id?.trim()?.lowercase().orEmpty()
        return if (LEVELS.any { it.first == key }) key else "orange"
    }

    fun levelRank(level: String?, title: String? = null): Int {
        val text = "${level.orEmpty()} ${title.orEmpty()}"
        return when {
            text.contains("红") || text.contains("red", ignoreCase = true) -> 4
            text.contains("橙") || text.contains("orange", ignoreCase = true) -> 3
            text.contains("黄") || text.contains("yellow", ignoreCase = true) -> 2
            text.contains("蓝") || text.contains("blue", ignoreCase = true) -> 1
            else -> 2 // 缺少等级信息时按黄色保守处理
        }
    }

    fun rankOfLevelId(id: String?): Int = when (normalizeLevel(id)) {
        "blue" -> 1
        "yellow" -> 2
        "orange" -> 3
        "red" -> 4
        else -> 3
    }

    fun levelLabel(id: String): String =
        LEVELS.firstOrNull { it.first == normalizeLevel(id) }?.second ?: "橙色"

    fun canonicalType(alert: AlertItem): String {
        val text = "${alert.type} ${alert.title}"
        val type = ALERT_TYPES.firstOrNull { it != "其他" && text.contains(it) }
        return type ?: "其他"
    }

    fun matches(alert: AlertItem, minLevel: String, selectedTypes: Set<String>): Boolean {
        if (levelRank(alert.level, alert.title) < rankOfLevelId(minLevel)) {
            return false
        }
        if (selectedTypes.isEmpty()) return true
        return canonicalType(alert) in selectedTypes
    }

    fun filter(
        alerts: List<AlertItem>,
        minLevel: String,
        selectedTypes: Set<String>
    ): List<AlertItem> = alerts.filter { matches(it, minLevel, selectedTypes) }

    fun alertText(alert: AlertItem): String {
        val title = alert.title.ifBlank { canonicalType(alert) + "预警" }
        return title + if (alert.level.isNotBlank() && !title.contains(alert.level)) {
            "（${alert.level}）"
        } else {
            ""
        }
    }
}

/**
 * Open-Meteo 没有官方气象预警等级时的数值兜底：
 * 高温 / 寒潮 / 大风 / 暴雨 / 暴雪 / 雷电，全部标记为「数值参考」并只在无官方预警时使用。
 */
object ExtremeWeatherAdvisor {
    fun find(data: WeatherData): List<AlertItem> {
        val result = ArrayList<AlertItem>(4)
        val date = try {
            Instant.ofEpochMilli(data.updatedAt)
                .atOffset(ZoneOffset.ofTotalSeconds(data.utcOffsetSeconds))
                .toLocalDate()
                .toString()
        } catch (_: Exception) {
            "today"
        }
        fun add(type: String, rank: Int, detail: String) {
            result.add(
                AlertItem(
                    title = "$type（数值参考）",
                    type = type,
                    level = when (rank) {
                        1 -> "蓝色"
                        2 -> "黄色"
                        3 -> "橙色"
                        else -> "红色"
                    },
                    detail = "$detail 非官方气象预警，仅供参考。",
                    pubTime = date
                )
            )
        }

        val today = data.today
        val high = today?.high ?: data.hourly.take(12).mapNotNull { it.temp }.maxOrNull()
        if (high != null && high >= 35) {
            val rank = when {
                high >= 40 -> 4
                high >= 37 -> 3
                else -> 2
            }
            add("高温", rank, "Open-Meteo 数值参考：最高气温 ${high}°C，请注意防暑降温。")
        }
        val low = today?.low ?: data.hourly.take(12).mapNotNull { it.temp }.minOrNull()
        if (low != null && low <= -5) {
            val rank = when {
                low <= -15 -> 4
                low <= -10 -> 3
                else -> 2
            }
            add("寒潮", rank, "Open-Meteo 数值参考：最低气温 ${low}°C，请注意防寒保暖。")
        }
        val wind = maxOf(
            today?.windSpeedDayKmh ?: 0.0,
            data.hourly.take(6).mapNotNull { it.windSpeedKmh }.maxOrNull() ?: 0.0
        )
        if (wind >= 39) {
            val rank = when {
                wind >= 89 -> 4
                wind >= 62 -> 3
                else -> 2
            }
            add("大风", rank, "Open-Meteo 数值参考：阵风/风速约 ${wind.roundToInt()} km/h，请注意高空坠物。")
        }

        var rainRank = 0
        var snowRank = 0
        var thunder = false
        for (item in data.hourly.take(12)) {
            val c = item.code
            val r = when (c) {
                9 -> 2
                10, 23 -> 3
                11, 12, 24, 25 -> 4
                else -> 0
            }
            if (r > rainRank) rainRank = r
            val s = when (c) {
                15, 26 -> 2
                16, 27 -> 3
                17, 28 -> 4
                else -> 0
            }
            if (s > snowRank) snowRank = s
            if (c == 4 || c == 5) thunder = true
        }
        if (rainRank > 0) {
            add("暴雨", rainRank, "Open-Meteo 数值参考：未来 12 小时预报有大雨到暴雨级别降水，请注意防范。")
        }
        if (snowRank > 0) {
            add("暴雪", snowRank, "Open-Meteo 数值参考：未来 12 小时预报有中到大雪级别降雪，请注意防滑保暖。")
        }
        if (thunder) {
            add("雷电", 2, "Open-Meteo 数值参考：未来 12 小时预报有雷阵雨，请注意防范雷电。")
        }
        return result
    }
}