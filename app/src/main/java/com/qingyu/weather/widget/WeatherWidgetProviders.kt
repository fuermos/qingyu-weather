package com.qingyu.weather.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import com.qingyu.weather.data.WeatherRepository
import com.qingyu.weather.work.WeatherRefreshScheduler

abstract class BaseWeatherWidgetProvider : AppWidgetProvider() {
    abstract val kind: WidgetKind

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { widgetId ->
            runCatching {
                appWidgetManager.updateAppWidget(
                    widgetId,
                    WidgetUpdater.safeBuildRemoteViews(context, widgetId, kind)
                )
            }
        }
        runCatching { WeatherRefreshScheduler.enqueueImmediate(context) }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val repo = WeatherRepository(context)
        appWidgetIds.forEach {
            repo.removeWidget(it)
            repo.removeWidgetStyle(it)
            repo.removeWidgetFont(it)
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        runCatching { WeatherRefreshScheduler.enqueueImmediate(context) }
    }
}

class WidgetMiniProvider : BaseWeatherWidgetProvider() {
    override val kind: WidgetKind = WidgetKind.MINI
}

class WidgetCompactProvider : BaseWeatherWidgetProvider() {
    override val kind: WidgetKind = WidgetKind.COMPACT
}

class WidgetSmallProvider : BaseWeatherWidgetProvider() {
    override val kind: WidgetKind = WidgetKind.SMALL
}

class WidgetLargeProvider : BaseWeatherWidgetProvider() {
    override val kind: WidgetKind = WidgetKind.LARGE
}

class WidgetForecastProvider : BaseWeatherWidgetProvider() {
    override val kind: WidgetKind = WidgetKind.FORECAST
}

class WidgetFullProvider : BaseWeatherWidgetProvider() {
    override val kind: WidgetKind = WidgetKind.FULL
}