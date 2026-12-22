package com.qingyu.weather.data

/**
 * 默认 Open-Meteo 源没有分钟级降水，这里用逐小时降水概率给出保守的「未来 3 小时可能降水」提醒。
 * 只做趋势提醒，不伪装成分钟级 nowcast；小米源已有分钟级降水时不会走这里。
 */
data class RainProbabilityReminder(
    val key: String,
    val text: String
)

/** 单个城市的降雨提醒冷却策略：同一事件 3 小时、不同事件至少间隔 30 分钟。 */
object RainReminderCooldown {
    const val SAME_EVENT_MS = 3 * 60 * 60 * 1000L
    const val DIFFERENT_EVENT_MS = 30 * 60 * 1000L

    fun canNotify(now: Long, lastAt: Long, lastKey: String?, eventKey: String): Boolean {
        if (lastAt <= 0L) return true
        val gap = if (eventKey == lastKey) SAME_EVENT_MS else DIFFERENT_EVENT_MS
        return now - lastAt >= gap
    }
}

object RainReminderAdvisor {
    const val PROBABILITY_THRESHOLD = 60

    fun findUpcoming(
        data: WeatherData,
        threshold: Int = PROBABILITY_THRESHOLD
    ): RainProbabilityReminder? {
        if (data.minutely != null) return null
        val minProb = threshold.coerceIn(1, 100)
        val currentCode = data.current.code
        if (WeatherCodes.isRainy(currentCode) || WeatherCodes.isSnowy(currentCode) ||
            WeatherCodes.isThunder(currentCode)
        ) return null

        // hourly[0] 是当前小时；只检查接下来 3 个整点。
        val upcoming = data.hourly.drop(1).take(3)
        if (upcoming.isEmpty()) return null
        val hit = upcoming.firstOrNull { (it.precipProb ?: 0) >= minProb } ?: return null
        val probability = hit.precipProb ?: return null
        val snow = WeatherCodes.isSnowy(hit.code)
        val type = if (snow) "降雪" else "降雨"
        val key = "open-meteo-prob:${hit.hourLabel}:$snow"
        val text = "预计${hit.hourLabel}左右可能有${type}（概率约 ${probability}%）"
        return RainProbabilityReminder(key, text)
    }
}