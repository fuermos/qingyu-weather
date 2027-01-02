package com.qingyu.weather.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.qingyu.weather.MainActivity
import com.qingyu.weather.R
import com.qingyu.weather.data.AlertItem
import com.qingyu.weather.data.AlertPolicy
import com.qingyu.weather.data.EarthquakeApi
import com.qingyu.weather.data.ExtremeWeatherAdvisor
import com.qingyu.weather.data.MinutelyData
import com.qingyu.weather.data.QuakeHit
import com.qingyu.weather.data.RainReminderAdvisor
import com.qingyu.weather.data.RainReminderCooldown
import com.qingyu.weather.data.WeatherChangeAdvisor
import com.qingyu.weather.data.WeatherChangeReminder
import com.qingyu.weather.data.WeatherData
import com.qingyu.weather.data.WeatherRepository
import com.qingyu.weather.data.WeatherSource
import com.qingyu.weather.i18n.I18n
import com.qingyu.weather.tts.TtsPlayer
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * 通知体系：
 * - 气象预警（按最低等级 + 类型过滤；Open-Meteo 源用数值兜底并标注参考）
 * - 降雨/降雪提醒（小米源分钟级；Open-Meteo 源按可调降水概率阈值，22:00–08:00 静音）
 * - 天气突变提醒（未来 3 小时温差/降水概率跃升，22:00–08:00 静音）
 * - 天气闹钟（静音通知 + 语音播报）
 * - 地震速报（信息参考，非官方预警，默认关闭）
 */
object NotificationHelper {
    private const val CHANNEL_ALERTS = "weather_alerts"
    private const val CHANNEL_RAIN = "weather_rain"
    private const val CHANNEL_CHANGE = "weather_change"
    private const val CHANNEL_ALARM = "weather_alarm"
    private const val CHANNEL_EARTHQUAKE = "weather_earthquake"

    private const val STATE_PREFS = "notify_state"
    private const val KEY_ALERTS = "notified_alerts"
    private const val KEY_RAIN_AT_PREFIX = "last_rain_at_"
    private const val KEY_RAIN_DESC_PREFIX = "last_rain_desc_"
    private const val KEY_CHANGE_AT_PREFIX = "last_change_at_"
    private const val KEY_CHANGE_KEY_PREFIX = "last_change_key_"

    private const val SETTINGS_PREFS = "app_settings"
    private const val KEY_PERM_ASKED = "notify_perm_asked"

    private const val EXTRA_CITY_ID = "com.qingyu.weather.extra.CITY_ID"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val alertChannel = NotificationChannel(
            CHANNEL_ALERTS,
            I18n.tr("气象预警"),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = I18n.tr("暴雨、暴雪、道路结冰、大风等气象预警；等级与类型可在设置中筛选")
        }
        val rainChannel = NotificationChannel(
            CHANNEL_RAIN,
            I18n.tr("降雨降雪提醒"),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = I18n.tr("即将降雨或降雪时提醒；Open-Meteo 源按未来 3 小时降水概率（22:00–08:00 静音）")
        }
        val changeChannel = NotificationChannel(
            CHANNEL_CHANGE,
            I18n.tr("天气突变提醒"),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = I18n.tr("未来 3 小时气温骤变或降水概率跃升时提醒（22:00–08:00 静音）")
        }
        val alarmChannel = NotificationChannel(
            CHANNEL_ALARM,
            I18n.tr("天气闹钟"),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = I18n.tr("天气闹钟播报时的静音通知，语音由系统 TTS、内置精修或 Edge TTS 播放")
            setSound(null, null)
            enableVibration(true)
        }
        val eqChannel = NotificationChannel(
            CHANNEL_EARTHQUAKE,
            I18n.tr("地震速报（信息参考）"),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = I18n.tr("USGS 公开地震目录速报；非官方地震预警，仅供参考")
        }
        manager.createNotificationChannel(alertChannel)
        manager.createNotificationChannel(rainChannel)
        manager.createNotificationChannel(changeChannel)
        manager.createNotificationChannel(alarmChannel)
        manager.createNotificationChannel(eqChannel)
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
        val anyEnabled = repo.getNotifyAlertsEnabled() || repo.getNotifyRainEnabled() ||
            repo.getNotifyChangeEnabled() || repo.getAlarmEnabled() || repo.getEarthquakeEnabled()
        if (!anyEnabled) return false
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

    /** 每次天气刷新成功后调用：新预警、降雨/降雪、天气突变通知与语音；同时撤下不再命中的旧通知。 */
    fun notifyIfNeeded(context: Context, data: WeatherData) {
        val repo = WeatherRepository(context)
        val alertsEnabled = repo.getNotifyAlertsEnabled()
        val rainEnabled = repo.getNotifyRainEnabled()
        val changeEnabled = repo.getNotifyChangeEnabled()
        if (!hasPermission(context)) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        // 先撤下用户已关闭类别的旧通知（覆盖所有城市），全部关闭时即可直接返回。
        clearDisabledChannels(manager, alertsEnabled, rainEnabled, changeEnabled)
        if (!alertsEnabled && !rainEnabled && !changeEnabled) return

        try {
            ensureChannels(context)
        } catch (_: Exception) {
            return
        }

        val state = context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)
        val cityId = data.city.id

        // 1) 气象预警（官方预警优先；Open-Meteo 无预警时用数值兜底）
        if (alertsEnabled) {
            val sourceAlerts = when {
                data.alerts.isNotEmpty() -> data.alerts
                data.source == WeatherSource.OPEN_METEO -> ExtremeWeatherAdvisor.find(data)
                else -> emptyList()
            }
            val filtered = AlertPolicy.filter(
                sourceAlerts,
                repo.getAlertMinLevel(),
                repo.getAlertTypes()
            )
            // 当前仍然有效的预警（按等级/类型筛选后）保留通知，其余本城市旧预警通知撤下。
            val validAlertIds = filtered.map { alertId(alertKey(cityId, it)) }.toSet()
            cancelCityAlerts(manager, cityId, data.city.name, validAlertIds)

            val notifiedAlerts = state.getStringSet(KEY_ALERTS, emptySet())
                ?.toMutableSet() ?: mutableSetOf()
            val newAlerts = filtered.filter { alertKey(cityId, it) !in notifiedAlerts }
            if (newAlerts.isNotEmpty()) {
                newAlerts.forEach { alert ->
                    val key = alertKey(cityId, alert)
                    val id = alertId(key)
                    try {
                        manager.notify(id, buildAlertNotification(context, data, alert))
                    } catch (_: Exception) {
                    }
                    notifiedAlerts.add(key)
                }
                val pruned = notifiedAlerts.toList().takeLast(80).toSet()
                state.edit().putStringSet(KEY_ALERTS, pruned).apply()
                if (repo.getVoiceAlertsEnabled()) {
                    val speech = "${data.city.name}气象提醒，" +
                        newAlerts.joinToString("；") { AlertPolicy.alertText(it) } +
                        "。请注意防范。"
                    TtsPlayer.speakAlert(context, speech)
                }
            }
        }

        // 2) 短临降雨/降雪（小米源）或逐小时降水概率提醒（Open-Meteo 默认源）
        if (rainEnabled) {
            val minutely = data.minutely
            var rainActive = false
            if (minutely != null) {
                if (shouldNotifyRain(minutely)) {
                    rainActive = true
                    val desc = minutely.description.ifBlank { minutely.shortDescription }
                    notifyRainWithCooldown(context, manager, state, data, desc, desc)
                }
            } else {
                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                if (hour in 8..21) {
                    val reminder = RainReminderAdvisor.findUpcoming(data, repo.getRainProbThreshold())
                    if (reminder != null) {
                        rainActive = true
                        notifyRainWithCooldown(
                            context, manager, state, data, reminder.text, reminder.key
                        )
                    }
                }
            }
            if (!rainActive) {
                cancelCityChannel(
                    manager,
                    CHANNEL_RAIN,
                    cityId,
                    NotificationIds.legacyRain(cityId)
                )
            }
        }

        // 3) 一天中天气突变（未来 3 小时气温骤变 / 降水概率跃升）
        if (changeEnabled) {
            var changeActive = false
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            if (hour in 8..21) {
                val reminder = WeatherChangeAdvisor.findUpcoming(
                    data,
                    repo.getChangeTempThreshold(),
                    repo.getChangePrecipThreshold()
                )
                if (reminder != null) {
                    changeActive = true
                    notifyChangeWithCooldown(context, manager, state, data, reminder)
                }
            }
            if (!changeActive) {
                cancelCityChannel(
                    manager,
                    CHANNEL_CHANGE,
                    cityId,
                    NotificationIds.legacyChange(cityId)
                )
            }
        }
    }

    /** 撤下当前已关闭提醒类别（预警 / 降雨降雪 / 天气突变）的通知；不影响闹钟与地震速报。 */
    fun clearDisabled(context: Context) {
        if (!hasPermission(context)) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val repo = WeatherRepository(context)
        clearDisabledChannels(
            manager,
            repo.getNotifyAlertsEnabled(),
            repo.getNotifyRainEnabled(),
            repo.getNotifyChangeEnabled()
        )
    }

    private fun clearDisabledChannels(
        manager: NotificationManager,
        alertsEnabled: Boolean,
        rainEnabled: Boolean,
        changeEnabled: Boolean
    ) {
        if (alertsEnabled && rainEnabled && changeEnabled) return
        val active = try {
            manager.activeNotifications
        } catch (_: Exception) {
            null
        } ?: return
        for (sbn in active) {
            val channel = sbn.notification.channelId ?: continue
            val disabled = (channel == CHANNEL_ALERTS && !alertsEnabled) ||
                (channel == CHANNEL_RAIN && !rainEnabled) ||
                (channel == CHANNEL_CHANGE && !changeEnabled)
            if (disabled) {
                try {
                    manager.cancel(sbn.id)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun cancelCityChannel(
        manager: NotificationManager,
        channelId: String,
        cityId: String,
        legacyId: Int,
        keepId: Int? = null
    ) {
        val active = try {
            manager.activeNotifications
        } catch (_: Exception) {
            null
        } ?: return
        for (sbn in active) {
            val notification = sbn.notification
            if (notification.channelId != channelId) continue
            val extraCity = notification.extras?.getString(EXTRA_CITY_ID)
            // 新版本通知带城市 extra；旧版本通知没有 extra，则按旧的固定 ID 匹配。
            val match = if (extraCity != null) extraCity == cityId else sbn.id == legacyId
            if (match && sbn.id != keepId) {
                try {
                    manager.cancel(sbn.id)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun cancelCityAlerts(
        manager: NotificationManager,
        cityId: String,
        cityName: String,
        validIds: Set<Int>
    ) {
        val active = try {
            manager.activeNotifications
        } catch (_: Exception) {
            null
        } ?: return
        val legacyPrefix = "⚠️ $cityName "
        for (sbn in active) {
            val notification = sbn.notification
            if (notification.channelId != CHANNEL_ALERTS) continue
            val extras = notification.extras
            val extraCity = extras?.getString(EXTRA_CITY_ID)
            val belongs = if (extraCity != null) {
                extraCity == cityId
            } else {
                // v1.9.0 及更早的预警通知没有城市 extra，标题固定以「⚠️ 城市名 」开头。
                val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                title.startsWith(legacyPrefix)
            }
            if (belongs && sbn.id !in validIds) {
                try {
                    manager.cancel(sbn.id)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun alertId(key: String): Int = AlertNotificationKey.notificationId(key)

    private fun rainId(cityId: String): Int = NotificationIds.rain(cityId)

    private fun changeId(cityId: String): Int = NotificationIds.change(cityId)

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
            val id = rainId(data.city.id)
            manager.notify(id, buildRainNotification(context, data, desc))
            // 升级后清掉同城市旧版或无城市 extra 的遗留通知，只保留新 ID 的这条。
            cancelCityChannel(manager, CHANNEL_RAIN, data.city.id, NotificationIds.legacyRain(data.city.id), id)
            state.edit()
                .putLong(atKey, now)
                .putString(descKey, eventKey)
                .apply()
        } catch (_: Exception) {
        }
    }

    private fun notifyChangeWithCooldown(
        context: Context,
        manager: NotificationManager,
        state: android.content.SharedPreferences,
        data: WeatherData,
        reminder: WeatherChangeReminder
    ) {
        val now = System.currentTimeMillis()
        val atKey = "$KEY_CHANGE_AT_PREFIX${data.city.id}"
        val keyKey = "$KEY_CHANGE_KEY_PREFIX${data.city.id}"
        val lastAt = state.getLong(atKey, 0L)
        val lastKey = state.getString(keyKey, null)
        if (!RainReminderCooldown.canNotify(now, lastAt, lastKey, reminder.key)) return
        try {
            val id = changeId(data.city.id)
            manager.notify(id, buildChangeNotification(context, data, reminder.text))
            // 升级后清掉同城市旧版或无城市 extra 的遗留通知，只保留新 ID 的这条。
            cancelCityChannel(manager, CHANNEL_CHANGE, data.city.id, NotificationIds.legacyChange(data.city.id), id)
            state.edit()
                .putLong(atKey, now)
                .putString(keyKey, reminder.key)
                .apply()
        } catch (_: Exception) {
        }
    }

    /** 地震速报：语音（如开启）+ 通知（如有通知权限）。 */
    fun notifyEarthquake(context: Context, repo: WeatherRepository, cityName: String, cityId: String, hit: QuakeHit) {
        if (repo.getVoiceAlertsEnabled()) {
            TtsPlayer.speakAlert(context, EarthquakeApi.formatSpeech(cityName, hit))
        }
        if (!hasPermission(context)) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        try {
            ensureChannels(context)
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val id = NotificationIds.quake(hit.event.id)
            manager.notify(id, buildEarthquakeNotification(context, cityName, cityId, hit))
        } catch (_: Exception) {
        }
    }

    /** 天气闹钟弹出静音高优先级通知；语音由调用方播放。 */
    fun notifyWeatherAlarm(context: Context, data: WeatherData?, text: String) {
        if (!hasPermission(context)) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        try {
            ensureChannels(context)
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.notify(NotificationIds.ALARM_ID, buildWeatherAlarmNotification(context, data, text))
            cancelOtherAlarmNotifications(manager)
        } catch (_: Exception) {
        }
    }

    private fun cancelOtherAlarmNotifications(manager: NotificationManager) {
        val active = try {
            manager.activeNotifications
        } catch (_: Exception) {
            null
        } ?: return
        for (sbn in active) {
            if (sbn.notification.channelId != CHANNEL_ALARM) continue
            if (sbn.id == NotificationIds.ALARM_ID) continue
            try {
                manager.cancel(sbn.id)
            } catch (_: Exception) {
            }
        }
    }

    private fun alertKey(cityId: String, alert: AlertItem): String =
        AlertNotificationKey.key(cityId, alert)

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
            if (cityId.isNotBlank()) putExtra(MainActivity.EXTRA_CITY_ID, cityId)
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
    ): Notification {
        val numeric = alert.title.contains("数值参考")
        val title = buildString {
            append("⚠️ ")
            append(data.city.name)
            append(" ")
            append(alert.title)
            if (!numeric && alert.level.isNotBlank() && !alert.title.contains("预警")) {
                append("（${alert.level}预警）")
            }
        }
        val detail = alert.detail.ifBlank { "请关注当地气象台发布的最新预警信息，注意出行安全。" }
        val requestCode = NotificationIds.alertRequest(alertKey(data.city.id, alert))
        return NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_weather)
            .setContentTitle(I18n.tr(title))
            .setContentText(I18n.tr(detail))
            .setStyle(NotificationCompat.BigTextStyle().bigText(I18n.tr(detail)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(contentIntent(context, data.city.id, requestCode))
            .addExtras(Bundle().apply { putString(EXTRA_CITY_ID, data.city.id) })
            .build()
    }

    private fun buildRainNotification(
        context: Context,
        data: WeatherData,
        desc: String
    ): Notification {
        val isSnow = desc.contains("雪") && !desc.contains("雨")
        val title = if (isSnow) "❄️ ${data.city.name} 降雪提醒" else "☔ ${data.city.name} 降雨提醒"
        return NotificationCompat.Builder(context, CHANNEL_RAIN)
            .setSmallIcon(R.drawable.ic_stat_weather)
            .setContentTitle(I18n.tr(title))
            .setContentText(I18n.tr(desc))
            .setStyle(NotificationCompat.BigTextStyle().bigText(I18n.tr(desc)))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(
                contentIntent(
                    context,
                    data.city.id,
                    NotificationIds.rainRequest(data.city.id)
                )
            )
            .addExtras(Bundle().apply { putString(EXTRA_CITY_ID, data.city.id) })
            .build()
    }

    private fun buildChangeNotification(
        context: Context,
        data: WeatherData,
        desc: String
    ): Notification {
        return NotificationCompat.Builder(context, CHANNEL_CHANGE)
            .setSmallIcon(R.drawable.ic_stat_weather)
            .setContentTitle(I18n.tr("🌡️ ${data.city.name} 天气突变提醒"))
            .setContentText(I18n.tr(desc))
            .setStyle(NotificationCompat.BigTextStyle().bigText(I18n.tr(desc)))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(
                contentIntent(
                    context,
                    data.city.id,
                    NotificationIds.changeRequest(data.city.id)
                )
            )
            .addExtras(Bundle().apply { putString(EXTRA_CITY_ID, data.city.id) })
            .build()
    }

    private fun buildEarthquakeNotification(
        context: Context,
        cityName: String,
        cityId: String,
        hit: QuakeHit
    ): Notification {
        val desc = EarthquakeApi.formatText(cityName, hit)
        val dist = hit.distanceKm.roundToInt()
        val mag = String.format(java.util.Locale.CHINA, "%.1f", hit.event.magnitude)
        return NotificationCompat.Builder(context, CHANNEL_EARTHQUAKE)
            .setSmallIcon(R.drawable.ic_stat_weather)
            .setContentTitle(I18n.tr("🌐 地震速报（信息参考）· M$mag · 距${cityName}约 ${dist}km"))
            .setContentText(I18n.tr(desc))
            .setStyle(NotificationCompat.BigTextStyle().bigText(I18n.tr(desc)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(
                contentIntent(context, cityId, NotificationIds.quakeRequest(hit.event.id))
            )
            .build()
    }

    private fun buildWeatherAlarmNotification(
        context: Context,
        data: WeatherData?,
        text: String
    ): Notification {
        val cityId = data?.city?.id.orEmpty()
        val cityName = data?.city?.name ?: "晴屿天气"
        return NotificationCompat.Builder(context, CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_stat_weather)
            .setContentTitle(I18n.tr("⏰ 天气闹钟 · $cityName"))
            .setContentText(I18n.tr(text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(I18n.tr(text)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(contentIntent(context, cityId, NotificationIds.ALARM_REQUEST))
            .build()
    }
}