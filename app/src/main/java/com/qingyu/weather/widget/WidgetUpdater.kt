package com.qingyu.weather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.qingyu.weather.MainActivity
import com.qingyu.weather.R
import com.qingyu.weather.data.DailyItem
import com.qingyu.weather.data.DeviceStatus
import com.qingyu.weather.data.LunarCalendar
import com.qingyu.weather.data.RainReminderAdvisor
import com.qingyu.weather.data.WeatherCodes
import com.qingyu.weather.data.WeatherData
import com.qingyu.weather.data.WeatherRepository
import com.qingyu.weather.data.WeatherSource
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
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
    // PendingIntent requestCode 使用 widgetId * 16 + 槽位，避免不同组件的请求码互相覆盖。
    private const val SLOT_OPEN = 1
    private const val SLOT_REFRESH = 2
    private const val SLOT_STYLE = 3
    private const val SLOT_FONT = 4
    /** 超过 3 小时未刷新成功时，组件上的时间改为「缓存 · N小时前」并标红提示。 */
    private const val STALE_AFTER_MS = 3 * 60 * 60 * 1000L

    private val hourIds = intArrayOf(
        R.id.w_hour_1, R.id.w_hour_2, R.id.w_hour_3, R.id.w_hour_4
    )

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

    /** 桌面上是否已放置任意一个晴屿天气小组件（用于首页收起引导卡片）。 */
    fun hasAnyWidget(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        return WidgetKind.entries.any { kind ->
            runCatching {
                manager.getAppWidgetIds(ComponentName(context, providerClass(kind))).isNotEmpty()
            }.getOrDefault(false)
        }
    }

    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        WidgetKind.entries.forEach { kind ->
            val ids = runCatching {
                manager.getAppWidgetIds(ComponentName(context, providerClass(kind)))
            }.getOrDefault(IntArray(0))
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

    /** 刷新失败时把刷新按钮改成「重试 / !」，让用户知道刚才的点击没有成功。 */
    fun markRefreshFailed(context: Context, widgetId: Int) {
        val kind = kindOf(context, widgetId) ?: return
        val rv = try {
            buildRemoteViews(context, widgetId, kind).also {
                setWidgetText(it, 
                    R.id.w_refresh,
                    if (kind == WidgetKind.MINI || kind == WidgetKind.SMALL) "!" else "重试"
                )
            }
        } catch (_: Throwable) {
            null
        }
        if (rv != null) {
            runCatching {
                AppWidgetManager.getInstance(context).updateAppWidget(widgetId, rv)
            }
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
        rv.setOnClickPendingIntent(
            R.id.w_root,
            PendingIntent.getActivity(
                context,
                requestCode(widgetId, SLOT_OPEN),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        return rv
    }

    fun buildRemoteViews(context: Context, widgetId: Int, kind: WidgetKind): RemoteViews {
        val repo = WeatherRepository(context)
        val widgetCityId = repo.getWidgetCityId(widgetId)
        val city = (widgetCityId?.let { repo.getCity(it) } ?: repo.getActiveCity())
        val data = city?.let { repo.getCachedWeather(it) }
        val style = WidgetStyle.resolve(context, repo.getWidgetStyle(widgetId))
        val font = WidgetFont.fromId(repo.getWidgetFont(widgetId))
        val fontScale = WidgetFontSize.fromId(repo.getWidgetFontSize()).scale
        val opacity = WidgetOpacity.fromId(repo.getWidgetOpacity())

        // 字体通过布局副本实现：RemoteViews 不允许运行时反射调用 setTypeface。
        val rv = RemoteViews(context.packageName, font.layoutId(kind))
        if (city == null || data == null) {
            bindPlaceholder(rv, kind)
        } else {
            bindData(context, rv, kind, data)
        }
        val stale = data != null &&
            System.currentTimeMillis() - data.fetchedAt >= STALE_AFTER_MS
        applyStyle(rv, kind, style, opacity, stale)
        applyTextSize(rv, kind, fontScale)
        bindClicks(context, widgetId, kind, rv, city?.id)
        return rv
    }

    /**
     * 按全局「组件字体大小」缩放每个控件。
     * 基准字号必须与 res/layout/widget_{mini,compact,small,large,forecast,full}.xml 保持一致
     * （字体变体只替换 fontFamily，不改 textSize）。
     *
     * 使用 COMPLEX_UNIT_DIP 而不是 SP：桌面组件高度由启动器网格固定，若再叠加系统「最大字体」
     * （可达 200%），标题、按钮与多日行会互相重叠/被裁切。组件字号只由 App 内「组件字体大小」
     * 控制，预览与桌面实际效果保持近似一致。
     *
     * 为兼容 135% / 200% 的「特大 / 超大」档位：
     * - 主信息（温度、天气描述、主要预报行）放大更明显；
     * - 日期、状态行、逐小时、小按钮等次要文字最高约 115%–120%，避免横向挤压与逐行溢出；
     * - 2×1 超小尺寸受宽度限制，200% 档隐藏图标与换肤按钮、把温度放大到 155%；
     *   4×1 超过 120% 时隐藏 AQI/时间，200% 档再隐藏图标并把温度放大到 180%；
     *   4×2 超过 120% 隐藏日期、200% 档隐藏逐小时/AQI/区间并只保留 2 天；
     *   4×3 与 4×4 的 200% 档隐藏逐小时/AQI/区间，分别保留 3 天，把有限空间留给主要天气信息。
     */
    private fun applyTextSize(rv: RemoteViews, kind: WidgetKind, scale: Float) {
        fun s(id: Int, baseSp: Float, cap: Float = scale) {
            rv.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, baseSp * minOf(scale, cap))
        }
        fun vis(id: Int, show: Boolean) {
            rv.setViewVisibility(id, if (show) View.VISIBLE else View.GONE)
        }
        // 200%「超大」档给老人使用：字号显著放大，同时按尺寸收起最次要的提示行/按钮，
        // 把有限空间留给温度、天气、城市与主要预报。
        val ultra = scale > 1.60f
        when (kind) {
            WidgetKind.MINI -> {
                vis(R.id.w_emoji, !ultra)
                vis(R.id.w_style, !ultra)
                s(R.id.w_emoji, 19f, 1.20f)
                s(R.id.w_temp, 23f, if (ultra) 1.55f else 1.20f)
                s(R.id.w_city, 11.5f, if (ultra) 1.35f else 1.20f)
                s(R.id.w_desc, 9.5f, if (ultra) 1.30f else 1.20f)
                s(R.id.w_style, 11f, 1.15f)
                s(R.id.w_refresh, 16f, 1.15f)
            }
            WidgetKind.COMPACT -> {
                // 4×1 高度只有 1 格：放大字号时收起右侧 AQI/时间，200% 档再收起图标。
                val big = scale > 1.20f
                vis(R.id.w_aqi, !big)
                vis(R.id.w_time, !big)
                vis(R.id.w_emoji, !ultra)
                s(R.id.w_emoji, 23f, 1.30f)
                s(R.id.w_temp, 29f, if (ultra) 1.80f else 1.45f)
                s(R.id.w_city, 13.5f, if (ultra) 1.45f else 1.35f)
                s(R.id.w_desc, 10.5f, if (ultra) 1.40f else 1.30f)
                s(R.id.w_aqi, 10.5f, 1.15f)
                s(R.id.w_time, 9.5f, 1.15f)
                s(R.id.w_style, 11f, 1.10f)
                s(R.id.w_font, 10f, 1.10f)
                s(R.id.w_refresh, 10f, 1.10f)
            }
            WidgetKind.SMALL -> {
                // 2×2 宽度有限：200% 档隐藏天气图标，给大号温度和描述留出横向空间。
                vis(R.id.w_emoji, !ultra)
                s(R.id.w_city, 13f, if (ultra) 1.35f else 1.20f)
                s(R.id.w_date, 8.5f, if (ultra) 1.25f else 1.20f)
                s(R.id.w_style, 10.5f, 1.15f)
                s(R.id.w_font, 9.5f, 1.15f)
                s(R.id.w_refresh, 15f, 1.15f)
                s(R.id.w_emoji, 24f, 1.25f)
                s(R.id.w_temp, 32f, if (ultra) 1.80f else 1.45f)
                s(R.id.w_desc, 11.5f, if (ultra) 1.50f else 1.45f)
                s(R.id.w_range, 9.5f, if (ultra) 1.25f else 1.15f)
                s(R.id.w_day_1, 9f, if (ultra) 1.45f else 1.30f)
                s(R.id.w_day_2, 9f, if (ultra) 1.45f else 1.30f)
            }
            WidgetKind.LARGE -> {
                vis(R.id.w_date, scale <= 1.20f)
                vis(R.id.w_aqi, !ultra)
                vis(R.id.w_range, !ultra)
                hourIds.forEach { vis(it, !ultra) }
                vis(R.id.w_day_3, !ultra)
                s(R.id.w_city, 14.5f, if (ultra) 1.45f else 1.20f)
                s(R.id.w_date, 9f, 1.15f)
                s(R.id.w_time, 9.5f, 1.15f)
                s(R.id.w_style, 11f, 1.15f)
                s(R.id.w_font, 10f, 1.15f)
                s(R.id.w_refresh, 10f, 1.15f)
                s(R.id.w_emoji, 24f, 1.40f)
                s(R.id.w_temp, 30f, if (ultra) 1.85f else 1.35f)
                s(R.id.w_desc, 11.5f, if (ultra) 1.70f else 1.35f)
                s(R.id.w_range, 10f, 1.15f)
                s(R.id.w_aqi, 10f, 1.15f)
                hourIds.forEach { s(it, 9.5f, 1.15f) }
                s(R.id.w_day_1, 9.5f, if (ultra) 1.60f else 1.20f)
                s(R.id.w_day_2, 9.5f, if (ultra) 1.60f else 1.20f)
                s(R.id.w_day_3, 9.5f, 1.20f)
            }
            WidgetKind.FORECAST -> {
                vis(R.id.w_aqi, !ultra)
                vis(R.id.w_range, !ultra)
                vis(R.id.w_device, scale <= 1.20f)
                hourIds.forEach { vis(it, !ultra) }
                vis(R.id.w_day_4, !ultra)
                vis(R.id.w_day_5, !ultra)
                s(R.id.w_city, 14.5f, if (ultra) 1.45f else 1.20f)
                s(R.id.w_date, 9f, if (ultra) 1.25f else 1.20f)
                s(R.id.w_device, 8.5f, 1.15f)
                s(R.id.w_time, 9.5f, 1.15f)
                s(R.id.w_style, 11f, 1.15f)
                s(R.id.w_font, 10f, 1.15f)
                s(R.id.w_refresh, 10f, 1.15f)
                s(R.id.w_emoji, 24f, 1.40f)
                s(R.id.w_temp, 30f, if (ultra) 1.90f else 1.50f)
                s(R.id.w_desc, 11.5f, if (ultra) 1.80f else 1.50f)
                s(R.id.w_range, 10f, 1.15f)
                s(R.id.w_aqi, 10f, 1.15f)
                hourIds.forEach { s(it, 9.5f, 1.15f) }
                intArrayOf(
                    R.id.w_day_1, R.id.w_day_2, R.id.w_day_3, R.id.w_day_4, R.id.w_day_5
                ).forEach { s(it, 11f, if (ultra) 1.75f else 1.45f) }
            }
            WidgetKind.FULL -> {
                vis(R.id.w_rain, scale <= 1.30f)
                vis(R.id.w_aqi, !ultra)
                vis(R.id.w_range, !ultra)
                vis(R.id.w_device, scale <= 1.20f)
                hourIds.forEach { vis(it, !ultra) }
                vis(R.id.w_day_4, !ultra)
                vis(R.id.w_day_5, !ultra)
                vis(R.id.w_day_6, !ultra)
                s(R.id.w_city, 14.5f, if (ultra) 1.45f else 1.20f)
                s(R.id.w_date, 9f, if (ultra) 1.25f else 1.20f)
                s(R.id.w_device, 8.5f, 1.15f)
                s(R.id.w_time, 9.5f, 1.15f)
                s(R.id.w_style, 11f, 1.15f)
                s(R.id.w_font, 10f, 1.15f)
                s(R.id.w_refresh, 10f, 1.15f)
                s(R.id.w_emoji, 24f, 1.40f)
                s(R.id.w_temp, 30f, if (ultra) 2.00f else 1.60f)
                s(R.id.w_desc, 11.5f, if (ultra) 1.95f else 1.60f)
                s(R.id.w_range, 10f, 1.15f)
                s(R.id.w_aqi, 10f, 1.15f)
                hourIds.forEach { s(it, 9.5f, 1.15f) }
                s(R.id.w_rain, 9.5f, 1.15f)
                intArrayOf(
                    R.id.w_day_1, R.id.w_day_2, R.id.w_day_3,
                    R.id.w_day_4, R.id.w_day_5, R.id.w_day_6
                ).forEach { s(it, 10.5f, if (ultra) 1.85f else 1.50f) }
            }
        }
    }

    private fun bindClicks(
        context: Context,
        widgetId: Int,
        kind: WidgetKind,
        rv: RemoteViews,
        cityId: String?
    ) {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (cityId != null) putExtra(MainActivity.EXTRA_CITY_ID, cityId)
        }
        // 进入 App 的入口：城市名带「›」提示，同时把天气内容区域也做成可点击入口，
// 这样点温度 / 天气 / 预报都能进入应用；顶部「◐ / Aa / ↻」按钮仍各自独立，绝不触发跳转。
        val openPending = PendingIntent.getActivity(
            context,
            requestCode(widgetId, SLOT_OPEN),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        fun openOn(vararg ids: Int) {
            ids.forEach { rv.setOnClickPendingIntent(it, openPending) }
        }
        openOn(R.id.w_city, R.id.w_emoji, R.id.w_temp, R.id.w_desc)
        when (kind) {
            WidgetKind.MINI -> Unit
            WidgetKind.COMPACT -> openOn(R.id.w_aqi, R.id.w_time)
            WidgetKind.SMALL -> openOn(R.id.w_date, R.id.w_range, R.id.w_day_1, R.id.w_day_2)
            WidgetKind.LARGE -> openOn(
                R.id.w_date, R.id.w_time, R.id.w_range, R.id.w_aqi,
                R.id.w_hour_1, R.id.w_hour_2, R.id.w_hour_3, R.id.w_hour_4,
                R.id.w_day_1, R.id.w_day_2, R.id.w_day_3
            )
            WidgetKind.FORECAST -> openOn(
                R.id.w_date, R.id.w_time, R.id.w_range, R.id.w_aqi,
                R.id.w_hour_1, R.id.w_hour_2, R.id.w_hour_3, R.id.w_hour_4,
                R.id.w_day_1, R.id.w_day_2, R.id.w_day_3, R.id.w_day_4, R.id.w_day_5
            )
            WidgetKind.FULL -> openOn(
                R.id.w_date, R.id.w_time, R.id.w_range, R.id.w_aqi, R.id.w_rain,
                R.id.w_hour_1, R.id.w_hour_2, R.id.w_hour_3, R.id.w_hour_4,
                R.id.w_day_1, R.id.w_day_2, R.id.w_day_3,
                R.id.w_day_4, R.id.w_day_5, R.id.w_day_6
            )
        }

        // 刷新、换肤、换字体全部走显式广播，只更新桌面组件，绝不启动 Activity。
        rv.setOnClickPendingIntent(
            R.id.w_refresh,
            broadcastPending(
                context, widgetId, SLOT_REFRESH,
                WidgetRefreshReceiver.ACTION_REFRESH_WIDGET
            )
        )
        rv.setOnClickPendingIntent(
            R.id.w_style,
            broadcastPending(
                context, widgetId, SLOT_STYLE,
                WidgetRefreshReceiver.ACTION_CYCLE_STYLE
            )
        )
        if (kind != WidgetKind.MINI) {
            rv.setOnClickPendingIntent(
                R.id.w_font,
                broadcastPending(
                    context, widgetId, SLOT_FONT,
                    WidgetRefreshReceiver.ACTION_CYCLE_FONT
                )
            )
        }
        // 按钮的无障碍朗读文案随当前语言切换，避免英文模式下仍读中文。
        rv.setContentDescription(
            R.id.w_refresh,
            com.qingyu.weather.i18n.I18n.tr("刷新天气")
        )
        rv.setContentDescription(
            R.id.w_style,
            com.qingyu.weather.i18n.I18n.tr("切换颜色风格")
        )
        if (kind != WidgetKind.MINI) {
            rv.setContentDescription(
                R.id.w_font,
                com.qingyu.weather.i18n.I18n.tr("切换字体")
            )
        }
    }

    private fun broadcastPending(
        context: Context,
        widgetId: Int,
        slot: Int,
        action: String
    ): PendingIntent {
        val intent = Intent(context, WidgetRefreshReceiver::class.java).apply {
            this.action = action
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode(widgetId, slot),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun requestCode(widgetId: Int, slot: Int): Int = widgetId * 16 + slot

    private fun bindPlaceholder(rv: RemoteViews, kind: WidgetKind) {
        when (kind) {
            WidgetKind.MINI -> {
                setWidgetText(rv, R.id.w_emoji, "🌤️")
                setWidgetText(rv, R.id.w_temp, "--°")
                setWidgetText(rv, R.id.w_city, "晴屿天气 ›")
                setWidgetText(rv, R.id.w_desc, "点按打开应用")
            }
            WidgetKind.COMPACT -> {
                setWidgetText(rv, R.id.w_emoji, "🌤️")
                setWidgetText(rv, R.id.w_temp, "--°")
                setWidgetText(rv, R.id.w_city, "晴屿天气 ›")
                setWidgetText(rv, R.id.w_desc, "打开应用添加城市")
                setWidgetText(rv, R.id.w_aqi, "")
                setWidgetText(rv, R.id.w_time, "")
            }
            WidgetKind.SMALL -> {
                setWidgetText(rv, R.id.w_city, "晴屿天气 ›")
                setWidgetText(rv, R.id.w_date, todayDateLine())
                setWidgetText(rv, R.id.w_emoji, "🌤️")
                setWidgetText(rv, R.id.w_temp, "--°")
                setWidgetText(rv, R.id.w_desc, "打开应用添加城市")
                setWidgetText(rv, R.id.w_range, "")
                setWidgetText(rv, R.id.w_day_1, "")
                setWidgetText(rv, R.id.w_day_2, "")
            }
            WidgetKind.LARGE -> {
                setWidgetText(rv, R.id.w_city, "晴屿天气 ›")
                setWidgetText(rv, R.id.w_date, todayDateLine())
                setWidgetText(rv, R.id.w_time, "")
                setWidgetText(rv, R.id.w_emoji, "🌤️")
                setWidgetText(rv, R.id.w_temp, "--°")
                setWidgetText(rv, R.id.w_desc, "打开应用添加城市后显示天气")
                setWidgetText(rv, R.id.w_range, "")
                setWidgetText(rv, R.id.w_aqi, "")
                hourIds.forEach { setWidgetText(rv, it, "--") }
                setWidgetText(rv, R.id.w_day_1, "")
                setWidgetText(rv, R.id.w_day_2, "")
                setWidgetText(rv, R.id.w_day_3, "")
            }
            WidgetKind.FORECAST -> {
                setWidgetText(rv, R.id.w_city, "晴屿天气 ›")
                setWidgetText(rv, R.id.w_date, todayDateLine())
                setWidgetText(rv, R.id.w_time, "")
                setWidgetText(rv, R.id.w_device, "📱 内存 --% · 存储可用 --G")
                setWidgetText(rv, R.id.w_emoji, "🌤️")
                setWidgetText(rv, R.id.w_temp, "--°")
                setWidgetText(rv, R.id.w_desc, "打开应用添加城市后显示天气")
                setWidgetText(rv, R.id.w_range, "")
                setWidgetText(rv, R.id.w_aqi, "")
                hourIds.forEach { setWidgetText(rv, it, "--") }
                setWidgetText(rv, R.id.w_day_1, "")
                setWidgetText(rv, R.id.w_day_2, "")
                setWidgetText(rv, R.id.w_day_3, "")
                setWidgetText(rv, R.id.w_day_4, "")
                setWidgetText(rv, R.id.w_day_5, "")
            }
            WidgetKind.FULL -> {
                setWidgetText(rv, R.id.w_city, "晴屿天气 ›")
                setWidgetText(rv, R.id.w_date, todayDateLine())
                setWidgetText(rv, R.id.w_time, "")
                setWidgetText(rv, R.id.w_device, "📱 内存 --% · 存储可用 --G")
                setWidgetText(rv, R.id.w_emoji, "🌤️")
                setWidgetText(rv, R.id.w_temp, "--°")
                setWidgetText(rv, R.id.w_desc, "打开应用添加城市后显示天气")
                setWidgetText(rv, R.id.w_range, "")
                setWidgetText(rv, R.id.w_aqi, "")
                hourIds.forEach { setWidgetText(rv, it, "--") }
                setWidgetText(rv, R.id.w_rain, "点击打开晴屿天气")
                setWidgetText(rv, R.id.w_day_1, "")
                setWidgetText(rv, R.id.w_day_2, "")
                setWidgetText(rv, R.id.w_day_3, "")
                setWidgetText(rv, R.id.w_day_4, "")
                setWidgetText(rv, R.id.w_day_5, "")
                setWidgetText(rv, R.id.w_day_6, "")
            }
        }
    }

    private fun bindData(context: Context, rv: RemoteViews, kind: WidgetKind, data: WeatherData) {
        val current = data.current
        val today = data.today
        val deviceLine = if (kind == WidgetKind.FORECAST || kind == WidgetKind.FULL) {
            DeviceStatus.sample(context).widgetLine()
        } else {
            ""
        }
        val emoji = WeatherCodes.emoji(current.code, isNight(current.pubTime))
        val temp = tempText(current.temp)
        // 「›」是可见的进入 App 入口提示；城市与天气内容区域都可点击进入应用。
        val cityTitle = "${data.city.name} ›"
        val desc = buildString {
            append(current.text)
            current.feelsLike?.let { append(" · 体感 ${tempText(it)}") }
        }
        val rangeLong = if (today?.high != null && today.low != null) {
            "最高 ${today.high}° · 最低 ${today.low}°"
        } else ""
        val rangeShort = if (today?.high != null && today.low != null) {
            "${today.low}°/${today.high}°"
        } else ""
        val aqiPrefix = if (data.source == WeatherSource.OPEN_METEO) "US AQI" else "AQI"
        val aqiText = data.aqi?.let { "$aqiPrefix ${it.aqi} ${it.category}" } ?: ""
        val aqiShort = data.aqi?.let { "$aqiPrefix ${it.aqi}" } ?: ""
        val smallMeta = listOf(rangeShort, aqiShort).filter { it.isNotBlank() }.joinToString(" · ")
        val clockText = Instant.ofEpochMilli(data.updatedAt)
            .atOffset(ZoneOffset.ofTotalSeconds(data.utcOffsetSeconds))
            .format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))
        val ageMs = (System.currentTimeMillis() - data.fetchedAt).coerceAtLeast(0L)
        val stale = ageMs >= STALE_AFTER_MS
        val ageHours = (ageMs / 3_600_000L).coerceAtLeast(1L)
        val timeText = if (stale) "缓存 · ${ageHours}小时前" else "$clockText 更新"
        val compactTimeText = if (stale) "${ageHours}小时前" else clockText
        val rainText = data.minutely?.let { m ->
            m.shortDescription.ifBlank { m.description }
        }.orEmpty().ifBlank {
            if (data.source == WeatherSource.OPEN_METEO) {
                val probs = data.hourly.drop(1).take(3).mapNotNull { it.precipProb }
                val reminder = RainReminderAdvisor.findUpcoming(data)
                when {
                    reminder != null -> reminder.text
                    probs.isNotEmpty() -> "未来 3 小时降水概率最高 ${probs.max()}%"
                    else -> "暂无降水概率数据"
                }
            } else {
                "暂无短临降水提醒"
            }
        }

        when (kind) {
            WidgetKind.MINI -> {
                setWidgetText(rv, R.id.w_emoji, emoji)
                setWidgetText(rv, R.id.w_temp, temp)
                setWidgetText(rv, R.id.w_city, cityTitle)
                setWidgetText(rv, R.id.w_desc, current.text)
            }
            WidgetKind.COMPACT -> {
                setWidgetText(rv, R.id.w_emoji, emoji)
                setWidgetText(rv, R.id.w_temp, temp)
                setWidgetText(rv, R.id.w_city, cityTitle)
                setWidgetText(rv, R.id.w_desc, compactDesc(data))
                setWidgetText(rv, R.id.w_aqi, aqiShort)
                setWidgetText(rv, R.id.w_time, compactTimeText)
            }
            WidgetKind.SMALL -> {
                setWidgetText(rv, R.id.w_city, cityTitle)
                setWidgetText(rv, R.id.w_date, widgetDateLine(data))
                setWidgetText(rv, R.id.w_emoji, emoji)
                setWidgetText(rv, R.id.w_temp, temp)
                setWidgetText(rv, R.id.w_desc, current.text)
                setWidgetText(rv, R.id.w_range, smallMeta)
                setWidgetText(rv, R.id.w_day_1, compactDayLine(data.daily.getOrNull(1)))
                setWidgetText(rv, R.id.w_day_2, compactDayLine(data.daily.getOrNull(2)))
            }
            WidgetKind.LARGE -> {
                setWidgetText(rv, R.id.w_city, cityTitle)
                setWidgetText(rv, R.id.w_date, widgetDateLine(data))
                setWidgetText(rv, R.id.w_time, timeText)
                setWidgetText(rv, R.id.w_emoji, emoji)
                setWidgetText(rv, R.id.w_temp, temp)
                setWidgetText(rv, R.id.w_desc, desc)
                setWidgetText(rv, R.id.w_range, rangeLong)
                setWidgetText(rv, R.id.w_aqi, aqiText)
                bindHours(rv, data)
                setWidgetText(rv, R.id.w_day_1, compactDayLine(data.daily.getOrNull(0)))
                setWidgetText(rv, R.id.w_day_2, compactDayLine(data.daily.getOrNull(1)))
                setWidgetText(rv, R.id.w_day_3, compactDayLine(data.daily.getOrNull(2)))
            }
            WidgetKind.FORECAST -> {
                setWidgetText(rv, R.id.w_city, cityTitle)
                setWidgetText(rv, R.id.w_date, widgetDateLine(data))
                setWidgetText(rv, R.id.w_time, timeText)
                setWidgetText(rv, R.id.w_device, deviceLine)
                setWidgetText(rv, R.id.w_emoji, emoji)
                setWidgetText(rv, R.id.w_temp, temp)
                setWidgetText(rv, R.id.w_desc, desc)
                setWidgetText(rv, R.id.w_range, rangeLong)
                setWidgetText(rv, R.id.w_aqi, aqiText)
                bindHours(rv, data)
                val dayViews = intArrayOf(
                    R.id.w_day_1, R.id.w_day_2, R.id.w_day_3, R.id.w_day_4, R.id.w_day_5
                )
                for (i in dayViews.indices) {
                    setWidgetText(rv, dayViews[i], dayLine(data.daily.getOrNull(i)))
                }
            }
            WidgetKind.FULL -> {
                setWidgetText(rv, R.id.w_city, cityTitle)
                setWidgetText(rv, R.id.w_date, widgetDateLine(data))
                setWidgetText(rv, R.id.w_time, timeText)
                setWidgetText(rv, R.id.w_device, deviceLine)
                setWidgetText(rv, R.id.w_emoji, emoji)
                setWidgetText(rv, R.id.w_temp, temp)
                setWidgetText(rv, R.id.w_desc, desc)
                setWidgetText(rv, R.id.w_range, rangeLong)
                setWidgetText(rv, R.id.w_aqi, aqiText)
                bindHours(rv, data)
                setWidgetText(rv, R.id.w_rain, "☔ $rainText")
                val dayViews = intArrayOf(
                    R.id.w_day_1, R.id.w_day_2, R.id.w_day_3,
                    R.id.w_day_4, R.id.w_day_5, R.id.w_day_6
                )
                for (i in dayViews.indices) {
                    setWidgetText(rv, dayViews[i], dayLine(data.daily.getOrNull(i)))
                }
            }
        }
    }

    /** 逐小时天气：LARGE 4×2、FORECAST 4×3、FULL 4×4 都保留 4 个逐小时格子。 */
    private fun bindHours(rv: RemoteViews, data: WeatherData) {
        val cells = data.hourly.take(4).map { item ->
            val icon = WeatherCodes.emoji(item.code, isNightAt(item.hourLabel))
            val hour = if (com.qingyu.weather.i18n.I18n.isEnglish) {
                item.hourLabel.removeSuffix("时").let { h -> "$h:00" }
            } else {
                item.hourLabel
            }
            "$hour $icon\n${tempText(item.temp?.toDouble())}"
        }
        for (i in hourIds.indices) {
            setWidgetText(rv, hourIds[i], cells.getOrElse(i) { "--" })
        }
    }

    private fun compactDesc(data: WeatherData): String {
        val tomorrow = data.daily.getOrNull(1) ?: return data.current.text
        val detail = if (tomorrow.low != null && tomorrow.high != null) {
            "明天 ${tomorrow.low}°/${tomorrow.high}°"
        } else {
            "明天 ${tomorrow.textDay}"
        }
        return "${data.current.text} · $detail"
    }

    private fun compactDayLine(d: DailyItem?): String {
        if (d == null) return "--"
        val icon = WeatherCodes.emoji(d.codeDay)
        val range = if (d.low != null && d.high != null) "${d.low}°/${d.high}°" else "--"
        val wd = com.qingyu.weather.i18n.I18n.formatWeekday(d.weekdayLabel)
        return "$wd $icon $range"
    }

    private fun dayLine(d: DailyItem?): String {
        if (d == null) return ""
        val icon = WeatherCodes.emoji(d.codeDay)
        val range = if (d.high != null && d.low != null) "${d.low}° / ${d.high}°" else "--"
        val wd = com.qingyu.weather.i18n.I18n.formatWeekday(d.weekdayLabel)
        val desc = com.qingyu.weather.i18n.I18n.tr(d.textDay)
        return "$wd  $icon $desc  $range"
    }

    private fun applyStyle(
        rv: RemoteViews,
        kind: WidgetKind,
        style: WidgetStyle,
        opacity: WidgetOpacity = WidgetOpacity.FULL,
        stale: Boolean = false
    ) {
        val title = c(style.title)
        val desc = c(style.desc)
        val secondary = c(style.secondary)
        val muted = c(style.muted)
        val aqi = c(style.aqi)
        val rain = c(style.rain)
        val hour = c(style.hour)
        val day = c(style.day)
        val refresh = c(style.refresh)

        rv.setInt(R.id.w_root, "setBackgroundResource", opacity.backgroundRes(style))

        // 所有尺寸共有的控件
        rv.setTextColor(R.id.w_city, title)
        rv.setTextColor(R.id.w_temp, title)
        rv.setTextColor(R.id.w_desc, desc)
        rv.setTextColor(R.id.w_refresh, refresh)
        rv.setTextColor(R.id.w_style, secondary)
        rv.setInt(R.id.w_refresh, "setBackgroundResource", style.buttonBgRes)
        rv.setInt(R.id.w_style, "setBackgroundResource", style.buttonBgRes)
        if (kind != WidgetKind.MINI) {
            rv.setTextColor(R.id.w_font, secondary)
            rv.setInt(R.id.w_font, "setBackgroundResource", style.buttonBgRes)
        }

        when (kind) {
            WidgetKind.MINI -> Unit
            WidgetKind.COMPACT -> {
                rv.setTextColor(R.id.w_aqi, aqi)
                rv.setTextColor(R.id.w_time, muted)
            }
            WidgetKind.SMALL -> {
                rv.setTextColor(R.id.w_date, muted)
                rv.setTextColor(R.id.w_range, secondary)
                rv.setTextColor(R.id.w_day_1, day)
                rv.setTextColor(R.id.w_day_2, day)
                rv.setInt(R.id.w_divider_1, "setBackgroundResource", style.dividerBgRes)
            }
            WidgetKind.LARGE -> {
                rv.setTextColor(R.id.w_date, muted)
                rv.setTextColor(R.id.w_time, muted)
                rv.setTextColor(R.id.w_aqi, aqi)
                rv.setTextColor(R.id.w_range, secondary)
                hourIds.forEach { rv.setTextColor(it, hour) }
                intArrayOf(R.id.w_day_1, R.id.w_day_2, R.id.w_day_3)
                    .forEach { rv.setTextColor(it, day) }
                rv.setInt(R.id.w_divider_1, "setBackgroundResource", style.dividerBgRes)
            }
            WidgetKind.FORECAST -> {
                rv.setTextColor(R.id.w_date, muted)
                rv.setTextColor(R.id.w_time, muted)
                rv.setTextColor(R.id.w_device, muted)
                rv.setTextColor(R.id.w_aqi, aqi)
                rv.setTextColor(R.id.w_range, secondary)
                hourIds.forEach { rv.setTextColor(it, hour) }
                intArrayOf(
                    R.id.w_day_1, R.id.w_day_2, R.id.w_day_3, R.id.w_day_4, R.id.w_day_5
                ).forEach { rv.setTextColor(it, day) }
                rv.setInt(R.id.w_divider_1, "setBackgroundResource", style.dividerBgRes)
            }
            WidgetKind.FULL -> {
                rv.setTextColor(R.id.w_date, muted)
                rv.setTextColor(R.id.w_time, muted)
                rv.setTextColor(R.id.w_device, muted)
                rv.setTextColor(R.id.w_aqi, aqi)
                rv.setTextColor(R.id.w_range, secondary)
                rv.setTextColor(R.id.w_rain, rain)
                hourIds.forEach { rv.setTextColor(it, hour) }
                intArrayOf(
                    R.id.w_day_1, R.id.w_day_2, R.id.w_day_3,
                    R.id.w_day_4, R.id.w_day_5, R.id.w_day_6
                ).forEach { rv.setTextColor(it, day) }
                rv.setInt(R.id.w_divider_1, "setBackgroundResource", style.dividerBgRes)
            }
        }
        if (stale && kind != WidgetKind.MINI && kind != WidgetKind.SMALL) {
            val staleColor = if (style.darkBackground) "#FFB4AB" else "#B3261E"
            rv.setTextColor(R.id.w_time, c(staleColor))
        }
    }

    private fun c(hex: String): Int = Color.parseColor(hex)

    private fun weekdayCn(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "周一"
        DayOfWeek.TUESDAY -> "周二"
        DayOfWeek.WEDNESDAY -> "周三"
        DayOfWeek.THURSDAY -> "周四"
        DayOfWeek.FRIDAY -> "周五"
        DayOfWeek.SATURDAY -> "周六"
        DayOfWeek.SUNDAY -> "周日"
    }

    private fun todayDateLine(): String {
        val today = LocalDate.now()
        return LunarCalendar.widgetDateLine(today, weekdayCn(today.dayOfWeek))
    }

    private fun widgetDateLine(data: WeatherData): String {
        val today = Instant.now()
            .atOffset(ZoneOffset.ofTotalSeconds(data.utcOffsetSeconds))
            .toLocalDate()
        return LunarCalendar.widgetDateLine(today, weekdayCn(today.dayOfWeek))
    }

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

    /** 所有组件文本写入统一走语言翻译，默认中文时等价于原文。 */
    private fun setWidgetText(rv: RemoteViews, id: Int, text: CharSequence?) {
        rv.setTextViewText(id, com.qingyu.weather.i18n.I18n.tr(text?.toString() ?: ""))
    }
}
