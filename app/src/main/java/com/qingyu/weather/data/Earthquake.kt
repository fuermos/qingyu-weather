package com.qingyu.weather.data

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class QuakeEvent(
    val id: String,
    val magnitude: Double,
    val place: String,
    val timeMillis: Long,
    val lat: Double,
    val lon: Double
)

data class QuakeHit(val event: QuakeEvent, val distanceKm: Double)

/**
 * 美国地质调查局 USGS 公开 Earthquake GeoJSON（2.5_day，覆盖全球 M2.5+）。
 * 这是「地震速报（信息参考）」，不是地震预警；数据可能有延迟，国内小震可能漏报。
 */
object EarthquakeApi {
    private const val FEED_URL =
        "https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/2.5_day.geojson"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun fetch(): List<QuakeEvent> {
        val req = Request.Builder()
            .url(FEED_URL)
            .header("Accept", "application/json")
            .header("User-Agent", "QingyuWeather/1.0 (https://github.com/fuermos/qingyu-weather)")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val text = resp.body?.string() ?: throw IOException("响应为空")
            return parse(text)
        }
    }

    fun parse(raw: String): List<QuakeEvent> {
        val result = ArrayList<QuakeEvent>()
        try {
            val root = JSONObject(raw)
            val features = root.optJSONArray("features") ?: return emptyList()
            for (i in 0 until features.length()) {
                val f = features.optJSONObject(i) ?: continue
                val id = f.optString("id")
                if (id.isBlank()) continue
                val props = f.optJSONObject("properties") ?: continue
                val type = props.optString("type", "earthquake")
                if (type.isNotBlank() && type != "earthquake") continue
                if (props.isNull("mag")) continue
                val mag = props.optDouble("mag", Double.NaN)
                if (mag.isNaN()) continue
                val geom = f.optJSONObject("geometry") ?: continue
                val coords = geom.optJSONArray("coordinates") ?: continue
                if (coords.length() < 2) continue
                val lon = coords.optDouble(0, Double.NaN)
                val lat = coords.optDouble(1, Double.NaN)
                if (lon.isNaN() || lat.isNaN()) continue
                result.add(
                    QuakeEvent(
                        id = id,
                        magnitude = mag,
                        place = props.optString("place", "未知地点").ifBlank { "未知地点" },
                        timeMillis = props.optLong("time", 0L),
                        lat = lat,
                        lon = lon
                    )
                )
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return result
    }

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    fun matching(
        events: List<QuakeEvent>,
        city: City,
        minMagnitude: Double,
        maxDistanceKm: Double
    ): List<QuakeHit> {
        return events.mapNotNull { e ->
            if (e.magnitude < minMagnitude) return@mapNotNull null
            val d = distanceKm(city.lat, city.lon, e.lat, e.lon)
            if (d > maxDistanceKm) null else QuakeHit(e, d)
        }.sortedByDescending { it.event.magnitude }
    }

    fun formatText(cityName: String, hit: QuakeHit): String {
        val mag = String.format(Locale.CHINA, "%.1f", hit.event.magnitude)
        val dist = hit.distanceKm.roundToInt()
        val time = try {
            Instant.ofEpochMilli(hit.event.timeMillis)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.CHINA))
        } catch (_: Exception) {
            ""
        }
        return "USGS 测定：${hit.event.place} 发生 M$mag 地震，距$cityName 约 $dist 公里" +
            (if (time.isNotBlank()) "（$time）" else "") +
            "。非官方地震预警，信息仅供参考。"
    }

    fun formatSpeech(cityName: String, hit: QuakeHit): String {
        val mag = String.format(Locale.CHINA, "%.1f", hit.event.magnitude)
        val dist = hit.distanceKm.roundToInt()
        return "地震速报，美国地质调查局测定，${hit.event.place}发生${mag}级地震，" +
            "距离${cityName}约 $dist 公里。信息仅供参考，请以官方发布为准。"
    }
}