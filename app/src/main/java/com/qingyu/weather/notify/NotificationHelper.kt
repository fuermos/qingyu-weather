package com.qingyu.weather.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.qingyu.weather.MainActivity
import com.qingyu.weather.R
import com.qingyu.weather.data.AlertItem
import com.qingyu.weather.data.MinutelyData
import com.qingyu.weather.data.RainReminderAdvisor
import com.qingyu.weather.data.RainReminderCooldown
import com.qingyu.weather.data.WeatherData
import com.qingyu.weather.data.WeatherRepository
import java.util.Calendar

/**
 * 气象预警与降雨/降雪通知。
 * 通知内容来自本次刷新的天气数据；相同预警不会重复提醒。
 * 降雨提醒：小米源使用分钟级降水描述；Open-Meteo 源使用未来 3 小时降水概率（≥60%），
 * 设备本地时间 22:00–08:00 不推送概率型提醒。冷却状态按城市隔离：
 * 同一城市同一事件 3 小时内不重复，不同事件最短间隔 30 分钟。
 */
object NotificationHelper {
    private const val CHANNEL_ALERTS = "weather_alerts"
    private const val CHANNEL_RAIN = "weather_rain"

    private const val STATE_PREFS = "notify_state"
    private const val KEY_ALERTS = "notified_alerts"
    private const val KEY_RAIN_AT_PREFIX = "last_rain_at_"
    private const val KEY_RAIN_DESC_PREFIX = "last_rain_desc_"

    private const val SETTINGS_PREFS = "app_settings"
    private const val KEY_PERM_ASKED = "notify_perm_asked"

    private const val ALERT_ID_BASE = 1000
    private const val RAIN_ID_BASE = 3000
    private const val RAIN_REQUEST_BASE = 7000

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val alertChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "气象预警",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "暴雨、暴雪、道路结冰、大风等气象预警"
        }
        val rainChannel = NotificationChannel(
            CHANNEL_RAIN,
            "降雨降雪提醒",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "即将降雨或降雪时提醒；Open-Meteo 源按未来 3 小时降水概率（22:00–08:00 静音）"
        }
        manager.createNotificationChannel(alertChannel)
        manager.createNotificationChannel(rainChannel)
    }

    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun shouldAskPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val repo = WeatherRepository(context)
        if (!repo.getNotifyAlertsEnabled() && !repo.getNotifyRainEnabled()) return false
        if (hasPermission(context)) return false
        return !context.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_PERM_ASKED, false)
    }

    fun markPermissionAsked(context: Context) {
        context.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PERM_ASKED, true)
            .apply()
    }

    /** 每次天气刷新成功后调用：有新预警或即将降雨时发通知，并做去重。 */
    fun notifyIfNeeded(context: Context, data: WeatherData) {
        val repo = WeatherRepository(context)
        val alertsEnabled = repo.getNotifyAlertsEnabled()
        val rainEnabled = repo.getNotifyRainEnabled()
        if (!alertsEnabled && !rainEnabled) return
        if (!hasPermission(context)) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return

        try {
            ensureChannels(context)
        } catch (_: Exception) {
            return
        }

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val state = context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)

        // 气象预警
        if (alertsEnabled) {
            val notifiedAlerts = state.getStringSet(KEY_ALERTS, emptySet())
                ?.toMutableSet() ?: mutableSetOf()
            val newAlerts = data.alerts.filter { alertKey(it) !in notifiedAlerts }
            if (newAlerts.isNotEmpty()) {
                newAlerts.forEach { alert ->
                    val id = ALERT_ID_BASE + (alertKey(alert).hashCode() and 0x3FF)
                    try {
                        manager.notify(id, buildAlertNotification(context, data, alert))
                    } catch (_: Exception) {
                    }
                    notifiedAlerts.add(alertKey(alert))
                }
                val pruned = notifiedAlerts.toList().takeLast(80).toSet()
                state.edit().putStringSet(KEY_ALERTS, pruned).apply()
            }
        }

        // 短临降雨 / 降雪（小米源）或逐小时降水概率提醒（Open-Meteo 默认源）
        if (rainEnabled) {
            val minutely = data.minutely
            if (minutely != null) {
                if (shouldNotifyRain(minutely)) {
                    val desc = minutely.description.ifBlank { minutely.shortDescription }
                    notifyRainWithCooldown(context, manager, state, data, desc, desc)
                }
            } else {
                // 夜间 22:00–08:00 不推送概率型降雨提醒，避免打扰休息；气象预警仍正常推送。
                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                if (hour in 8..21) {
                    val reminder = RainReminderAdvisor.findUpcoming(data)
                    if (reminder != null) {
                        notifyRainWithCooldown(
                            context, manager, state, data, reminder.text, reminder.key
                        )
                    }
                }
            }
        }
    }

    private fun notifyRainWithCooldown(
        context: Context,
        manager: NotificationManager,
        state: android.content.SharedPreferences,
        data: WeatherData,
        desc: String,
        eventKey: String
    ) {
        val now = System.currentTimeMillis()
        val atKey = "$KEY_RAIN_AT_PREFIX${data.city.id}"
        val descKey = "$KEY_RAIN_DESC_PREFIX${data.city.id}"
        val lastAt = state.getLong(atKey, 0L)
        val lastKey = state.getString(descKey, null)
        if (!RainReminderCooldown.canNotify(now, lastAt, lastKey, eventKey)) return
        try {
            val rainId = RAIN_ID_BASE + (data.city.id.hashCode() and 0x3FF)
            manager.notify(rainId, buildRainNotification(context, data, desc))
            state.edit()
                .putLong(atKey, now)
                .putString(descKey, eventKey)
                .apply()
        } catch (_: Exception) {
        }
    }

    private fun alertKey(alert: AlertItem): String =
        "${alert.title}|${alert.level}|${alert.pubTime}"

    private fun shouldNotifyRain(m: MinutelyData): Boolean {
        val desc = m.description.ifBlank { m.shortDescription }.trim()
        if (desc.isEmpty()) return false
        if (desc.contains("不会") || desc.contains("没有") || desc.contains("无需") || desc.contains("无降水")) {
            return false
        }
        val mentionsRainOrSnow = desc.contains("雨") || desc.contains("雪")
        if (!mentionsRainOrSnow) return false
        val saysSoon = desc.contains("开始") || desc.contains("即将") || desc.contains("转")
        val peakSoon = m.values.drop(2).take(90).maxOrNull() ?: 0.0
        return saysSoon || peakSoon >= 0.1
    }

    private fun contentIntent(context: Context, cityId: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_CITY_ID, cityId)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildAlertNotification(
        context: Context,
        data: WeatherData,
        alert: AlertItem
    ): android.app.Notification {
        val title = buildString {
            append("⚠️ ")
            append(data.city.name)
            append(" ")
            append(alert.title)
            if (alert.level.isNotBlank()) append("（${alert.level}预警）")
        }
        val detail = alert.detail.ifBlank { "请关注当地气象台发布的最新预警信息，注意出行安全。" }
        val requestCode = 5000 + (alertKey(alert).hashCode() and 0x3FF)
        return NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_weather)
            .setContentTitle(title)
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(contentIntent(context, data.city.id, requestCode))
            .build()
    }

    private fun buildRainNotification(
        context: Context,
        data: WeatherData,
        desc: String
    ): android.app.Notification {
        val isSnow = desc.contains("雪") && !desc.contains("雨")
        val title = if (isSnow) "❄️ ${data.city.name} 降雪提醒" else "☔ ${data.city.name} 降雨提醒"
        return NotificationCompat.Builder(context, CHANNEL_RAIN)
            .setSmallIcon(R.drawable.ic_stat_weather)
            .setContentTitle(title)
            .setContentText(desc)
            .setStyle(NotificationCompat.BigTextStyle().bigText(desc))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(
                contentIntent(
                    context,
                    data.city.id,
                    RAIN_REQUEST_BASE + (data.city.id.hashCode() and 0x3FF)
                )
            )
            .build()
    }
}