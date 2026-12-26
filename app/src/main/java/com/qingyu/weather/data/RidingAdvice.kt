package com.qingyu.weather.data

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale

data class RidingWindow(
    val dayLabel: String,
    val start: String,
    val end: String,
    val reason: String
)

data class RidingPlan(
    val windows: List<RidingWindow>,
    val verdict: String,
    val headline: String,
    val tip: String,
    val sunrise: String,
    val sunset: String,
    val daylight: String
)

/**
 * 本地计算「骑摩托天气/时间建议」：相比散步更看重能见度、防雨、风力和路面干燥，
 * 只推荐日出后一小时至日落前一小时内的白天窗口，夜间不推荐骑行。
 */
object RidingAdvisor {

    private data class Candidate(
        val absMin: Int,
        val dayOffset: Int,
        val minutes: Int,
        val sunset: Int,
        val score: Int,
        val temp: Int?,
        val wind: Double?,
        val aqi: Int?,
        val precipProb: Int?,
        val precipMm: Double?
    )

    private data class WindowPick(
        val indices: IntArray,
        val absMin: Int,
        val startMin: Int,
        val endMin: Int,
        val dayOffset: Int,
        val score: Int,
        val candidate: Candidate
    )

    fun compute(data: WeatherData, now: LocalDateTime? = null): RidingPlan {
        val offset = ZoneOffset.ofTotalSeconds(data.utcOffsetSeconds)
        val localNow = now ?: Instant.ofEpochMilli(System.currentTimeMillis())
            .atOffset(offset)
            .toLocalDateTime()
        val today = data.today
        val tomorrow = data.daily.getOrNull(1)
        val sunriseText = today?.sunrise?.takeUnless { it.isBlank() || it == "--:--" } ?: "--:--"
        val sunsetText = today?.sunset?.takeUnless { it.isBlank() || it == "--:--" } ?: "--:--"
        val todaySunrise = parseClock(today?.sunrise) ?: (6 * 60)
        val todaySunset = parseClock(today?.sunset) ?: (19 * 60)
        val tomorrowSunrise = parseClock(tomorrow?.sunrise) ?: todaySunrise
        val tomorrowSunset = parseClock(tomorrow?.sunset) ?: todaySunset
        val daylight = if (sunriseText != "--:--" && sunsetText != "--:--" && todaySunset > todaySunrise) {
            val mins = todaySunset - todaySunrise
            "日照 ${mins / 60}小时${mins % 60}分"
        } else ""
        val nowMin = localNow.hour * 60 + localNow.minute

        var dayOffset = 0
        var prevMinutes = -1
        var seenClock = false
        val candidates = ArrayList<Candidate>()
        for (item in data.hourly.take(24)) {
            val mins = parseClock(item.timeLabel) ?: continue
            if (!seenClock) {
                dayOffset = 0
                seenClock = true
            } else if (mins < prevMinutes) {
                dayOffset++
            }
            prevMinutes = mins
            if (dayOffset > 1) continue
            if (dayOffset == 0 && mins < nowMin) continue
            val sunrise = if (dayOffset == 0) todaySunrise else tomorrowSunrise
            val sunset = if (dayOffset == 0) todaySunset else tomorrowSunset
            // 骑行视线和保暖要求更高：日出后 1 小时到日落前 1 小时。
            if (mins < sunrise + 60 || mins + 60 > sunset - 60) continue

            val code = item.code
            val temp = item.temp
            val wind = item.windSpeedKmh
            val aqi = item.aqi ?: data.aqi?.aqi
            val precipProb = item.precipProb
            val precipMm = item.precipMm
            if (WeatherCodes.isRainy(code) || WeatherCodes.isSnowy(code) ||
                WeatherCodes.isSevere(code) || WeatherCodes.isThunder(code) ||
                WeatherCodes.isDusty(code) || WeatherCodes.isHazy(code) || code == 18
            ) continue
            if (precipProb != null && precipProb >= 40) continue
            if (precipMm != null && precipMm >= 0.5) continue
            if (aqi != null && aqi > 150) continue
            if (temp != null && (temp >= 36 || temp <= 0)) continue
            if (wind != null && wind > 35) continue

            var score = 72
            if (temp != null) {
                score += when (temp) {
                    in 15..26 -> 18
                    in 10..29 -> 10
                    in 5..32 -> 0
                    else -> -16
                }
            }
            if (wind != null) {
                score += when {
                    wind <= 15 -> 10
                    wind <= 25 -> 4
                    else -> -10
                }
            }
            if (aqi != null) {
                score += when {
                    aqi <= 50 -> 8
                    aqi <= 100 -> 2
                    else -> -12
                }
            }
            if (precipProb != null) {
                score += when {
                    precipProb <= 10 -> 6
                    precipProb >= 25 -> -10
                    else -> 0
                }
            }
            if (precipMm != null && precipMm >= 0.2) score -= 16
            // 午后高温穿骑行装备闷热，晴天正午略降权。
            val hour = mins / 60
            if (temp != null && temp >= 30 && hour in 11..16) score -= 12
            if (score < 68) continue

            candidates.add(
                Candidate(
                    absMin = dayOffset * 1440 + mins,
                    dayOffset = dayOffset,
                    minutes = mins,
                    sunset = sunset,
                    score = score,
                    temp = temp,
                    wind = wind,
                    aqi = aqi,
                    precipProb = precipProb,
                    precipMm = precipMm
                )
            )
        }

        // 优先推荐连续 2 小时窗口，同时保留 1 小时窗口，最多挑 2 段且间隔至少 2 小时。
        val picks = ArrayList<WindowPick>()
        for (i in candidates.indices) {
            val a = candidates[i]
            picks.add(
                WindowPick(
                    indices = intArrayOf(i),
                    absMin = a.absMin,
                    startMin = a.minutes,
                    endMin = minOf(a.minutes + 60, a.sunset),
                    dayOffset = a.dayOffset,
                    score = a.score - 2,
                    candidate = a
                )
            )
            if (i + 1 < candidates.size) {
                val b = candidates[i + 1]
                if (b.absMin - a.absMin == 60) {
                    picks.add(
                        WindowPick(
                            indices = intArrayOf(i, i + 1),
                            absMin = a.absMin,
                            startMin = a.minutes,
                            endMin = minOf(b.minutes + 60, b.sunset),
                            dayOffset = a.dayOffset,
                            score = minOf(a.score, b.score) + 2,
                            candidate = a
                        )
                    )
                }
            }
        }
        picks.sortWith(
            compareByDescending<WindowPick> { it.score }
                .thenBy { it.absMin }
        )
        val selectedPicks = ArrayList<WindowPick>()
        for (pick in picks) {
            if (selectedPicks.size >= 2) break
            val tooClose = selectedPicks.any { chosen ->
                pick.indices.any { i ->
                    chosen.indices.any { j ->
                        kotlin.math.abs(candidates[i].absMin - candidates[j].absMin) <= 120
                    }
                }
            }
            if (tooClose) continue
            selectedPicks.add(pick)
        }
        selectedPicks.sortBy { it.absMin }

        val windows = selectedPicks.map { pick ->
            RidingWindow(
                dayLabel = if (pick.dayOffset == 0) "今天" else "明天",
                start = fmtClock(pick.startMin),
                end = fmtClock(pick.endMin),
                reason = reasonFor(pick.candidate)
            )
        }

        val hasToday = selectedPicks.any { it.dayOffset == 0 }
        val hasTomorrow = selectedPicks.any { it.dayOffset == 1 }
        val afterSunset = nowMin >= todaySunset && sunriseText != "--:--" && sunsetText != "--:--"
        val headline: String
        val tip: String
        val verdict: String
        if (windows.isNotEmpty()) {
            verdict = "适合骑行"
            headline = when {
                !hasToday && hasTomorrow -> "今天日落已过，推荐明天再骑车"
                hasToday && hasTomorrow -> "推荐 ${windows.size} 段骑摩托好时光"
                windows.size == 1 -> "推荐 ${windows.first().start}–${windows.first().end} 骑摩托"
                else -> "今天有 ${windows.size} 段骑摩托好时光"
            }
            tip = if (hasToday) {
                "已避开降水、大雾、大风、低能见度与空气较差时段；骑行请戴好头盔与护具，早晚注意保暖与路面湿滑。"
            } else {
                "今天白天时段已经结束；明天日出后与日落前光线充足、气温更舒适，适合骑车出发。"
            }
        } else if (afterSunset) {
            verdict = "今晚已过"
            headline = "今天日落已过，明天再骑车出发吧"
            val tomorrowSunriseText = tomorrow?.sunrise?.takeUnless { it.isBlank() || it == "--:--" } ?: "--:--"
            tip = "今天已于 $sunsetText 日落，明天日出时间 $tomorrowSunriseText，建议在白天光线充足的时段骑摩托。"
        } else {
            verdict = "暂不建议"
            headline = "今天暂不建议骑摩托"
            tip = noWindowTip(data, today)
        }

        return RidingPlan(
            windows = windows,
            verdict = verdict,
            headline = headline,
            tip = tip,
            sunrise = sunriseText,
            sunset = sunsetText,
            daylight = daylight
        )
    }

    private fun reasonFor(c: Candidate): String {
        val parts = ArrayList<String>(5)
        c.temp?.let { parts.add("${it}°") }
        c.precipProb?.takeIf { it >= 20 }?.let { parts.add("降水${it}%") }
        c.precipMm?.takeIf { it >= 0.1 }?.let { parts.add("路面湿滑") }
        c.wind?.let { w ->
            parts.add(
                when {
                    w <= 12 -> "微风"
                    w <= 25 -> "风很轻"
                    w <= 35 -> "有风"
                    else -> "风偏大"
                }
            )
        }
        c.aqi?.let { a ->
            parts.add(
                when {
                    a <= 50 -> "空气优"
                    a <= 100 -> "空气良"
                    else -> "空气一般"
                }
            )
        }
        if (parts.isEmpty()) return "天气条件适宜"
        return parts.joinToString(" · ")
    }

    private fun noWindowTip(data: WeatherData, today: DailyItem?): String {
        val reasons = ArrayList<String>()
        val rainCodes = listOf(data.current.code) + data.hourly.take(24).map { it.code } +
            listOfNotNull(today?.codeDay, today?.codeNight)
        if (rainCodes.any {
                WeatherCodes.isRainy(it) || WeatherCodes.isSnowy(it) ||
                    WeatherCodes.isThunder(it) || WeatherCodes.isSevere(it)
            } || (today?.precipProb ?: 0) >= 40 ||
            data.hourly.take(24).any { (it.precipProb ?: 0) >= 40 || (it.precipMm ?: 0.0) >= 0.5 }
        ) {
            reasons.add("有降水")
        }
        if (rainCodes.any { it == 18 || WeatherCodes.isHazy(it) || WeatherCodes.isDusty(it) }) {
            reasons.add("有雾或能见度低")
        }
        val aqi = data.aqi?.aqi
        if (aqi != null && aqi > 150) reasons.add("空气质量不佳")
        if ((today?.high ?: -999) >= 35) reasons.add("午后气温过高")
        if ((today?.low ?: 999) <= 0) reasons.add("气温过低")
        val wind = today?.windSpeedDayKmh
        if (wind != null && wind > 35) reasons.add("风力较大")
        if (data.hourly.take(24).any { (it.precipMm ?: 0.0) >= 0.2 && (it.precipMm ?: 0.0) < 0.5 }) {
            reasons.add("路面可能湿滑")
        }
        if (reasons.isEmpty()) {
            return "今天剩余时段的天气条件一般，建议选择更稳定的时段，或改乘其他交通方式。"
        }
        return "${reasons.joinToString("、")}，今天剩余时段不适合骑摩托，建议改乘其他交通方式。"
    }

    private fun parseClock(label: String?): Int? {
        val text = label?.trim() ?: return null
        if (!text.contains(":")) return null
        val parts = text.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val m = parts.getOrNull(1)?.take(2)?.toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    private fun fmtClock(minutes: Int): String {
        val normalized = ((minutes % 1440) + 1440) % 1440
        return String.format(Locale.CHINA, "%02d:%02d", normalized / 60, normalized % 60)
    }
}