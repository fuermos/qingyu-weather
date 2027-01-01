package com.qingyu.weather.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * 跨天加载离线缓存时，把每日预报重新对齐到当前日期：
 * - 丢弃已经过去的日期；
 * - 重新计算“今天 / 明天 / 后天 / 周X”标签；
 * - 更新 today 所匹配的日期，避免继续读取昨天的日高低温。
 */
object WeatherDayAlignment {
    fun align(data: WeatherData, nowMillis: Long = System.currentTimeMillis()): WeatherData {
        if (data.daily.isEmpty() || data.daily.none { it.dateEpochDay != null }) return data
        val today = Instant.ofEpochMilli(nowMillis)
            .atOffset(ZoneOffset.ofTotalSeconds(data.utcOffsetSeconds))
            .toLocalDate()
        val todayEpochDay = today.toEpochDay()
        val aligned = data.daily.mapNotNull { item ->
            val dateEpochDay = item.dateEpochDay ?: return@mapNotNull item
            if (dateEpochDay < todayEpochDay) return@mapNotNull null
            item.copy(weekdayLabel = weekdayLabel(dateEpochDay, todayEpochDay))
        }
        return data.copy(daily = aligned, todayEpochDay = todayEpochDay)
    }

    internal fun weekdayLabel(dateEpochDay: Long, todayEpochDay: Long): String {
        val diff = dateEpochDay - todayEpochDay
        return when (diff) {
            0L -> "今天"
            1L -> "明天"
            2L -> "后天"
            else -> if (diff < 0L) {
                "昨天"
            } else {
                when (LocalDate.ofEpochDay(dateEpochDay).dayOfWeek) {
                    DayOfWeek.MONDAY -> "周一"
                    DayOfWeek.TUESDAY -> "周二"
                    DayOfWeek.WEDNESDAY -> "周三"
                    DayOfWeek.THURSDAY -> "周四"
                    DayOfWeek.FRIDAY -> "周五"
                    DayOfWeek.SATURDAY -> "周六"
                    DayOfWeek.SUNDAY -> "周日"
                }
            }
        }
    }
}
