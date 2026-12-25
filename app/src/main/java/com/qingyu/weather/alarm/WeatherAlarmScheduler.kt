package com.qingyu.weather.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.qingyu.weather.data.WeatherRepository
import java.util.Calendar

/**
 * 天气闹钟调度：使用 AlarmManager.setExactAndAllowWhileIdle（Android 12+ 需精确闹钟权限）；
 * 未授权时退化为 setAndAllowWhileIdle 近似调度，并在设置页提示用户授权。
 *
 * 不使用 setAlarmClock：部分系统/OEM 会把该类闹钟接入系统闹钟提醒或智能唤醒，
 * 可能出现提前几分钟触发；同时记录预约时间，供接收器识别提前触发后重新预约。
 */
object WeatherAlarmScheduler {
    const val ACTION_ALARM = "com.qingyu.weather.action.WEATHER_ALARM"
    const val ACTION_ALARM_PRE = "com.qingyu.weather.action.WEATHER_ALARM_PRE"
    const val REPEAT_DAILY = "daily"
    const val REPEAT_WEEKDAYS = "weekdays"
    const val REPEAT_WEEKEND = "weekend"

    private const val REQUEST_CODE = 9101
    private const val REQUEST_CODE_PRE = 9103
    /** 正式播报前提前刷新天气数据的时长。 */
    const val PRE_REFRESH_LEAD_MS = 60_000L
    /** 允许的极小系统时钟误差；早于设定时间超过该值视为提前触发。 */
    const val EARLY_TOLERANCE_MS = 10_000L
    /** 只把 6 小时内的早到当作“提前触发”，避免把跨午夜迟到的旧闹钟误判。 */
    const val EARLY_MAX_LEAD_MS = 6 * 60 * 60 * 1000L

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
        scheduleAt(context.applicationContext, repo, triggerAt)
    }

    /** 按明确的目标时间重新预约（用于接收器纠正提前触发）。 */
    fun rearmAt(context: Context, triggerAt: Long) {
        val app = context.applicationContext
        val repo = WeatherRepository(app)
        if (!repo.getAlarmEnabled()) {
            cancel(app)
            return
        }
        scheduleAt(app, repo, triggerAt)
    }

    private fun scheduleAt(app: Context, repo: WeatherRepository, triggerAt: Long) {
        val manager = app.getSystemService(AlarmManager::class.java) ?: return
        // 先取消旧的正式/提前刷新预约，避免旧时间点残留。
        val operation = alarmPendingIntent(app)
        val preOperation = preAlarmPendingIntent(app)
        manager.cancel(operation)
        manager.cancel(preOperation)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        // 提前 1 分钟刷新当前城市天气数据（已进入 1 分钟内才设置则跳过，到点直接用现有缓存播报）。
        val preAt = preAlarmTriggerMillis(triggerAt)
        if (preAt > System.currentTimeMillis() + 1_000L) {
            setAlarm(manager, canExact, preAt, preOperation)
        }
        if (setAlarm(manager, canExact, triggerAt, operation)) {
            repo.setAlarmScheduledAt(triggerAt)
        }
    }

    private fun setAlarm(manager: AlarmManager, canExact: Boolean, triggerAt: Long, operation: PendingIntent): Boolean {
        return try {
            if (canExact) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
            }
            true
        } catch (_: SecurityException) {
            runCatching {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
            }.isSuccess
        }
    }

    fun cancel(context: Context) {
        val app = context.applicationContext
        val manager = app.getSystemService(AlarmManager::class.java) ?: return
        manager.cancel(alarmPendingIntent(app))
        manager.cancel(preAlarmPendingIntent(app))
        WeatherRepository(app).setAlarmScheduledAt(0L)
    }

    /** 正式闹钟提前 1 分钟刷新数据的预约时间。 */
    fun preAlarmTriggerMillis(triggerAt: Long): Long = triggerAt - PRE_REFRESH_LEAD_MS

    /** 提前刷新广播是否仍对应即将到来的正式闹钟（容忍系统提前约 2 分钟触发，过早则重新预约）。 */
    fun isPreAlarmDue(nowMillis: Long, scheduledMainAt: Long): Boolean {
        val lead = scheduledMainAt - nowMillis
        return lead > 0L && lead <= PRE_REFRESH_LEAD_MS + 120_000L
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

    /** 今天设定的闹钟时间点（秒和毫秒归零），纯时间计算，便于单元测试。 */
    fun todayTargetMillis(hour: Int, minute: Int, nowMillis: Long): Long =
        Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    /**
     * 如果本次广播早于设定时间（系统/OEM 提前触发、旧预约残留或系统时间回调），
     * 返回应重新预约的目标时间；正常到点或迟到返回 null。
     */
    fun earlyRearmTarget(
        nowMillis: Long,
        todayTargetMillis: Long,
        scheduledAtMillis: Long,
        toleranceMs: Long = EARLY_TOLERANCE_MS
    ): Long? {
        val leadToday = todayTargetMillis - nowMillis
        if (leadToday > toleranceMs && leadToday <= EARLY_MAX_LEAD_MS) return todayTargetMillis
        if (scheduledAtMillis > nowMillis + toleranceMs) return scheduledAtMillis
        return null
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

    private fun preAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, WeatherAlarmReceiver::class.java).apply {
            action = ACTION_ALARM_PRE
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_PRE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}