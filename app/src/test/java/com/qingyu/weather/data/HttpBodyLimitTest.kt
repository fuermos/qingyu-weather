package com.qingyu.weather.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class HttpBodyLimitTest {
    @Test
    fun readUtf8_acceptsBodyWithinLimit() {
        val bytes = "{\"ok\":\"你好\"}".toByteArray(Charsets.UTF_8)
        val text = HttpBodyLimit.readUtf8(ByteArrayInputStream(bytes), bytes.size.toLong())
        assertEquals("{\"ok\":\"你好\"}", text)
    }

    @Test
    fun readUtf8_rejectsBodyBeyondLimit() {
        val bytes = "1234567890".toByteArray(Charsets.UTF_8)
        val error = assertThrows(IOException::class.java) {
            HttpBodyLimit.readUtf8(ByteArrayInputStream(bytes), 9)
        }
        assertTrue(error.message.orEmpty().contains("上限"))
    }

    @Test
    fun readUtf8_responseRejectsOversizedContentLengthBeforeReading() {
        val response = Response.Builder()
            .request(Request.Builder().url("https://example.com/data.json").build())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body("123456".toResponseBody("application/json".toMediaType()))
            .build()
        val error = assertThrows(IOException::class.java) {
            HttpBodyLimit.readUtf8(response, maxBytes = 5)
        }
        assertTrue(error.message.orEmpty().contains("上限"))
    }

    @Test
    fun readUtf8_responseReadsNormalBody() {
        val response = Response.Builder()
            .request(Request.Builder().url("https://example.com/data.json").build())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body("{\"ok\":true}".toResponseBody("application/json".toMediaType()))
            .build()
        assertEquals("{\"ok\":true}", HttpBodyLimit.readUtf8(response, maxBytes = 64))
    }
}
