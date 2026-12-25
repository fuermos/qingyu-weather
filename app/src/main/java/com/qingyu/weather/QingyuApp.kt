package com.qingyu.weather

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.qingyu.weather.alarm.WeatherAlarmScheduler
import com.qingyu.weather.data.WeatherRepository
import com.qingyu.weather.notify.NotificationHelper
import com.qingyu.weather.widget.WidgetUpdater
import com.qingyu.weather.work.EarthquakeScheduler
import com.qingyu.weather.work.WeatherRefreshScheduler

class QingyuApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val repo = WeatherRepository(this)
        com.qingyu.weather.i18n.I18n.setLanguage(repo.getLanguage())
        NotificationHelper.ensureChannels(this)
        WeatherRefreshScheduler.schedule(this, repo.getRefreshMinutes())
        WeatherAlarmScheduler.sync(this)
        EarthquakeScheduler.sync(this)
        // 进程存活时监听系统深浅色/配置变化，让「跟随系统」组件立即同步。
        ContextCompat.registerReceiver(
            this,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    if (intent?.action == Intent.ACTION_CONFIGURATION_CHANGED) {
                        WidgetUpdater.updateAll(this@QingyuApp)
                    }
                }
            },
            IntentFilter(Intent.ACTION_CONFIGURATION_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }
}