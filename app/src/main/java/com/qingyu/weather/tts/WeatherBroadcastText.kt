package com.qingyu.weather.tts

import com.qingyu.weather.data.RainReminderAdvisor
import com.qingyu.weather.data.WeatherData
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.roundToInt

/** 天气闹钟播报文本：固定模板，保证 10 秒左右能读完。 */
object WeatherBroadcastText {
    fun greeting(hour: Int): String = when (hour) {
        in 5..8 -> "早上好"
        in 9..11 -> "上午好"
        in 12..13 -> "中午好"
        in 14..17 -> "下午好"
        in 18..22 -> "晚上好"
        else -> "夜深了"
    }

    fun build(
        data: WeatherData,
        nowMillis: Long = System.currentTimeMillis(),
        rainThreshold: Int = 60
    ): String {
        val hour = try {
            val offset = ZoneOffset.ofTotalSeconds(data.utcOffsetSeconds)
            Instant.ofEpochMilli(nowMillis).atOffset(offset).hour
        } catch (_: Exception) {
            8
        }
        val greeting = greeting(hour)
        val today = data.today
        val sb = StringBuilder()
        sb.append(greeting).append("，").append(data.city.name).append("今天")
            .append(today?.textDay ?: data.current.text)

        val lo = today?.low
        val hi = today?.high
        val cur = data.current.temp?.roundToInt()
        if (hi != null && lo != null) {
            sb.append("，气温").append(lo).append("到").append(hi).append("度")
            if (cur != null) sb.append("，当前").append(cur).append("度")
        } else if (cur != null) {
            sb.append("，当前气温").append(cur).append("度")
        }

        val todayProb = today?.precipProb
        if (todayProb != null && todayProb >= 50) {
            sb.append("，降水概率约").append(todayProb).append("%，出门记得带伞")
        } else {
            val reminder = RainReminderAdvisor.findUpcoming(data, rainThreshold)
            if (reminder != null) {
                sb.append("，").append(reminder.text).append("，出门记得带伞")
            }
        }

        if (data.alerts.isNotEmpty()) {
            val first = data.alerts.first()
            val title = first.title.ifBlank { "气象预警" }
            sb.append("，目前有").append(title).append("，请注意防范")
        }
        sb.append("。祝你今天顺利。")
        return sb.toString()
    }

    const val PREVIEW_TEXT = "你好，这是晴屿天气的语音播报试听。"
}