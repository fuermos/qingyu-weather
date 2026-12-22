package com.qingyu.weather.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.qingyu.weather.MainActivity
import com.qingyu.weather.data.WeatherRepository
import java.util.Calendar

/**
 * 天气闹钟调度：使用 AlarmManager.setAlarmClock（Android 12+ 需精确闹钟权限）；
 * 未授权时退化为 setAndAllowWhileIdle 近似调度，并在设置页提示用户授权。
 */
object WeatherAlarmScheduler {
    const val ACTION_ALARM = "com.qingyu.weather.action.WEATHER_ALARM"
    const val REPEAT_DAILY = "daily"
    const val REPEAT_WEEKDAYS = "weekdays"
    const val REPEAT_WEEKEND = "weekend"

    private const val REQUEST_CODE = 9101
    private const val SHOW_REQUEST_CODE = 9102

    fun sync(context: Context, leadMs: Long = 1000L) {
        val app = context.applicationContext
        val repo = WeatherRepository(app)
        if (repo.getAlarmEnabled()) scheduleNext(app, repo, leadMs) else cancel(app)
    }

    fun scheduleNext(
        context: Context,
        repo: WeatherRepository = WeatherRepository(context),
        leadMs: Long = 1000L
    ) {
        val triggerAt = nextTriggerMillis(
            repo.getAlarmHour(),
            repo.getAlarmMinute(),
            repo.getAlarmRepeat(),
            System.currentTimeMillis(),
            leadMs
        )
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val operation = alarmPendingIntent(context)
        val showIntent = PendingIntent.getActivity(
            context,
            SHOW_REQUEST_CODE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        try {
            if (canExact) {
                manager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showIntent), operation)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
            }
        } catch (_: SecurityException) {
            runCatching {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
            }
        }
    }

    fun cancel(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        manager.cancel(alarmPendingIntent(context))
    }

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val manager = context.getSystemService(AlarmManager::class.java) ?: return false
        return manager.canScheduleExactAlarms()
    }

    fun repeatMatches(repeat: String, dayOfWeek: Int): Boolean = when (repeat) {
        REPEAT_WEEKDAYS -> dayOfWeek in Calendar.MONDAY..Calendar.FRIDAY
        REPEAT_WEEKEND -> dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY
        else -> true
    }

    /** 计算下一次触发时间；纯时间计算，便于单元测试。 */
    fun nextTriggerMillis(
        hour: Int,
        minute: Int,
        repeat: String,
        nowMillis: Long,
        leadMs: Long = 1000L
    ): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMillis + leadMs) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        var guard = 0
        while (!repeatMatches(repeat, cal.get(Calendar.DAY_OF_WEEK)) && guard < 8) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
            guard++
        }
        return cal.timeInMillis
    }

    private fun alarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, WeatherAlarmReceiver::class.java).apply {
            action = ACTION_ALARM
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}