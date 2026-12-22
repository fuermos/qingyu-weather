package com.qingyu.weather.tts

import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

class LiveEdgeTtsTest {

    @Ignore("手动联网验证：移除 @Ignore 后运行 LiveEdgeTtsTest")
    @Test
    fun liveSynthesize_returnsMp3() {
        val bytes = EdgeTtsClient.synthesizeBytes(
            "你好，这是晴屿天气的语音播报测试。",
            "zh-CN-XiaoxiaoNeural"
        )
        println("LIVE_EDGE_TTS_BYTES=${bytes.size} HEAD=${bytes.take(4).joinToString(",") { (it.toInt() and 0xFF).toString() }}")
        assertTrue("Edge TTS 返回音频过短：${bytes.size}", bytes.size > 4000)
    }
}