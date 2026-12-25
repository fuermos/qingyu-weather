package com.qingyu.weather.tts

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Edge TTS 在线音色客户端（非官方接口，可能限流/变更；失败由调用方回退到系统 TTS）。
 * 协议与 Sec-MS-GEC v2 计算参考 MIT 许可的 tts-edge-java。
 */
object EdgeTtsClient {
    private const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
    private const val CHROMIUM_FULL_VERSION = "143.0.3650.75"
    private const val SEC_MS_GEC_VERSION = "2-$CHROMIUM_FULL_VERSION"
    private const val OUTPUT_FORMAT = "audio-24khz-48kbitrate-mono-mp3"

    private val wsClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }

    fun synthesize(context: Context, text: String, voice: String): File {
        val normalizedText = text.trim().take(800)
        if (normalizedText.isEmpty()) throw IOException("播报文本为空")
        val dir = File(context.cacheDir, "tts").apply { mkdirs() }
        val key = sha256Hex("$voice|$normalizedText")
        val file = File(dir, "$key.mp3")
        if (file.exists() && file.length() > 1024L) return file
        val bytes = synthesizeBytes(normalizedText, voice)
        if (bytes.size <= 1024) throw IOException("音频数据为空")
        val tmp = File(dir, "$key.${System.nanoTime()}.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
        return file
    }

    /** 纯 JVM 可调用的合成入口，便于单元测试与本地验证。 */
    fun synthesizeBytes(text: String, voice: String): ByteArray {
        val cleanText = sanitize(text)
        val cleanVoice = voice.takeIf { v -> EdgeTtsOptions.isKnownVoice(v) }
            ?: EdgeTtsOptions.DEFAULT_VOICE
        val gec = EdgeGec.generateToken(EdgeTtsClock.getAdjustedTicks())
        val connectionId = UUID.randomUUID().toString().replace("-", "")
        val url = "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1" +
            "?TrustedClientToken=$TRUSTED_CLIENT_TOKEN" +
            "&ConnectionId=$connectionId" +
            "&Sec-MS-GEC=$gec" +
            "&Sec-MS-GEC-Version=$SEC_MS_GEC_VERSION"

        val requestId = UUID.randomUUID().toString().replace("-", "")
        val timestamp = DateTimeFormatter
            .ofPattern("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", Locale.US)
            .withZone(ZoneOffset.UTC)
            .format(Instant.now())
        val muid = UUID.randomUUID().toString().replace("-", "").uppercase(Locale.US)

        val request = Request.Builder()
            .url(url)
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
                    "Chrome/$CHROMIUM_FULL_VERSION Safari/537.36 Edg/$CHROMIUM_FULL_VERSION"
            )
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
            .header("Cookie", "muid=$muid;")
            .build()

        val audio = ByteArrayOutputStream()
        val error = AtomicReference<String?>(null)
        val finished = AtomicBoolean(false)
        val latch = CountDownLatch(1)

        val config = """
            {"context":{"synthesis":{"audio":{"metadataoptions":{"sentenceBoundaryEnabled":"false","wordBoundaryEnabled":"false"},"outputFormat":"$OUTPUT_FORMAT"}}}}
        """.trimIndent().replace("\n", "")

        val ssmlLang = if (cleanVoice.startsWith("en-")) "en-US" else "zh-CN"
        val ssml = "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='$ssmlLang'>" +
            "<voice name='$cleanVoice'><prosody pitch='+0Hz' rate='+0%' volume='+0%'>" +
            escapeXml(cleanText) + "</prosody></voice></speak>"

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(
                    "X-Timestamp:$timestamp\r\n" +
                        "Content-Type:application/json; charset=utf-8\r\n" +
                        "Path:speech.config\r\n\r\n" +
                        config + "\r\n"
                )
                webSocket.send(
                    "X-Timestamp:$timestamp\r\n" +
                        "Content-Type:application/ssml+xml\r\n" +
                        "X-RequestId:$requestId\r\n" +
                        "Path:ssml\r\n\r\n" +
                        ssml
                )
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text.contains("Path:turn.end")) {
                    if (finished.compareAndSet(false, true)) {
                        webSocket.close(1000, "done")
                        latch.countDown()
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                try {
                    if (bytes.size < 2) return
                    val headerLen = ((bytes[0].toInt() and 0xFF) shl 8) or (bytes[1].toInt() and 0xFF)
                    if (headerLen < 0 || 2 + headerLen > bytes.size) return
                    val header = bytes.substring(2, 2 + headerLen).utf8()
                    if (header.contains("Path:audio")) {
                        val data = bytes.substring(2 + headerLen)
                        audio.write(data.toByteArray())
                    }
                } catch (e: Exception) {
                    error.compareAndSet(null, e.message ?: "音频解析失败")
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!finished.get()) {
                    error.compareAndSet(null, "连接提前关闭：$code $reason")
                    latch.countDown()
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!finished.get()) {
                    val status = response?.let { " HTTP ${it.code}" } ?: ""
                    error.compareAndSet(null, "${t.message ?: "WebSocket 失败"}$status")
                    latch.countDown()
                }
            }
        }

        val webSocket = wsClient.newWebSocket(request, listener)
        try {
            if (!latch.await(20, TimeUnit.SECONDS)) {
                webSocket.cancel()
                throw IOException("Edge TTS 超时")
            }
        } catch (e: InterruptedException) {
            webSocket.cancel()
            Thread.currentThread().interrupt()
            throw IOException("Edge TTS 被中断", e)
        }
        val err = error.get()
        val data = audio.toByteArray()
        if (data.isEmpty()) throw IOException(err ?: "Edge TTS 未返回音频")
        return data
    }

    private fun sanitize(input: String): String {
        val trimmed = input.trim().take(800)
        val sb = StringBuilder(trimmed.length)
        for (ch in trimmed) {
            if (ch == '\n' || ch == '\r' || ch == '\t' || ch.code >= 0x20) sb.append(ch)
        }
        return sb.toString().ifBlank { "你好" }
    }

    private fun escapeXml(s: String): String = buildString(s.length + 16) {
        for (ch in s) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    private fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}