package com.qingyu.weather.tts

import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.format.DateTimeFormatter

/** 用微软 voices/list 的 HTTP Date 头校正本机时钟偏差；移植自 MIT 许可的 tts-edge-java。 */
object EdgeTtsClock {
    private const val VOICES_URL =
        "https://speech.platform.bing.com/consumer/speech/synthesize/readaloud/voices/list" +
            "?trustedclienttoken=6A5AA1D4EAFF4E9FB37E23D68491D6F4"

    @Volatile
    private var skewTicks: Long = 0L

    @Volatile
    private var synced: Boolean = false

    @Synchronized
    fun sync() {
        if (synced) return
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(VOICES_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3000
                readTimeout = 3000
            }
            conn.connect()
            val dateHeader = conn.getHeaderField("Date")
            if (dateHeader != null) {
                val serverTime = DateTimeFormatter.RFC_1123_DATE_TIME
                    .parse(dateHeader, Instant::from)
                    .toEpochMilli()
                val localTime = System.currentTimeMillis()
                skewTicks = (serverTime - localTime) * 10_000L
                synced = true
            }
        } catch (_: Exception) {
            // 离线时保持 0 偏差，后续合成失败会回退到系统 TTS
        } finally {
            conn?.disconnect()
        }
    }

    fun getAdjustedTicks(): Long {
        if (!synced) sync()
        val epoch1601 = Instant.parse("1601-01-01T00:00:00Z").toEpochMilli()
        val localTicks = (System.currentTimeMillis() - epoch1601) * 10_000L
        return localTicks + skewTicks
    }
}