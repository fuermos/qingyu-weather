package com.qingyu.weather.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.qingyu.weather.work.WeatherRefreshScheduler

/** 接收桌面小组件上的「↻」点击，立即排队刷新该组件对应城市的天气。 */
class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_REFRESH_WIDGET) return
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val appContext = context.applicationContext
        WidgetUpdater.markRefreshing(appContext, widgetId)
        val ok = runCatching {
            WeatherRefreshScheduler.enqueueWidgetRefresh(appContext, widgetId)
        }.isSuccess
        if (ok) {
            Toast.makeText(appContext, "正在刷新天气…", Toast.LENGTH_SHORT).show()
        } else {
            WidgetUpdater.updateWidget(appContext, widgetId)
            Toast.makeText(appContext, "刷新失败，请稍后再试", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.qingyu.weather.action.REFRESH_WIDGET"
    }
}