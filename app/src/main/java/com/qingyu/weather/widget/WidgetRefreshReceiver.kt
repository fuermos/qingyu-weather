package com.qingyu.weather.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.widget.Toast
import com.qingyu.weather.data.WeatherRepository
import com.qingyu.weather.work.WeatherRefreshScheduler

/**
 * 接收桌面小组件上的按钮点击：
 * - 「↻」刷新天气：只在后台刷新并更新组件，绝不启动 Activity；
 * - 「◐」切换配色风格；
 * - 「Aa」切换字体。
 */
class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val appContext = context.applicationContext

        when (action) {
            ACTION_REFRESH_WIDGET -> refreshWeather(appContext, widgetId)
            ACTION_CYCLE_STYLE -> cycleStyle(appContext, widgetId)
            ACTION_CYCLE_FONT -> cycleFont(appContext, widgetId)
        }
    }

    private fun refreshWeather(context: Context, widgetId: Int) {
        if (!hasNetwork(context)) {
            com.qingyu.weather.i18n.localizedToast(context, "当前无网络，已保留上次天气", Toast.LENGTH_SHORT).show()
            return
        }
        // 不把「刷新中」写入桌面 RemoteViews：部分系统/启动器会延迟或丢弃后台任务，
        // 一旦 WorkManager 未及时执行，按钮就会长期停在「刷新中」。改为 Toast 反馈，
        // 刷新成功或失败后再更新组件内容/重试按钮。
        val ok = runCatching {
            WeatherRefreshScheduler.enqueueWidgetRefresh(context, widgetId)
        }.isSuccess
        if (ok) {
            // 重新按缓存绘制一次，把上一次失败留下的「重试 / !」恢复为正常刷新图标，
            // 之后由 Worker 成功/失败结果再更新组件。
            WidgetUpdater.updateWidget(context, widgetId)
            com.qingyu.weather.i18n.localizedToast(context, "正在刷新天气…", Toast.LENGTH_SHORT).show()
        } else {
            com.qingyu.weather.i18n.localizedToast(context, "刷新失败，请稍后再试", Toast.LENGTH_SHORT).show()
        }
    }

    private fun hasNetwork(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun cycleStyle(context: Context, widgetId: Int) {
        val repo = WeatherRepository(context)
        val next = WidgetStyle.next(repo.getWidgetStyle(widgetId))
        repo.setWidgetStyle(widgetId, next.id)
        WidgetUpdater.updateWidget(context, widgetId)
        com.qingyu.weather.i18n.localizedToast(context, "组件配色：${next.label}", Toast.LENGTH_SHORT).show()
    }

    private fun cycleFont(context: Context, widgetId: Int) {
        val repo = WeatherRepository(context)
        val next = WidgetFont.next(repo.getWidgetFont(widgetId))
        repo.setWidgetFont(widgetId, next.id)
        WidgetUpdater.updateWidget(context, widgetId)
        com.qingyu.weather.i18n.localizedToast(context, "组件字体：${next.label}", Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.qingyu.weather.action.REFRESH_WIDGET"
        const val ACTION_CYCLE_STYLE = "com.qingyu.weather.action.CYCLE_STYLE"
        const val ACTION_CYCLE_FONT = "com.qingyu.weather.action.CYCLE_FONT"
    }
}