package com.qingyu.weather.tts

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest

data class MiliModelPaths(
    val trunk: File,
    val yomi: File,
    val films: Map<String, File>
) {
    fun film(voiceId: String): File = films[MiliTtsModels.voice(voiceId).id]
        ?: throw IOException("缺少离线语音音色：$voiceId")
}

/**
 * 把随 APK 打包的 mili-tts 模型解压到 filesDir（仅首次或版本/校验不符时），
 * 解压时逐个核对 SHA-256；全部就绪后写入 .ready 标记。只在应用自己的私有目录内读写。
 */
object MiliTtsAssets {
    private val mutex = Mutex()

    @Volatile
    private var preparedMarker: String? = null

    suspend fun ensurePrepared(context: Context): MiliModelPaths = mutex.withLock {
        withContext(Dispatchers.IO) {
            ensurePreparedBlocking(context.applicationContext)
        }
    }

    internal fun rootDir(context: Context): File =
        File(File(context.filesDir, "mili_tts"), MiliTtsModels.VERSION_DIR)

    internal fun ensurePreparedBlocking(context: Context): MiliModelPaths {
        val app = context.applicationContext ?: context
        val root = rootDir(app)
        val expected = MiliTtsModels.expectedMarker()
        val marker = File(root, ".ready")
        val ready = preparedMarker == expected && isReady(root, marker, expected)
        if (!ready) {
            extractAll(app, root, marker, expected)
            preparedMarker = expected
        }
        val films = MiliTtsModels.voices.associate { voice ->
            voice.id to File(root, voice.film.name)
        }
        return MiliModelPaths(
            trunk = File(root, MiliTtsModels.trunk.name),
            yomi = File(root, MiliTtsModels.yomi.name),
            films = films
        )
    }

    private fun isReady(root: File, marker: File, expected: String): Boolean {
        if (!marker.isFile) return false
        val markerText = runCatching { marker.readText().trim() }.getOrNull()
        if (markerText != expected) return false
        return MiliTtsModels.allSpecs().all { spec ->
            val file = File(root, spec.name)
            file.isFile && file.length() == spec.size
        }
    }

    private fun extractAll(app: Context, root: File, marker: File, expected: String) {
        if (!root.isDirectory && !root.mkdirs()) {
            throw IOException("无法创建离线语音模型目录")
        }
        runCatching { if (marker.exists()) marker.delete() }
        val assets = app.assets
        for (spec in MiliTtsModels.allSpecs()) {
            val assetPath = "${MiliTtsModels.ASSET_DIR}/${spec.name}"
            val target = File(root, spec.name)
            val tmp = File(root, "${spec.name}.tmp")
            try {
                val digest = MessageDigest.getInstance("SHA-256")
                assets.open(assetPath).use { input ->
                    FileOutputStream(tmp).use { output ->
                        val buffer = ByteArray(128 * 1024)
                        var total = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            total += read
                        }
                        output.fd.sync()
                        if (total != spec.size) {
                            throw IOException("离线语音模型大小不符：${spec.name}")
                        }
                    }
                }
                val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                if (actualHash != spec.sha256) {
                    throw IOException("离线语音模型校验失败：${spec.name}")
                }
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
            } catch (e: IOException) {
                runCatching { if (tmp.exists()) tmp.delete() }
                throw e
            } catch (e: Exception) {
                runCatching { if (tmp.exists()) tmp.delete() }
                throw IOException("解压离线语音模型失败：${spec.name}", e)
            }
        }
        marker.writeText(expected)
    }
}
