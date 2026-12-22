package com.qingyu.weather.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.qingyu.weather.data.EarthquakeApi
import com.qingyu.weather.data.WeatherRepository
import com.qingyu.weather.notify.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * 地震速报轮询（默认关闭）：每 15 分钟检查 USGS 2.5_day 公开目录，
 * 只对「新出现的事件」且满足当前城市距离/震级阈值时提醒。
 * 首次运行只把最近 15 分钟的事件作为候选，避免开启后补发历史地震。
 */
class EarthquakeRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext
        val repo = WeatherRepository(app)
        if (!repo.getEarthquakeEnabled()) return Result.success()
        val city = repo.getActiveCity() ?: return Result.success()
        val events = withContext(Dispatchers.IO) {
            runCatching { EarthquakeApi.fetch() }.getOrNull()
        } ?: return Result.retry()

        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = prefs.getStringSet(KEY_SEEN, emptySet())?.toMutableSet() ?: mutableSetOf()
        val seeded = prefs.getBoolean(KEY_SEEDED, false)
        val now = System.currentTimeMillis()
        val candidates = if (!seeded) {
            events.filter { it.timeMillis >= now - 15 * 60 * 1000L }
        } else {
            events.filter { it.id !in seen && it.timeMillis >= now - 6 * 60 * 60 * 1000L }
        }
        val merged = (seen + events.map { it.id }).toList()
        val pruned = if (merged.size > 3000) merged.takeLast(3000).toSet() else merged.toSet()
        prefs.edit()
            .putStringSet(KEY_SEEN, pruned)
            .putBoolean(KEY_SEEDED, true)
            .apply()

        val hits = EarthquakeApi.matching(
            candidates,
            city,
            repo.getEarthquakeMinMagnitude().toDouble(),
            repo.getEarthquakeMaxDistanceKm().toDouble()
        )
        for (hit in hits) {
            NotificationHelper.notifyEarthquake(app, repo, city.name, city.id, hit)
        }
        return Result.success()
    }

    companion object {
        private const val PREFS = "earthquake_state"
        private const val KEY_SEEN = "seen_ids"
        private const val KEY_SEEDED = "seeded"
    }
}

object EarthquakeScheduler {
    private const val PERIODIC_WORK = "qingyu_earthquake_check"
    private const val IMMEDIATE_WORK = "qingyu_earthquake_check_now"

    fun sync(context: Context) {
        val app = context.applicationContext
        val repo = WeatherRepository(app)
        val manager = WorkManager.getInstance(app)
        if (!repo.getEarthquakeEnabled()) {
            manager.cancelUniqueWork(PERIODIC_WORK)
            manager.cancelUniqueWork(IMMEDIATE_WORK)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val periodic = PeriodicWorkRequestBuilder<EarthquakeRefreshWorker>(
            15, TimeUnit.MINUTES
        ).setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        manager.enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.UPDATE, periodic)
        val immediate = OneTimeWorkRequestBuilder<EarthquakeRefreshWorker>()
            .setConstraints(constraints)
            .build()
        manager.enqueueUniqueWork(IMMEDIATE_WORK, ExistingWorkPolicy.KEEP, immediate)
    }
}