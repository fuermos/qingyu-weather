package com.qingyu.weather.tts

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * 内置 mili-tts 离线合成：每次调用在 native 内加载共享双语 trunk + 选中音色 + 多音字模型，
 * 合成完立即释放；结果写入 cacheDir/tts 缓存。Rust 引擎单次只处理一句，Mutex 串行化避免并发峰值内存翻倍。
 */
object MiliTtsEngine {
    private val mutex = Mutex()

    suspend fun synthesize(context: Context, text: String, voiceId: String): File {
        val app = context.applicationContext
        val voice = MiliTtsModels.voice(voiceId)
        val clean = text.trim().take(800)
        if (clean.isEmpty()) throw IOException("播报文本为空")
        val dir = File(app.cacheDir, "tts").apply { mkdirs() }
        val file = File(dir, "mili_${voice.id}_${sha256Hex("${voice.id}|$clean")}.wav")
        if (file.isFile && file.length() > 44L) return file

        return mutex.withLock {
            if (file.isFile && file.length() > 44L) return@withLock file
            withContext(Dispatchers.IO) {
                val paths = MiliTtsAssets.ensurePrepared(app)
                val bytes = MiliTtsNative.nativeSynthesize(
                    paths.trunk.absolutePath,
                    paths.film(voice.id).absolutePath,
                    paths.yomi.absolutePath,
                    clean
                ) ?: throw IOException("离线语音未返回音频")
                if (bytes.size <= 44) throw IOException("离线语音音频为空")
                val tmp = File(dir, "${file.name}.${System.nanoTime()}.tmp")
                try {
                    tmp.writeBytes(bytes)
                    if (!tmp.renameTo(file)) {
                        tmp.copyTo(file, overwrite = true)
                        tmp.delete()
                    }
                } finally {
                    runCatching { if (tmp.exists()) tmp.delete() }
                }
                file
            }
        }
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
