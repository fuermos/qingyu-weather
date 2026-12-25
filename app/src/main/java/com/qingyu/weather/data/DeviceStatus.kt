package com.qingyu.weather.data

import android.app.ActivityManager
import android.content.Context
import android.os.Environment
import android.os.StatFs
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 本机运行状态快照：只在界面刷新/桌面组件刷新时读取一次，不常驻、不联网、不申请权限。
 * 手机端只保留内存与存储两项，避免在小组件里过度展示；桌面端扩展面板再展示 CPU 与磁盘总量。
 */
data class DeviceStatus(
    val memUsedMb: Long,
    val memTotalMb: Long,
    val storageFreeGb: Double,
    val storageTotalGb: Double,
    val cpuCores: Int
) {
    val memPercent: Int
        get() = if (memTotalMb <= 0L) 0
        else ((memUsedMb * 100.0 / memTotalMb).roundToInt()).coerceIn(0, 100)

    val memUsedGb: Double get() = memUsedMb / 1024.0
    val memTotalGb: Double get() = memTotalMb / 1024.0

    fun widgetLine(): String =
        "📱 内存 $memPercent% · 存储可用 ${formatGb(storageFreeGb)}"

    fun appMemoryValue(): String = "$memPercent%"
    fun appMemoryDetail(): String =
        "${formatGb(memUsedGb)} / ${formatGb(memTotalGb)}"

    fun appStorageValue(): String = formatGb(storageFreeGb)
    fun appStorageDetail(): String = "共 ${formatGb(storageTotalGb)}"

    companion object {
        fun formatGb(value: Double): String {
            if (!value.isFinite() || value <= 0.0) return "0G"
            return if (value >= 10.0) "${value.roundToInt()}G"
            else String.format(Locale.CHINA, "%.1fG", value)
        }

        fun sample(context: Context): DeviceStatus {
            val appContext = context.applicationContext
            var totalMb = 0L
            var availMb = 0L
            try {
                val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                if (am != null) {
                    val info = ActivityManager.MemoryInfo()
                    am.getMemoryInfo(info)
                    totalMb = info.totalMem / (1024L * 1024L)
                    availMb = info.availMem / (1024L * 1024L)
                }
            } catch (_: Exception) {
            }
            val usedMb = (totalMb - availMb).coerceAtLeast(0L)

            var freeGb = 0.0
            var totalGb = 0.0
            try {
                val stat = StatFs(Environment.getDataDirectory().absolutePath)
                freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
                totalGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)
            } catch (_: Exception) {
            }
            return DeviceStatus(
                memUsedMb = usedMb,
                memTotalMb = totalMb,
                storageFreeGb = freeGb,
                storageTotalGb = totalGb,
                cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
            )
        }
    }
}