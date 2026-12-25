package com.qingyu.weather.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ReversePlace(
    val name: String,
    val affiliation: String,
    /** 镇/街道副标题，仅作补充展示，不替代县区主名。 */
    val detail: String = ""
)

/**
 * 基于 Photon（OpenStreetMap）的坐标反查，用于把 GPS/网络坐标解析到县级市、县或区。
 * 系统 Geocoder 在部分国产系统上只返回地级市（例如把宁乡市解析成长沙市），
 * 而 Photon 的 city/county/district 字段能覆盖到宁乡市、长沙县、芙蓉区等区县层级。
 */
object PhotonReverse {
    private const val REVERSE_URL = "https://photon.komoot.io/reverse"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    suspend fun reverse(lat: Double, lon: Double): ReversePlace? = withContext(Dispatchers.IO) {
        val url = REVERSE_URL.toHttpUrl().newBuilder()
            .addQueryParameter("lat", lat.toString())
            .addQueryParameter("lon", lon.toString())
            .addQueryParameter("limit", "10")
            .build()
        val text = try {
            get(url.toString())
        } catch (_: Exception) {
            return@withContext null
        }
        parse(text)
    }

    internal fun parse(raw: String): ReversePlace? {
        val features = try {
            JSONObject(raw).optJSONArray("features")
        } catch (_: Exception) {
            null
        } ?: return null

        for (i in 0 until features.length()) {
            val props = features.optJSONObject(i)?.optJSONObject("properties") ?: continue
            val chosen = pickName(
                city = props.optString("city").trim(),
                county = props.optString("county").trim(),
                district = props.optString("district").trim()
            ) ?: continue
            val state = props.optString("state").trim()
            val country = props.optString("country").trim()
            val candidates = listOf(
                props.optString("county").trim(),
                props.optString("city").trim(),
                props.optString("district").trim()
            )
            // 县级单位（如 正定县）的上级是地级市；市本身不再挂区作为上级。
            val parent = when {
                chosen.endsWith("市") -> ""
                chosen.endsWith("区") || chosen.endsWith("县") || chosen.endsWith("旗") ->
                    candidates.firstOrNull {
                        it.isNotBlank() && it != chosen && it.endsWith("市") && !isStreetLevel(it)
                    }.orEmpty()
                else -> ""
            }
            val affiliation = listOf(parent, state, country)
                .filter { it.isNotBlank() && it != chosen }
                .distinct()
                .joinToString(" · ")
            val detail = listOf(
                props.optString("locality"),
                props.optString("suburb"),
                props.optString("town"),
                props.optString("village"),
                props.optString("district"),
                props.optString("name")
            ).map { it.trim() }
                .firstOrNull { it.isNotBlank() && it != chosen && isStreetLevel(it) }
                .orEmpty()
            return ReversePlace(chosen, affiliation, detail)
        }
        return null
    }

    /**
     * 从 Photon 的 city/county/district 中选最合适的展示名：
     * 县/旗 > 县级市/地级市 > 区 > 普通城市名；街道/镇/乡不参与展示名。
     * 市优先于区：长沙市区的字段可能是 city=芙蓉区、county=长沙市，此时展示“长沙市”更符合天气城市习惯；
     * 宁乡市、浏阳市、长沙县等县级单位仍会命中 市 / 县 规则。
     */
    internal fun pickName(city: String, county: String, district: String): String? {
        val all = listOf(city, county, district).filter { it.isNotBlank() && !isStreetLevel(it) }
        if (all.isEmpty()) return null
        all.firstOrNull { it.endsWith("县") || it.endsWith("旗") }?.let { return it }
        listOf(county, city, district).firstOrNull { it.endsWith("市") && !isStreetLevel(it) }?.let { return it }
        all.firstOrNull { it.endsWith("区") }?.let { return it }
        return city.ifBlank { county }.ifBlank { all.first() }
    }

    internal fun isStreetLevel(name: String): Boolean =
        name.endsWith("街道") || name.endsWith("镇") || name.endsWith("乡") || name.endsWith("苏木")

    private fun get(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "QingyuWeather/1.0 (https://github.com/fuermos/qingyu-weather)")
            .build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            return resp.body?.string() ?: throw IOException("响应为空")
        }
    }
}