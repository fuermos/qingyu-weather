package com.qingyu.weather.tts

import com.qingyu.weather.data.RainReminderAdvisor
import com.qingyu.weather.data.WeatherData
import com.qingyu.weather.i18n.I18n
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
        val greeting = if (I18n.isEnglish) englishGreeting(hour) else greeting(hour)
        val today = data.today
        if (I18n.isEnglish) return buildEnglish(data, today, greeting, rainThreshold)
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

    private fun englishGreeting(hour: Int): String = when (hour) {
        in 5..8 -> "Good morning"
        in 9..11 -> "Good morning"
        in 12..13 -> "Good afternoon"
        in 14..17 -> "Good afternoon"
        in 18..22 -> "Good evening"
        else -> "Late night"
    }

    private fun buildEnglish(
        data: WeatherData,
        today: com.qingyu.weather.data.DailyItem?,
        greeting: String,
        rainThreshold: Int
    ): String {
        val sb = StringBuilder()
        val condition = I18n.tr(today?.textDay ?: data.current.text)
        sb.append(greeting).append(". ").append(data.city.name).append(" today: ").append(condition)
        val lo = today?.low
        val hi = today?.high
        val cur = data.current.temp?.roundToInt()
        if (hi != null && lo != null) {
            sb.append(", low ").append(lo).append(" to high ").append(hi).append(" degrees")
            if (cur != null) sb.append(", now ").append(cur).append(" degrees")
        } else if (cur != null) {
            sb.append(", currently ").append(cur).append(" degrees")
        }
        val todayProb = today?.precipProb
        if (todayProb != null && todayProb >= 50) {
            sb.append(". Rain chance about ").append(todayProb).append(" percent, remember an umbrella")
        } else {
            val reminder = RainReminderAdvisor.findUpcoming(data, rainThreshold)
            if (reminder != null) {
                sb.append(". ").append(I18n.tr(reminder.text)).append(", remember an umbrella")
            }
        }
        if (data.alerts.isNotEmpty()) {
            val title = I18n.tr(data.alerts.first().title.ifBlank { "气象预警" })
            sb.append(". Active alert: ").append(title).append(". Stay safe")
        }
        sb.append(". Have a great day.")
        return sb.toString()
    }

    val PREVIEW_TEXT: String get() = I18n.tr("你好，这是晴屿天气的语音播报试听。")
}