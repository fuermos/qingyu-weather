package com.qingyu.weather.data

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale

data class WalkingWindow(
    val dayLabel: String,
    val start: String,
    val end: String,
    val reason: String
)

data class WalkingPlan(
    val windows: List<WalkingWindow>,
    val verdict: String,
    val headline: String,
    val tip: String,
    val sunrise: String,
    val sunset: String,
    val daylight: String
)

/**
 * 本地计算「散步建议时间」：结合逐小时天气、气温、风力、空气质量与日出日落，
 * 优先推荐早晨和傍晚光线柔和、气温舒适的时段。
 */
object WalkingAdvisor {

    private data class Candidate(
        val absMin: Int,
        val dayOffset: Int,
        val minutes: Int,
        val sunset: Int,
        val score: Int,
        val temp: Int?,
        val wind: Double?,
        val aqi: Int?,
        val precipProb: Int?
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

    fun compute(data: WeatherData, now: LocalDateTime? = null): WalkingPlan {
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

        // 只考察未来 24 小时里位于日出后、日落前的白天时段。
        var dayOffset = 0
        var prevMinutes = -1
        var seenClock = false
        val candidates = ArrayList<Candidate>()
        for (item in data.hourly.take(24)) {
            val mins = parseClock(item.timeLabel) ?: continue
            if (!seenClock) {
                // 逐小时数据的第一条对应当前小时（Open-Meteo 的 time 是整点，可能早于当前分钟）；
                // 只有跨过 00:00 才进入下一天，不能因整点早于当前分钟就误判为明天。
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
            if (mins < sunrise || mins + 30 > sunset) continue

            val code = item.code
            val temp = item.temp
            val wind = item.windSpeedKmh
            val aqi = item.aqi ?: data.aqi?.aqi
            val precipProb = item.precipProb
            if (WeatherCodes.isRainy(code) || WeatherCodes.isSnowy(code) ||
                WeatherCodes.isSevere(code) || WeatherCodes.isThunder(code) ||
                WeatherCodes.isDusty(code) || WeatherCodes.isHazy(code)
            ) continue
            if (precipProb != null && precipProb >= 60) continue
            if (aqi != null && aqi > 150) continue
            if (temp != null && (temp >= 36 || temp <= -5)) continue
            if (wind != null && wind > 50) continue

            var score = 60
            if (temp != null) {
                score += when (temp) {
                    in 15..26 -> 26
                    in 10..29 -> 12
                    in 5..32 -> 0
                    else -> -18
                }
            }
            if (wind != null) {
                score += when {
                    wind <= 20 -> 8
                    wind <= 35 -> 2
                    else -> -14
                }
            }
            if (aqi != null) {
                score += when {
                    aqi <= 50 -> 10
                    aqi <= 100 -> 4
                    else -> -18
                }
            }
            if (precipProb != null && precipProb >= 35) score -= 12
            val hour = mins / 60
            val midday = hour in 11..15
            val sunny = code == 0 || code == 1
            if (midday && sunny) score -= 10
            if (temp != null && temp >= 30 && hour in 11..16) score -= 16
            // 日出后两小时与日落前两小时光线柔和、气温通常更舒服，优先推荐。
            val nearSunrise = mins <= sunrise + 120
            val nearSunset = mins >= sunset - 150
            if (nearSunrise || nearSunset) score += 6
            if (score < 60) continue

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
                    precipProb = precipProb
                )
            )
        }

        // 生成 1 小时与 2 小时候选时段，按评分从高到低贪心挑选最多 2 段互不重叠的时段。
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
                            score = (a.score + b.score) / 2 + 4,
                            candidate = b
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
            // 与已选时段至少间隔 1 小时以上，避免出现两段首尾相接的“假两段”推荐。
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
            WalkingWindow(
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
            verdict = "适合散步"
            headline = when {
                !hasToday && hasTomorrow -> "今天日落已过，推荐明天出门走走"
                hasToday && hasTomorrow -> "推荐 ${windows.size} 段散步好时光"
                windows.size == 1 -> "推荐 ${windows.first().start}–${windows.first().end} 散步"
                else -> "今天有 ${windows.size} 段散步好时光"
            }
            tip = if (hasToday) {
                "已避开降水、高降水概率、大风、空气较差和正午暴晒时段；日落前 1 小时光线柔和，适合散步与拍照。"
            } else {
                "今天白天时段已经结束；明天日出后与日落前气温更舒适，适合出门走走。"
            }
        } else if (afterSunset) {
            verdict = "今晚已过"
            headline = "今天日落已过，明天再出门走走吧"
            val tomorrowSunriseText = tomorrow?.sunrise?.takeUnless { it.isBlank() || it == "--:--" } ?: "--:--"
            tip = "今天已于 $sunsetText 日落，明天日出时间 $tomorrowSunriseText，建议在白天合适时段散步。"
        } else {
            verdict = "暂不建议"
            headline = "今天暂不建议户外散步"
            tip = noWindowTip(data, today)
        }

        return WalkingPlan(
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
        val parts = ArrayList<String>(4)
        c.temp?.let { parts.add("${it}°") }
        c.precipProb?.takeIf { it >= 30 }?.let { parts.add("降水${it}%") }
        c.wind?.let { w ->
            parts.add(
                when {
                    w <= 12 -> "微风"
                    w <= 25 -> "风很轻"
                    w <= 38 -> "有风"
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
            } || (today?.precipProb ?: 0) >= 50 ||
            data.hourly.take(24).any { (it.precipProb ?: 0) >= 60 }
        ) {
            reasons.add("有降水")
        }
        val aqi = data.aqi?.aqi
        if (aqi != null && aqi > 150) reasons.add("空气质量不佳")
        if ((today?.high ?: -999) >= 35) reasons.add("午后气温过高")
        if ((today?.low ?: 999) <= -5) reasons.add("气温过低")
        val wind = today?.windSpeedDayKmh
        if (wind != null && wind > 39) reasons.add("风力较大")
        if (reasons.isEmpty()) {
            return "今天剩余时段的天气条件一般，建议选择更稳定的时段，或改为室内活动。"
        }
        return "${reasons.joinToString("、")}，今天剩余时段不太适合户外散步，建议改为室内活动。"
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