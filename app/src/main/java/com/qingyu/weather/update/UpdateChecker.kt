package com.qingyu.weather.update

import android.content.Context
import com.qingyu.weather.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val version: String,
    val notes: String,
    val apkUrl: String?,
    val pageUrl: String
)

/**
 * 通过 GitHub Releases 检查与下载新版本，用于应用内一键升级。
 * 仓库：https://github.com/fuermos/qingyu-weather
 */
object UpdateChecker {
    const val GITHUB_OWNER = "fuermos"
    const val GITHUB_REPO = "qingyu-weather"
    const val REPO_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO"
    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

    private val apiClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    /** 返回比当前版本更新的版本信息；已是最新或仓库尚无 Release 时返回 null。 */
    suspend fun checkLatest(): UpdateInfo? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(LATEST_RELEASE_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "QingyuWeather/${BuildConfig.VERSION_NAME}")
            .build()
        apiClient.newCall(request).execute().use { resp ->
            if (resp.code == 404) return@withContext null
            if (!resp.isSuccessful) throw IOException("GitHub 返回 HTTP ${resp.code}")
            val body = resp.body?.string() ?: return@withContext null
            val json = JSONObject(body)
            val tag = json.optString("tag_name").trim().removePrefix("v").removePrefix("V")
            if (tag.isBlank()) return@withContext null
            if (!isNewerVersion(tag, BuildConfig.VERSION_NAME)) return@withContext null

            val htmlUrl = json.optString(
                "html_url",
                "$REPO_URL/releases/latest"
            )
            var apkUrl: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    val url = asset.optString("browser_download_url")
                    if (name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) {
                        if (name.contains(tag, ignoreCase = true) || apkUrl == null) {
                            apkUrl = url
                        }
                    }
                }
            }
            UpdateInfo(
                version = tag,
                notes = json.optString("body", ""),
                apkUrl = apkUrl,
                pageUrl = htmlUrl
            )
        }
    }

    suspend fun downloadApk(
        context: Context,
        info: UpdateInfo,
        onProgress: (Int) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val url = info.apkUrl ?: throw IOException("该版本未上传 APK 安装包")
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeVersion = info.version.replace(Regex("[^0-9A-Za-z._-]"), "_")
        val target = File(dir, "qingyu-weather-$safeVersion.apk")
        val part = File(dir, "qingyu-weather-$safeVersion.apk.part")
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "QingyuWeather/${BuildConfig.VERSION_NAME}")
            .build()
        downloadClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("下载失败 HTTP ${resp.code}")
            val body = resp.body ?: throw IOException("下载响应为空")
            val total = body.contentLength()
            body.byteStream().use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var done = 0L
                    var lastPct = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        if (total > 0) {
                            val pct = ((done * 100) / total).toInt().coerceIn(0, 100)
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                }
            }
        }
        if (!part.exists() || part.length() <= 0L) throw IOException("安装包写入失败")
        if (target.exists()) target.delete()
        if (!part.renameTo(target)) {
            part.copyTo(target, overwrite = true)
            part.delete()
        }
        onProgress(100)
        target
    }

    fun isNewerVersion(latest: String, current: String): Boolean {
        val a = parseVersion(latest)
        val b = parseVersion(current)
        val size = maxOf(a.size, b.size)
        for (i in 0 until size) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun parseVersion(version: String): List<Int> {
        val cleaned = version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        return cleaned.split('.').mapNotNull { it.toIntOrNull() }
    }
}