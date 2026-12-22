package com.qingyu.weather.data

import kotlin.math.abs
import kotlin.math.roundToInt

data class WeatherChangeReminder(
    val key: String,
    val text: String
)

/**
 * 一天中天气突变提醒：比较未来 3 小时与当前情况。
 * 只做「气温骤变」与「降水概率跃升」两类，避免规则过多造成打扰。
 */
object WeatherChangeAdvisor {
    const val DEFAULT_TEMP_DELTA = 6
    const val DEFAULT_PRECIP_JUMP = 40
    val TEMP_OPTIONS = listOf(4, 6, 8, 10)
    val PRECIP_OPTIONS = listOf(30, 40, 50, 60)

    fun findUpcoming(
        data: WeatherData,
        tempDelta: Int = DEFAULT_TEMP_DELTA,
        precipJump: Int = DEFAULT_PRECIP_JUMP
    ): WeatherChangeReminder? {
        val upcoming = data.hourly.drop(1).take(3)
        if (upcoming.isEmpty()) return null

        val baseTemp = data.current.temp ?: data.hourly.firstOrNull()?.temp?.toDouble()
        var tempHit: HourlyItem? = null
        var tempDiff = 0.0
        if (baseTemp != null) {
            for (item in upcoming) {
                val t = item.temp?.toDouble() ?: continue
                val diff = t - baseTemp
                if (abs(diff) > abs(tempDiff)) {
                    tempDiff = diff
                    tempHit = item
                }
            }
        }

        val parts = ArrayList<String>(2)
        val tempThreshold = tempDelta.coerceAtLeast(1)
        if (tempHit != null && abs(tempDiff) >= tempThreshold) {
            val target = tempHit.temp?.toDouble() ?: 0.0
            val base = baseTemp ?: target
            val delta = abs(tempDiff).roundToInt()
            val verb = if (tempDiff < 0) "骤降" else "骤升"
            parts.add(
                "预计${tempHit.hourLabel}左右气温${verb}约 ${delta}°C（${base.roundToInt()}°→${target.roundToInt()}°）"
            )
        }

        // 当前已经在降水时，不再用降水概率跃升重复提醒；当前数据没有概率时跳过。
        val currentlyWet = WeatherCodes.isRainy(data.current.code) ||
            WeatherCodes.isSnowy(data.current.code) ||
            WeatherCodes.isThunder(data.current.code)
        var probHit: HourlyItem? = null
        var probDelta = 0
        val baseProb = data.hourly.firstOrNull()?.precipProb
        if (!currentlyWet && baseProb != null) {
            for (item in upcoming) {
                val p = item.precipProb ?: continue
                val d = p - baseProb
                if (d > probDelta) {
                    probDelta = d
                    probHit = item
                }
            }
        }
        if (probHit != null && probHit.precipProb != null &&
            probHit.precipProb >= 50 && probDelta >= precipJump.coerceAtLeast(1)
        ) {
            parts.add(
                "预计${probHit.hourLabel}左右降水概率升至 ${probHit.precipProb}%（较现在 +${probDelta}%）"
            )
        }

        if (parts.isEmpty()) return null
        val hourKey = tempHit?.hourLabel ?: probHit?.hourLabel ?: "--"
        val key = "change:$hourKey:${abs(tempDiff).roundToInt()}:$probDelta"
        return WeatherChangeReminder(key, parts.joinToString("；"))
    }
}