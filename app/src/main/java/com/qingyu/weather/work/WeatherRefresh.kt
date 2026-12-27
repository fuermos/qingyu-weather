package com.qingyu.weather.work

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.qingyu.weather.data.WeatherRepository
import com.qingyu.weather.notify.NotificationHelper
import com.qingyu.weather.widget.WidgetUpdater
import java.util.concurrent.TimeUnit

class WeatherRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val widgetId = inputData.getInt(KEY_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            return refreshForWidget(widgetId)
        }
        val repo = WeatherRepository(applicationContext)
        // 多城市：后台同时刷新所有已保存城市（供首页滑动/城市卡片展示）以及组件单独绑定的城市。
        val cityIds = LinkedHashSet<String>()
        repo.getCities().forEach { cityIds.add(it.id) }
        cityIds.addAll(repo.getWidgetCityIds())
        if (cityIds.isEmpty()) return Result.success()

        var success = 0
        var failed = 0
        for (cityId in cityIds) {
            val city = repo.getCity(cityId) ?: continue
            try {
                val data = repo.refreshWeather(city)
                NotificationHelper.notifyIfNeeded(applicationContext, data)
                success++
            } catch (_: Exception) {
                failed++
            }
        }
        if (success > 0) {
            WidgetUpdater.updateAll(applicationContext)
            com.qingyu.weather.sync.StepSyncClient.pushIfConfigured(applicationContext)
        }
        return if (success == 0 && failed > 0) Result.retry() else Result.success()
    }

    /** 桌面组件上点击刷新：只刷新这个组件绑定城市，完成后更新全部组件。 */
    private suspend fun refreshForWidget(widgetId: Int): Result {
        val repo = WeatherRepository(applicationContext)
        val cityId = repo.getWidgetCityId(widgetId)
            ?: repo.getActiveCityId()
            ?: repo.getActiveCity()?.id
        val city = cityId?.let { repo.getCity(it) }
        if (city == null) {
            WidgetUpdater.updateWidget(applicationContext, widgetId)
            return Result.success()
        }
        return try {
            val data = repo.refreshWeather(city)
            NotificationHelper.notifyIfNeeded(applicationContext, data)
            WidgetUpdater.updateAll(applicationContext)
            Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) {
            // 多次点击会以 REPLACE 取消旧任务，不能把取消误报成刷新失败。
            throw e
        } catch (_: Exception) {
            // 给桌面按钮和用户一个明确的失败反馈：保留旧缓存，按钮变为「重试 / !」。
            WidgetUpdater.markRefreshFailed(applicationContext, widgetId)
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(
                    applicationContext,
                    "刷新失败，已保留上次天气；请检查网络后点重试",
                    Toast.LENGTH_SHORT
                ).show()
            }
            Result.failure()
        }
    }

    companion object {
        const val KEY_WIDGET_ID = "widget_id"
    }
}

object WeatherRefreshScheduler {
    private const val PERIODIC_WORK = "qingyu_weather_refresh"
    private const val IMMEDIATE_WORK = "qingyu_weather_refresh_now"

    fun schedule(context: Context, minutes: Int) {
        val manager = WorkManager.getInstance(context)
        if (minutes <= 0) {
            manager.cancelUniqueWork(PERIODIC_WORK)
            return
        }
        val request = PeriodicWorkRequestBuilder<WeatherRefreshWorker>(
            minutes.toLong(), TimeUnit.MINUTES
        ).setConstraints(
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
        ).setBackoffCriteria(
            BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS
        ).build()
        manager.enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun enqueueImmediate(context: Context) {
        val request = OneTimeWorkRequestBuilder<WeatherRefreshWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(IMMEDIATE_WORK, ExistingWorkPolicy.KEEP, request)
    }

    /** 桌面组件点击刷新：不设网络约束，加急执行；失败时保留缓存并在组件上显示重试提示。 */
    fun enqueueWidgetRefresh(context: Context, widgetId: Int) {
        val request = OneTimeWorkRequestBuilder<WeatherRefreshWorker>()
            .setInputData(workDataOf(WeatherRefreshWorker.KEY_WIDGET_ID to widgetId))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "qingyu_weather_widget_refresh_$widgetId",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_CONFIGURATION_CHANGED) {
            // 系统深浅色变化时刷新「跟随系统」风格的小组件。
            WidgetUpdater.updateAll(context)
            return
        }
        if (action == Intent.ACTION_TIME_CHANGED || action == Intent.ACTION_TIMEZONE_CHANGED) {
            // 手动改时间或时区后重新计算下一次天气闹钟
            com.qingyu.weather.alarm.WeatherAlarmScheduler.sync(context)
            return
        }
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val repo = WeatherRepository(context)
        WeatherRefreshScheduler.schedule(context, repo.getRefreshMinutes())
        WidgetUpdater.updateAll(context)
        WeatherRefreshScheduler.enqueueImmediate(context)
        com.qingyu.weather.alarm.WeatherAlarmScheduler.sync(context)
        EarthquakeScheduler.sync(context)
    }
}