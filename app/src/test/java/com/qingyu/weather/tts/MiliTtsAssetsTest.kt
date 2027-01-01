package com.qingyu.weather.tts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class MiliTtsAssetsTest {

    @Test
    fun bundledModels_matchPinnedSizeAndSha256() {
        val root = listOf(
            File("src/main/assets/mili_tts"),
            File("app/src/main/assets/mili_tts")
        ).firstOrNull { it.isDirectory } ?: error("找不到 mili_tts assets 目录")

        for (spec in MiliTtsModels.allSpecs()) {
            val file = File(root, spec.name)
            assertTrue("缺少模型文件：${spec.name}", file.isFile)
            assertEquals("模型大小不符：${spec.name}", spec.size, file.length())
            val digest = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
            assertEquals(
                "模型 SHA-256 不符：${spec.name}",
                spec.sha256,
                digest.joinToString("") { "%02x".format(it) }
            )
        }
    }

    @Test
    fun voices_useThreeNamedTimbreAdapters() {
        assertEquals(listOf("suqing", "linxi", "luchuan"), MiliTtsModels.voices.map { it.id })
        assertEquals("苏晴 · 女声", MiliTtsModels.voice("suqing").label)
        assertEquals("林溪 · 女声", MiliTtsModels.voice("linxi").label)
        assertEquals("陆川 · 男声", MiliTtsModels.voice("luchuan").label)
    }
}
