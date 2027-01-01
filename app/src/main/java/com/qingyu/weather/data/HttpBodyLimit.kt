package com.qingyu.weather.data

import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/**
 * 联网响应的统一读取入口：限制单次响应体大小，避免异常大响应一次性读入内存。
 * 正常天气、空气质量、城市搜索与更新检查 JSON 均远小于该上限。
 */
object HttpBodyLimit {
    const val DEFAULT_MAX_BYTES: Long = 4L * 1024 * 1024

    fun readUtf8(
        response: Response,
        maxBytes: Long = DEFAULT_MAX_BYTES,
        emptyMessage: String = "响应为空"
    ): String {
        val body = response.body ?: throw IOException(emptyMessage)
        val contentLength = body.contentLength()
        if (contentLength > maxBytes) throw IOException("响应超过大小上限")
        return readUtf8(body.byteStream(), maxBytes)
    }

    internal fun readUtf8(input: InputStream, maxBytes: Long): String {
        val buffer = ByteArray(8 * 1024)
        val output = ByteArrayOutputStream()
        var total = 0L
        input.use { stream ->
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                if (read == 0) continue
                total += read
                if (total > maxBytes) throw IOException("响应超过大小上限")
                output.write(buffer, 0, read)
            }
        }
        return output.toString(Charsets.UTF_8.name())
    }
}
