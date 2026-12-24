package com.qingyu.weather.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 国内天气数据接入：小米天气（weatherapi.market.xiaomi.com）
 * 数据聚合自北京市气象局、彩云天气、中国环境监测总站（CNEMC）。
 * 接口参数与 Breezy Weather 的 China 数据源保持一致，仅用于个人学习与自用。
 */
object XiaomiWeatherApi {
    private const val BASE = "https://weatherapi.market.xiaomi.com/wtr-v3/"
    private const val APP_KEY = "weather20151024"
    private const val SIGN = "zUFJoAR2ZVrDy1vF3D07"
    private const val LOCALE = "zh_cn"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    suspend fun searchCity(query: String): List<City> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext emptyList()
        val url = BASE.toHttpUrl().newBuilder()
            .addPathSegments("location/city/search")
            .addQueryParameter("name", q)
            .addQueryParameter("locale", LOCALE)
            .build()
        val text = get(url.toString())
        val arr = try {
            JSONArray(text)
        } catch (_: Exception) {
            return@withContext emptyList()
        }
        val list = ArrayList<City>()
        val seen = HashSet<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            parseCity(o)?.let { if (seen.add(it.id)) list.add(it) }
        }
        list
    }

    suspend fun geoCity(lat: Double, lon: Double): City? = withContext(Dispatchers.IO) {
        val base = geoCityApi(lat, lon)
        // 小米 geo 接口若只返回地级市，用 Photon 的区县名再查小米城市库并按 locationKey 修正。
        val place = PhotonReverse.reverse(lat, lon) ?: return@withContext base
        val targetName = OpenMeteoWeatherApi.cleanCityName(place.name)
        if (targetName.isBlank()) return@withContext base
        val baseName = base?.name?.let { OpenMeteoWeatherApi.cleanCityName(it) }.orEmpty()
        if (baseName == targetName) return@withContext base
        val matched = try {
            searchCity(targetName).firstOrNull {
                OpenMeteoWeatherApi.cleanCityName(it.name) == targetName
            }
        } catch (_: Exception) {
            null
        }
        matched ?: base
    }

    private suspend fun geoCityApi(lat: Double, lon: Double): City? = withContext(Dispatchers.IO) {
        val url = BASE.toHttpUrl().newBuilder()
            .addPathSegments("location/city/geo")
            .addQueryParameter("latitude", lat.toString())
            .addQueryParameter("longitude", lon.toString())
            .addQueryParameter("locale", LOCALE)
            .build()
        val text = get(url.toString())
        try {
            if (text.trimStart().startsWith("[")) {
                val arr = JSONArray(text)
                for (i in 0 until arr.length()) {
                    parseCity(arr.optJSONObject(i) ?: continue)?.let { return@withContext it }
                }
                null
            } else {
                parseCity(JSONObject(text))
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchWeather(city: City): WeatherFetch = withContext(Dispatchers.IO) {
        // 从 Open-Meteo 添加的城市没有 weathercn locationKey，切回小米源时先按经纬度反查。
        val target = if (city.locationKey.startsWith("weathercn:")) {
            city
        } else {
            geoCity(city.lat, city.lon)?.copy(id = city.id, name = city.name) ?: city
        }
        val url = BASE.toHttpUrl().newBuilder()
            .addPathSegments("weather/all")
            .addQueryParameter("latitude", target.lat.toString())
            .addQueryParameter("longitude", target.lon.toString())
            .addQueryParameter("isLocated", "false")
            .addQueryParameter("locationKey", target.locationKey)
            .addQueryParameter("days", "15")
            .addQueryParameter("appKey", APP_KEY)
            .addQueryParameter("sign", SIGN)
            .addQueryParameter("isGlobal", "false")
            .addQueryParameter("locale", LOCALE)
            .build()
        val text = get(url.toString())
        val parsed = WeatherParser.parse(target, text)
            ?: throw IOException("天气接口返回异常")
        WeatherFetch(parsed, text)
    }

    private fun parseCity(o: JSONObject): City? {
        if (o.optInt("status", 1) != 0) return null
        val locationKey = o.optString("locationKey")
        if (!locationKey.startsWith("weathercn:")) return null
        val lat = o.optString("latitude").toDoubleOrNull() ?: return null
        val lon = o.optString("longitude").toDoubleOrNull() ?: return null
        val name = o.optString("name").ifBlank { "未知城市" }
        return City(
            id = locationKey,
            name = name,
            affiliation = o.optString("affiliation", ""),
            lat = lat,
            lon = lon,
            locationKey = locationKey
        )
    }

    private fun get(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "MiWeather/1.0 Android")
            .build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            return resp.body?.string() ?: throw IOException("响应为空")
        }
    }
}