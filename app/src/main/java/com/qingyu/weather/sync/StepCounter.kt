package com.qingyu.weather.sync

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** 读取手机系统计步传感器（TYPE_STEP_COUNTER）并换算为今日步数。 */
object StepCounter {
    data class StepReading(val steps: Long?, val error: String?)

    private const val PREFS = "step_store"

    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACTIVITY_RECOGNITION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasSensor(context: Context): Boolean {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return false
        return manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
    }

    suspend fun readTodaySteps(context: Context): StepReading = withContext(Dispatchers.IO) {
        if (!hasPermission(context)) return@withContext StepReading(null, "需要「身体活动」权限才能读取计步传感器")
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            ?: return@withContext StepReading(null, "无法访问计步传感器")
        val sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
            ?: return@withContext StepReading(null, "本机没有计步传感器，可改用支持推送的手表或第三方工具")

        var latest = -1f
        val latch = CountDownLatch(1)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val value = event?.values?.firstOrNull() ?: return
                latest = value
                latch.countDown()
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        val registered = try {
            manager.registerListener(
                listener,
                sensor,
                SensorManager.SENSOR_DELAY_NORMAL,
                Handler(Looper.getMainLooper())
            )
        } catch (_: Exception) {
            false
        }
        if (!registered) {
            return@withContext StepReading(null, "无法注册计步传感器，请检查身体活动权限")
        }
        try {
            latch.await(3500, TimeUnit.MILLISECONDS)
        } finally {
            try {
                manager.unregisterListener(listener)
            } catch (_: Exception) {
            }
        }
        if (latest < 0f) return@withContext StepReading(null, "未读取到计步数据（无计步传感器或系统未授权）")

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val todayDate = LocalDate.now()
        val today = todayDate.toString()
        val yesterday = todayDate.minusDays(1).toString()
        val total = latest.toLong()
        val lastTotal = prefs.getLong("last_total", -1L)
        val lastDate = prefs.getString("last_date", "") ?: ""
        var baseDate = prefs.getString("base_date", today) ?: today
        var baseTotal = prefs.getLong("base_total", total)
        // 计步传感器累计值在开机后归零。若手机是当天开机的，累计值全部属于今天。
        val bootedToday = isBootedToday(todayDate)
        if (lastTotal < 0L || total < lastTotal || baseDate.isBlank()) {
            // 首次读取或传感器归零（重启）：当天开机则从 0 起算，否则以当前累计值为今日起点。
            baseDate = today
            baseTotal = if (bootedToday) 0L else total
        } else if (baseDate != today) {
            // 跨日：上次读数仍有效则以上次累计值作为午夜起点（近似），否则当天开机从 0 起算。
            baseDate = today
            baseTotal = when {
                lastDate == yesterday && lastTotal <= total -> lastTotal
                bootedToday -> 0L
                else -> total
            }
        }
        val steps = (total - baseTotal).coerceAtLeast(0L)
        prefs.edit()
            .putLong("last_total", total)
            .putString("last_date", today)
            .putString("base_date", baseDate)
            .putLong("base_total", baseTotal)
            .apply()
        StepReading(steps, null)
    }

    /** 当前系统是否在本地日期 todayDate 的 00:00 之后开机。 */
    internal fun isBootedToday(todayDate: LocalDate): Boolean {
        val todayStart = todayDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val bootTime = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        return bootTime >= todayStart
    }
}