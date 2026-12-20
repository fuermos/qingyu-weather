package com.qingyu.weather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.qingyu.weather.MainActivity
import com.qingyu.weather.R
import com.qingyu.weather.data.WeatherCodes
import com.qingyu.weather.data.WeatherData
import com.qingyu.weather.data.WeatherRepository
import java.text.SimpleDateFormat
import java.time.OffsetDateTime
import java.util.Date
import java.util.Locale

enum class WidgetKind(val layoutId: Int) {
    MINI(R.layout.widget_mini),
    COMPACT(R.layout.widget_compact),
    SMALL(R.layout.widget_small),
    LARGE(R.layout.widget_large),
    FORECAST(R.layout.widget_forecast),
    FULL(R.layout.widget_full)
}

object WidgetUpdater {

    fun providerClass(kind: WidgetKind): Class<out AppWidgetProvider> = when (kind) {
        WidgetKind.MINI -> WidgetMiniProvider::class.java
        WidgetKind.COMPACT -> WidgetCompactProvider::class.java
        WidgetKind.SMALL -> WidgetSmallProvider::class.java
        WidgetKind.LARGE -> WidgetLargeProvider::class.java
        WidgetKind.FORECAST -> WidgetForecastProvider::class.java
        WidgetKind.FULL -> WidgetFullProvider::class.java
    }

    private fun kindOf(context: Context, widgetId: Int): WidgetKind? {
        val info = AppWidgetManager.getInstance(context).getAppWidgetInfo(widgetId) ?: return null
        val name = info.provider.className
        return when (name) {
            WidgetMiniProvider::class.java.name -> WidgetKind.MINI
            WidgetCompactProvider::class.java.name -> WidgetKind.COMPACT
            WidgetSmallProvider::class.java.name -> WidgetKind.SMALL
            WidgetLargeProvider::class.java.name -> WidgetKind.LARGE
            WidgetForecastProvider::class.java.name -> WidgetKind.FORECAST
            WidgetFullProvider::class.java.name -> WidgetKind.FULL
            else -> null
        }
    }

    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        WidgetKind.entries.forEach { kind ->
            val ids = manager.getAppWidgetIds(ComponentName(context, providerClass(kind)))
            ids.forEach { id ->
                runCatching {
                    manager.updateAppWidget(id, safeBuildRemoteViews(context, id, kind))
                }
            }
        }
    }

    fun updateWidget(context: Context, widgetId: Int) {
        val kind = kindOf(context, widgetId)
        if (kind == null) {
            // 桌面尚未把组件信息暴露给应用时（部分系统在配置页完成瞬间如此），退回全量刷新。
            updateAll(context)
            return
        }
        runCatching {
            AppWidgetManager.getInstance(context)
                .updateAppWidget(widgetId, safeBuildRemoteViews(context, widgetId, kind))
        }
    }

    /**
     * 构建 RemoteViews 并捕获所有异常，保证单个组件出错时退回最简单的兜底布局，
     * 而不是让桌面显示「无法加载小组件」。
     */
    fun safeBuildRemoteViews(context: Context, widgetId: Int, kind: WidgetKind): RemoteViews {
        return try {
            buildRemoteViews(context, widgetId, kind)
        } catch (_: Throwable) {
            fallbackRemoteViews(context, widgetId)
        }
    }

    private fun fallbackRemoteViews(context: Context, widgetId: Int): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_fallback)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            1000 + widgetId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        rv.setOnClickPendingIntent(R.id.w_root, pending)
        return rv
    }

    fun buildRemoteViews(context: Context, widgetId: Int, kind: WidgetKind): RemoteViews {
        val repo = WeatherRepository(context)
        val widgetCityId = repo.getWidgetCityId(widgetId)
        val city = (widgetCityId?.let { repo.getCity(it) } ?: repo.getActiveCity())
        val data = city?.let { repo.getCachedWeather(it) }
        val style = repo.getWidgetStyle(widgetId)
        val rv = RemoteViews(context.packageName, kind.layoutId)
        if (city == null || data == null) {
            bindPlaceholder(rv, kind)
        } else {
            bindData(rv, kind, data)
        }
        applyStyle(rv, kind, style)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (city != null) putExtra(MainActivity.EXTRA_CITY_ID, city.id)
        }
        val pending = PendingIntent.getActivity(
            context,
            1000 + widgetId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        rv.setOnClickPendingIntent(R.id.w_root, pending)
        return rv
    }

    private fun bindPlaceholder(rv: RemoteViews, kind: WidgetKind) {
        when (kind) {
            WidgetKind.MINI -> {
                rv.setTextViewText(R.id.w_emoji, "🌤️")
                rv.setTextViewText(R.id.w_temp, "--°")
                rv.setTextViewText(R.id.w_city, "晴屿天气")
                rv.setTextViewText(R.id.w_desc, "点按添加")
                rv.setTextViewText(R.id.w_aqi, "")
            }
            WidgetKind.COMPACT -> {
                rv.setTextViewText(R.id.w_emoji, "🌤️")
                rv.setTextViewText(R.id.w_temp, "--°")
                rv.setTextViewText(R.id.w_city, "晴屿天气")
                rv.setTextViewText(R.id.w_desc, "点击打开应用添加城市")
                rv.setTextViewText(R.id.w_aqi, "")
                rv.setTextViewText(R.id.w_time, "")
            }
            WidgetKind.SMALL -> {
                rv.setTextViewText(R.id.w_city, "晴屿天气")
                rv.setTextViewText(R.id.w_time, "")
                rv.setTextViewText(R.id.w_emoji, "🌤️")
                rv.setTextViewText(R.id.w_temp, "--°")
                rv.setTextViewText(R.id.w_desc, "打开应用添加城市")
                rv.setTextViewText(R.id.w_range, "")
                rv.setTextViewText(R.id.w_aqi, "")
            }
            WidgetKind.LARGE -> {
                rv.setTextViewText(R.id.w_city, "晴屿天气")
                rv.setTextViewText(R.id.w_time, "")
                rv.setTextViewText(R.id.w_emoji, "🌤️")
                rv.setTextViewText(R.id.w_temp, "--°")
                rv.setTextViewText(R.id.w_desc, "打开应用添加城市后显示天气")
                rv.setTextViewText(R.id.w_range, "")
                rv.setTextViewText(R.id.w_aqi, "")
                rv.setTextViewText(R.id.w_hour_1, "--")
                rv.setTextViewText(R.id.w_hour_2, "--")
                rv.setTextViewText(R.id.w_hour_3, "--")
                rv.setTextViewText(R.id.w_hour_4, "--")
                rv.setTextViewText(R.id.w_rain, "点击打开晴屿天气")
            }
            WidgetKind.FORECAST -> {
                rv.setTextViewText(R.id.w_city, "晴屿天气")
                rv.setTextViewText(R.id.w_time, "")
                rv.setTextViewText(R.id.w_emoji, "🌤️")
                rv.setTextViewText(R.id.w_temp, "--°")
                rv.setTextViewText(R.id.w_desc, "打开应用添加城市后显示天气")
                rv.setTextViewText(R.id.w_range, "")
                rv.setTextViewText(R.id.w_aqi, "")
                rv.setTextViewText(R.id.w_hour_1, "--")
                rv.setTextViewText(R.id.w_hour_2, "--")
                rv.setTextViewText(R.id.w_hour_3, "--")
                rv.setTextViewText(R.id.w_hour_4, "--")
                rv.setTextViewText(R.id.w_day_1, "")
                rv.setTextViewText(R.id.w_day_2, "")
                rv.setTextViewText(R.id.w_day_3, "")
                rv.setTextViewText(R.id.w_day_4, "")
            }
            WidgetKind.FULL -> {
                rv.setTextViewText(R.id.w_city, "晴屿天气")
                rv.setTextViewText(R.id.w_time, "")
                rv.setTextViewText(R.id.w_emoji, "🌤️")
                rv.setTextViewText(R.id.w_temp, "--°")
                rv.setTextViewText(R.id.w_desc, "打开应用添加城市后显示天气")
                rv.setTextViewText(R.id.w_range, "")
                rv.setTextViewText(R.id.w_aqi, "")
                rv.setTextViewText(R.id.w_hour_1, "--")
                rv.setTextViewText(R.id.w_hour_2, "--")
                rv.setTextViewText(R.id.w_hour_3, "--")
                rv.setTextViewText(R.id.w_hour_4, "--")
                rv.setTextViewText(R.id.w_rain, "点击打开晴屿天气")
                rv.setTextViewText(R.id.w_day_1, "")
                rv.setTextViewText(R.id.w_day_2, "")
                rv.setTextViewText(R.id.w_day_3, "")
                rv.setTextViewText(R.id.w_day_4, "")
                rv.setTextViewText(R.id.w_day_5, "")
                rv.setTextViewText(R.id.w_day_6, "")
            }
        }
    }

    private fun bindData(rv: RemoteViews, kind: WidgetKind, data: WeatherData) {
        val current = data.current
        val today = data.today
        val emoji = WeatherCodes.emoji(current.code, isNight(current.pubTime))
        val temp = tempText(current.temp)
        val desc = buildString {
            append(current.text)
            current.feelsLike?.let { append(" · 体感 ${tempText(it)}") }
        }
        val rangeLong = if (today?.high != null && today.low != null) {
            "最高 ${today.high}° · 最低 ${today.low}°"
        } else ""
        val rangeShort = if (today?.high != null && today.low != null) {
            "${today.low}° / ${today.high}°"
        } else ""
        val aqiText = data.aqi?.let { "AQI ${it.aqi} ${it.category}" } ?: ""
        val timeText = SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(data.updatedAt)) + " 更新"
        val rainText = data.minutely?.let { m ->
            m.shortDescription.ifBlank { m.description }
        }.orEmpty().ifBlank { "暂无短临降水提醒" }

        when (kind) {
            WidgetKind.MINI -> {
                rv.setTextViewText(R.id.w_emoji, emoji)
                rv.setTextViewText(R.id.w_temp, temp)
                rv.setTextViewText(R.id.w_city, data.city.name)
                rv.setTextViewText(R.id.w_desc, current.text)
                rv.setTextViewText(R.id.w_aqi, data.aqi?.let { "AQI ${it.aqi}" } ?: "")
            }
            WidgetKind.COMPACT -> {
                rv.setTextViewText(R.id.w_emoji, emoji)
                rv.setTextViewText(R.id.w_temp, temp)
                rv.setTextViewText(R.id.w_city, data.city.name)
                rv.setTextViewText(
                    R.id.w_desc,
                    if (rangeShort.isNotBlank()) "${current.text} · $rangeShort" else current.text
                )
                rv.setTextViewText(R.id.w_aqi, aqiText)
                rv.setTextViewText(R.id.w_time, timeText)
            }
            WidgetKind.SMALL -> {
                rv.setTextViewText(R.id.w_city, data.city.name)
                rv.setTextViewText(R.id.w_time, SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(data.updatedAt)))
                rv.setTextViewText(R.id.w_emoji, emoji)
                rv.setTextViewText(R.id.w_temp, temp)
                rv.setTextViewText(R.id.w_desc, current.text)
                rv.setTextViewText(R.id.w_range, rangeShort)
                rv.setTextViewText(R.id.w_aqi, aqiText)
            }
            WidgetKind.LARGE -> {
                rv.setTextViewText(R.id.w_city, data.city.name)
                rv.setTextViewText(R.id.w_time, timeText)
                rv.setTextViewText(R.id.w_emoji, emoji)
                rv.setTextViewText(R.id.w_temp, temp)
                rv.setTextViewText(R.id.w_desc, desc)
                rv.setTextViewText(R.id.w_range, rangeLong)
                rv.setTextViewText(R.id.w_aqi, aqiText)

                val hourViews = intArrayOf(R.id.w_hour_1, R.id.w_hour_2, R.id.w_hour_3, R.id.w_hour_4)
                val cells = ArrayList<String>(4)
                cells.add("现在 ${WeatherCodes.emoji(current.code, isNight(current.pubTime))}\n$temp")
                data.hourly.take(3).forEach { item ->
                    cells.add("${item.hourLabel} ${WeatherCodes.emoji(item.code, isNightAt(item.hourLabel))}\n${tempText(item.temp?.toDouble())}")
                }
                for (i in hourViews.indices) {
                    rv.setTextViewText(hourViews[i], cells.getOrElse(i) { "--" })
                }
                rv.setTextViewText(R.id.w_rain, "☔ $rainText")
            }
            WidgetKind.FORECAST -> {
                rv.setTextViewText(R.id.w_city, data.city.name)
                rv.setTextViewText(R.id.w_time, timeText)
                rv.setTextViewText(R.id.w_emoji, emoji)
                rv.setTextViewText(R.id.w_temp, temp)
                rv.setTextViewText(R.id.w_desc, desc)
                rv.setTextViewText(R.id.w_range, rangeLong)
                rv.setTextViewText(R.id.w_aqi, aqiText)

                val hourViews = intArrayOf(R.id.w_hour_1, R.id.w_hour_2, R.id.w_hour_3, R.id.w_hour_4)
                val cells = data.hourly.take(4).map { item ->
                    "${item.hourLabel} ${WeatherCodes.emoji(item.code, isNightAt(item.hourLabel))} ${tempText(item.temp?.toDouble())}"
                }
                for (i in hourViews.indices) {
                    rv.setTextViewText(hourViews[i], cells.getOrElse(i) { "--" })
                }

                val dayViews = intArrayOf(R.id.w_day_1, R.id.w_day_2, R.id.w_day_3, R.id.w_day_4)
                for (i in dayViews.indices) {
                    val d = data.daily.getOrNull(i)
                    val line = if (d == null) "" else {
                        val icon = WeatherCodes.emoji(d.codeDay)
                        val range = if (d.high != null && d.low != null) "${d.low}° / ${d.high}°" else "--"
                        "${d.weekdayLabel}  $icon ${d.textDay}  $range"
                    }
                    rv.setTextViewText(dayViews[i], line)
                }
            }
            WidgetKind.FULL -> {
                rv.setTextViewText(R.id.w_city, data.city.name)
                rv.setTextViewText(R.id.w_time, timeText)
                rv.setTextViewText(R.id.w_emoji, emoji)
                rv.setTextViewText(R.id.w_temp, temp)
                rv.setTextViewText(R.id.w_desc, desc)
                rv.setTextViewText(R.id.w_range, rangeLong)
                rv.setTextViewText(R.id.w_aqi, aqiText)

                val hourViews = intArrayOf(R.id.w_hour_1, R.id.w_hour_2, R.id.w_hour_3, R.id.w_hour_4)
                val cells = data.hourly.take(4).map { item ->
                    "${item.hourLabel} ${WeatherCodes.emoji(item.code, isNightAt(item.hourLabel))}\n${tempText(item.temp?.toDouble())}"
                }
                for (i in hourViews.indices) {
                    rv.setTextViewText(hourViews[i], cells.getOrElse(i) { "--" })
                }
                rv.setTextViewText(R.id.w_rain, "☔ $rainText")

                val dayViews = intArrayOf(
                    R.id.w_day_1, R.id.w_day_2, R.id.w_day_3,
                    R.id.w_day_4, R.id.w_day_5, R.id.w_day_6
                )
                for (i in dayViews.indices) {
                    val d = data.daily.getOrNull(i)
                    val line = if (d == null) "" else {
                        val icon = WeatherCodes.emoji(d.codeDay)
                        val range = if (d.high != null && d.low != null) "${d.low}° / ${d.high}°" else "--"
                        "${d.weekdayLabel}  $icon ${d.textDay}  $range"
                    }
                    rv.setTextViewText(dayViews[i], line)
                }
            }
        }
    }

    private fun applyStyle(rv: RemoteViews, kind: WidgetKind, style: String) {
        val light = style == WeatherRepository.STYLE_LIGHT
        rv.setInt(
            R.id.w_root,
            "setBackgroundResource",
            if (light) R.drawable.widget_bg_light else R.drawable.widget_bg
        )
        val title = c(if (light) "#10233F" else "#FFFFFF")
        val desc = c(if (light) "#E610233F" else "#F2FFFFFF")
        val secondary = c(if (light) "#CC1F3350" else "#CCFFFFFF")
        val muted = c(if (light) "#9966809E" else "#99FFFFFF")
        val aqi = c(if (light) "#B36B00" else "#FFD166")
        val rain = c(if (light) "#B45309" else "#FFD166")
        val hour = c(if (light) "#E61F3350" else "#E6FFFFFF")
        val day = c(if (light) "#F21F3350" else "#F2FFFFFF")

        rv.setTextColor(R.id.w_city, title)
        rv.setTextColor(R.id.w_temp, title)
        rv.setTextColor(R.id.w_desc, desc)
        rv.setTextColor(R.id.w_aqi, aqi)
        if (kind != WidgetKind.MINI) {
            rv.setTextColor(R.id.w_time, muted)
        }
        if (kind == WidgetKind.SMALL || kind == WidgetKind.LARGE ||
            kind == WidgetKind.FORECAST || kind == WidgetKind.FULL
        ) {
            rv.setTextColor(R.id.w_range, secondary)
        }
        if (kind == WidgetKind.LARGE || kind == WidgetKind.FORECAST || kind == WidgetKind.FULL) {
            intArrayOf(R.id.w_hour_1, R.id.w_hour_2, R.id.w_hour_3, R.id.w_hour_4).forEach {
                rv.setTextColor(it, hour)
            }
        }
        if (kind == WidgetKind.LARGE || kind == WidgetKind.FULL) {
            rv.setTextColor(R.id.w_rain, rain)
        }
        if (kind == WidgetKind.FORECAST || kind == WidgetKind.FULL) {
            intArrayOf(R.id.w_day_1, R.id.w_day_2, R.id.w_day_3, R.id.w_day_4).forEach {
                rv.setTextColor(it, day)
            }
        }
        if (kind == WidgetKind.FULL) {
            intArrayOf(R.id.w_day_5, R.id.w_day_6).forEach {
                rv.setTextColor(it, day)
            }
        }
    }

    private fun c(hex: String): Int = Color.parseColor(hex)

    private fun tempText(value: Double?): String {
        if (value == null) return "--°"
        return "${Math.round(value)}°"
    }

    private fun isNight(pubTime: String?): Boolean {
        if (pubTime.isNullOrBlank()) {
            val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            return h >= 19 || h < 6
        }
        return try {
            val hour = OffsetDateTime.parse(pubTime).hour
            hour >= 19 || hour < 6
        } catch (_: Exception) {
            false
        }
    }

    private fun isNightAt(hourLabel: String): Boolean {
        val h = hourLabel.removeSuffix("时").toIntOrNull() ?: return false
        return h >= 19 || h < 6
    }
}