package com.qingyu.weather

import android.app.Application
import com.qingyu.weather.data.WeatherRepository
import com.qingyu.weather.notify.NotificationHelper
import com.qingyu.weather.work.WeatherRefreshScheduler

class QingyuApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val repo = WeatherRepository(this)
        NotificationHelper.ensureChannels(this)
        WeatherRefreshScheduler.schedule(this, repo.getRefreshMinutes())
    }
}