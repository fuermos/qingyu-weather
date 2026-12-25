package com.qingyu.weather.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import com.qingyu.weather.data.WeatherRepository
import com.qingyu.weather.notify.NotificationHelper
import com.qingyu.weather.tts.TtsPlayer
import com.qingyu.weather.tts.WeatherBroadcastText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 天气闹钟触发：
 * - 提前 1 分钟（ACTION_ALARM_PRE）刷新当前城市并写入缓存，不播报；
 * - 到点（ACTION_ALARM）立即用缓存数据播报并弹静音闹钟通知，不在播报前等待网络，保证准时。
 */
class WeatherAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        if (action != WeatherAlarmScheduler.ACTION_ALARM && action != WeatherAlarmScheduler.ACTION_ALARM_PRE) return
        val app = context.applicationContext
        val repo = WeatherRepository(app)
        if (!repo.getAlarmEnabled()) {
            WeatherAlarmScheduler.sync(app)
            return
        }
        val now = System.currentTimeMillis()
        if (action == WeatherAlarmScheduler.ACTION_ALARM_PRE) {
            handlePreRefresh(app, repo, now)
            return
        }
        val today = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.DAY_OF_WEEK)
        if (!WeatherAlarmScheduler.repeatMatches(repo.getAlarmRepeat(), today)) {
            WeatherAlarmScheduler.sync(app)
            return
        }
        // 系统/OEM 提前触发、旧时间点残留或系统时钟回调时不播报，重新预约到设定时间。
        val todayTarget = WeatherAlarmScheduler.todayTargetMillis(
            repo.getAlarmHour(),
            repo.getAlarmMinute(),
            now
        )
        val rearmTarget = WeatherAlarmScheduler.earlyRearmTarget(
            now,
            todayTarget,
            repo.getAlarmScheduledAt()
        )
        if (rearmTarget != null) {
            WeatherAlarmScheduler.rearmAt(app, rearmTarget)
            return
        }
        // 立即预约下一次（同时预约下一次提前 1 分钟刷新），避免播报失败影响后续闹钟。
        WeatherAlarmScheduler.sync(app, leadMs = 60_000L)

        val pending = goAsync()
        val mainHandler = Handler(Looper.getMainLooper())
        val finished = AtomicBoolean(false)
        val wakeLock = (app.getSystemService(Context.POWER_SERVICE) as? PowerManager)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "qingyu:weather_alarm")
            ?.apply { acquire(30_000L) }
        val done = {
            if (finished.compareAndSet(false, true)) {
                runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
                pending.finish()
            }
        }
        mainHandler.postDelayed(done, 30_000L)

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            // 不在到点后刷新等待网络：直接使用提前 1 分钟刷新好的缓存，迟到或刷新失败也立即用旧数据播报。
            val city = repo.getActiveCity()
            val data = city?.let { repo.getCachedWeather(it) }
            val text = data?.let {
                WeatherBroadcastText.build(it, System.currentTimeMillis(), repo.getRainProbThreshold())
            } ?: "早上好，暂时没有最新的天气数据，请打开晴屿天气查看。"
            NotificationHelper.notifyWeatherAlarm(app, data, text)
            withContext(Dispatchers.Main) {
                TtsPlayer.speak(app, text, asAlarm = true) {
                    mainHandler.post(done)
                }
            }
        }
    }

    /** 提前 1 分钟仅刷新当前城市天气到缓存，不做通知与语音播报。 */
    private fun handlePreRefresh(app: Context, repo: WeatherRepository, now: Long) {
        val scheduledAt = repo.getAlarmScheduledAt()
        val targetDay = Calendar.getInstance().apply { timeInMillis = scheduledAt }.get(Calendar.DAY_OF_WEEK)
        if (scheduledAt <= 0L ||
            !WeatherAlarmScheduler.isPreAlarmDue(now, scheduledAt) ||
            !WeatherAlarmScheduler.repeatMatches(repo.getAlarmRepeat(), targetDay)
        ) {
            // 过早触发或旧预约残留：重新预约到正确的“提前 1 分钟”和正式时间。
            WeatherAlarmScheduler.sync(app)
            return
        }
        val pending = goAsync()
        val mainHandler = Handler(Looper.getMainLooper())
        val finished = AtomicBoolean(false)
        val wakeLock = (app.getSystemService(Context.POWER_SERVICE) as? PowerManager)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "qingyu:weather_alarm_pre")
            ?.apply { acquire(30_000L) }
        val done = {
            if (finished.compareAndSet(false, true)) {
                runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
                pending.finish()
            }
        }
        mainHandler.postDelayed(done, 30_000L)

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val city = repo.getActiveCity()
                if (city != null) {
                    withTimeoutOrNull(15_000L) {
                        runCatching { repo.refreshWeather(city) }
                    }
                }
            } finally {
                mainHandler.post(done)
            }
        }
    }
}