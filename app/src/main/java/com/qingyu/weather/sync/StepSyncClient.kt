package com.qingyu.weather.sync

import android.content.Context
import com.qingyu.weather.data.WeatherRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** 把手机今日步数 POST 到桌面组件的局域网计步接口。 */
object StepSyncClient {
    data class SyncResult(val success: Boolean, val message: String, val steps: Long = 0)

    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .build()

    fun normalizeHost(raw: String): String? {
        var text = (raw ?: "").trim()
        if (text.isEmpty()) return null
        text = text.removePrefix("https://").removePrefix("http://")
        text = text.substringBefore('/').trim()
        if (text.isEmpty() || text.any { it.isWhitespace() }) return null
        return if (text.contains(':')) text else "$text:8765"
    }

    fun endpoint(raw: String): String? {
        val host = normalizeHost(raw) ?: return null
        return "http://$host/steps"
    }

    suspend fun pushTodaySteps(context: Context): SyncResult = withContext(Dispatchers.IO) {
        val repo = WeatherRepository(context)
        if (!repo.getStepSyncEnabled()) {
            return@withContext finish(repo, SyncResult(false, "未开启桌面计步同步"))
        }
        val endpoint = endpoint(repo.getStepSyncHost())
            ?: return@withContext finish(repo, SyncResult(false, "请先填写桌面地址，例如 192.168.0.14:8765"))
        if (!StepCounter.hasPermission(context)) {
            return@withContext finish(repo, SyncResult(false, "需要「身体活动」权限才能读取计步传感器"))
        }
        if (!StepCounter.hasSensor(context)) {
            return@withContext finish(repo, SyncResult(false, "本机没有计步传感器，可改用支持推送的手表或第三方工具"))
        }
        val reading = StepCounter.readTodaySteps(context)
        val steps = reading.steps
            ?: return@withContext finish(repo, SyncResult(false, reading.error ?: "未读取到计步数据"))
        val body = JSONObject()
            .put("steps", steps)
            .put("date", LocalDate.now().toString())
            .put("source", "phone")
            .toString()
            .toRequestBody(JSON)
        try {
            client.newCall(Request.Builder().url(endpoint).post(body).build()).execute().use { response ->
                if (response.isSuccessful) {
                    finish(repo, SyncResult(true, "已同步今日 $steps 步到桌面", steps))
                } else {
                    finish(repo, SyncResult(false, "桌面接收失败（HTTP ${response.code}），请确认电脑端组件已启动"))
                }
            }
        } catch (e: Exception) {
            finish(repo, SyncResult(false, "连接桌面失败，请检查同一 Wi-Fi 与地址：${e.message ?: "网络错误"}"))
        }
    }

    /** 天气后台刷新时顺带同步步数；未开启/无权限/无传感器时静默跳过。 */
    suspend fun pushIfConfigured(context: Context) {
        try {
            val repo = WeatherRepository(context)
            if (!repo.getStepSyncEnabled()) return
            if (repo.getStepSyncHost().isBlank()) return
            if (!StepCounter.hasPermission(context) || !StepCounter.hasSensor(context)) return
            pushTodaySteps(context)
        } catch (_: Exception) {
        }
    }

    private fun finish(repo: WeatherRepository, result: SyncResult): SyncResult {
        repo.setStepSyncStatus(result.message)
        return result
    }
}