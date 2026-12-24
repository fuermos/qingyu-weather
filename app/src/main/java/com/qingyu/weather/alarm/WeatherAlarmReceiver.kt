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

/** 天气闹钟触发：先刷新当前城市（最多等 12 秒），再播报并弹一条静音闹钟通知。 */
class WeatherAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != WeatherAlarmScheduler.ACTION_ALARM) return
        val app = context.applicationContext
        val repo = WeatherRepository(app)
        if (!repo.getAlarmEnabled()) {
            WeatherAlarmScheduler.sync(app)
            return
        }
        val today = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        if (!WeatherAlarmScheduler.repeatMatches(repo.getAlarmRepeat(), today)) {
            WeatherAlarmScheduler.sync(app)
            return
        }
        // 系统/OEM 提前触发、旧时间点残留或系统时钟回调时不播报，重新预约到设定时间。
        val now = System.currentTimeMillis()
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
        // 立即预约下一次，避免播报失败影响后续闹钟；提前 60 秒避免系统提前几秒触发时重复预约当天。
        WeatherAlarmScheduler.sync(app, leadMs = 60_000L)

        val pending = goAsync()
        val mainHandler = Handler(Looper.getMainLooper())
        val finished = AtomicBoolean(false)
        val wakeLock = (app.getSystemService(Context.POWER_SERVICE) as? PowerManager)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "qingyu:weather_alarm")
            ?.apply { acquire(70_000L) }
        val done = {
            if (finished.compareAndSet(false, true)) {
                runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
                pending.finish()
            }
        }
        mainHandler.postDelayed(done, 70_000L)

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val city = repo.getActiveCity()
            var data = city?.let { repo.getCachedWeather(it) }
            if (city != null) {
                val fresh = withTimeoutOrNull(12_000L) {
                    runCatching { repo.refreshWeather(city) }.getOrNull()
                }
                if (fresh != null) data = fresh
            }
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
}