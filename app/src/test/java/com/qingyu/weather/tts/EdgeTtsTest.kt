package com.qingyu.weather.tts

import org.junit.Assert.assertEquals
import org.junit.Test

class EdgeTtsTest {

    @Test
    fun gecToken_matchesKnownVector() {
        // 2026-12-22T00:00:00Z 对应的 Windows FILETIME
        val fileTime = 134423712000000000L
        val expected = "080E38DA16812688-375679E381AC92285F993AB7A0D1CB2A1BA8665D5D4F39FC6767E1DA490ADF58"
        assertEquals(expected, EdgeGec.generateToken(fileTime))
    }

    @Test
    fun options_normalizeInvalidValues() {
        assertEquals("system", EdgeTtsOptions.normalizeEngine("unknown"))
        assertEquals("edge", EdgeTtsOptions.normalizeEngine("edge"))
        assertEquals("mili", EdgeTtsOptions.normalizeEngine("mili"))
        assertEquals("suqing", EdgeTtsOptions.normalizeMiliVoice("bad-voice"))
        assertEquals("luchuan", EdgeTtsOptions.normalizeMiliVoice("luchuan"))
        assertEquals("zh-CN-XiaoxiaoNeural", EdgeTtsOptions.normalizeVoice("bad-voice"))
        assertEquals("zh-CN-YunxiNeural", EdgeTtsOptions.normalizeVoice("zh-CN-YunxiNeural"))
    }
}