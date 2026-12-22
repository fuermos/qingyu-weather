package com.qingyu.weather.data

import android.content.Context

class WeatherRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("weather_store", Context.MODE_PRIVATE)
    private val settings = appContext.getSharedPreferences("app_settings", Context.MODE_PRIVATE)

    // ---------- Cities ----------

    fun getCities(): List<City> = City.listFromJson(prefs.getString(KEY_CITIES, "[]"))

    fun saveCities(cities: List<City>) {
        prefs.edit().putString(KEY_CITIES, City.listToJson(cities)).apply()
    }

    fun addCity(city: City): List<City> {
        val current = getCities().toMutableList()
        val index = current.indexOfFirst { it.id == city.id }
        if (index >= 0) {
            current[index] = city
        } else {
            current.add(city)
        }
        saveCities(current)
        return current
    }

    fun removeCity(cityId: String): List<City> {
        val current = getCities().filterNot { it.id == cityId }
        saveCities(current)
        if (getActiveCityId() == cityId) {
            setActiveCityId(current.firstOrNull()?.id)
        }
        prefs.edit()
            .remove(rawKey(cityId))
            .remove(fetchedKey(cityId))
            .apply()
        return current
    }

    fun getActiveCityId(): String? = prefs.getString(KEY_ACTIVE_CITY, null)

    fun setActiveCityId(cityId: String?) {
        prefs.edit().apply {
            if (cityId == null) remove(KEY_ACTIVE_CITY) else putString(KEY_ACTIVE_CITY, cityId)
        }.apply()
    }

    fun getActiveCity(): City? {
        val cities = getCities()
        val id = getActiveCityId()
        return cities.firstOrNull { it.id == id } ?: cities.firstOrNull()
    }

    fun getCity(cityId: String): City? = getCities().firstOrNull { it.id == cityId }

    // ---------- Cached weather ----------

    fun saveWeather(cityId: String, fetch: WeatherFetch) {
        prefs.edit()
            .putString(rawKey(cityId), fetch.raw)
            .putLong(fetchedKey(cityId), fetch.data.fetchedAt)
            .apply()
    }

    fun getCachedWeather(city: City): WeatherData? {
        val raw = prefs.getString(rawKey(city.id), null) ?: return null
        val fetchedAt = prefs.getLong(fetchedKey(city.id), System.currentTimeMillis())
        return WeatherProvider.parseCached(getDataSource(), city, raw, fetchedAt)
    }

    fun getCachedWeather(cityId: String): WeatherData? {
        val city = getCity(cityId) ?: return null
        return getCachedWeather(city)
    }

    suspend fun refreshWeather(city: City): WeatherData {
        val fetch = WeatherProvider.fetchWeather(city, getDataSource(), getTimeZoneMode())
        saveWeather(city.id, fetch)
        return fetch.data
    }

    // ---------- Widgets ----------

    fun getWidgetCityId(widgetId: Int): String? = prefs.getString(widgetKey(widgetId), null)

    fun setWidgetCityId(widgetId: Int, cityId: String) {
        prefs.edit().putString(widgetKey(widgetId), cityId).apply()
    }

    fun removeWidget(widgetId: Int) {
        prefs.edit().remove(widgetKey(widgetId)).apply()
    }

    fun getWidgetCityIds(): Set<String> {
        val mapped = prefs.all.mapNotNull { (key, value) ->
            if (key.startsWith(KEY_WIDGET_PREFIX) && value is String && value.isNotBlank()) value else null
        }.toSet()
        val active = getActiveCityId()
        return if (active != null) mapped + active else mapped
    }

    // ---------- Settings ----------

    fun getDataSource(): WeatherSource =
        WeatherSource.fromId(settings.getString(KEY_DATA_SOURCE, WeatherSource.OPEN_METEO.id))

    fun setDataSource(source: WeatherSource) {
        settings.edit().putString(KEY_DATA_SOURCE, source.id).apply()
    }

    fun getTimeZoneMode(): TimeZoneMode =
        TimeZoneMode.fromId(settings.getString(KEY_TIMEZONE_MODE, TimeZoneMode.CHINA.id))

    fun setTimeZoneMode(mode: TimeZoneMode) {
        settings.edit().putString(KEY_TIMEZONE_MODE, mode.id).apply()
    }

    fun getThemeMode(): String = settings.getString(KEY_THEME_MODE, "system") ?: "system"

    fun setThemeMode(mode: String) {
        settings.edit().putString(KEY_THEME_MODE, mode).apply()
    }

    /** Minutes between background refreshes; 0 means manual only. */
    fun getRefreshMinutes(): Int = settings.getInt(KEY_REFRESH_MINUTES, 60)

    fun setRefreshMinutes(minutes: Int) {
        settings.edit().putInt(KEY_REFRESH_MINUTES, minutes).apply()
    }

    /** 气象预警通知开关；旧版单一开关作为默认值迁移。 */
    fun getNotifyAlertsEnabled(): Boolean =
        settings.getBoolean(KEY_NOTIFY_ALERTS, legacyNotifyEnabled())

    fun setNotifyAlertsEnabled(enabled: Boolean) {
        settings.edit().putBoolean(KEY_NOTIFY_ALERTS, enabled).apply()
    }

    /** 降雨/降雪提醒开关；旧版单一开关作为默认值迁移。 */
    fun getNotifyRainEnabled(): Boolean =
        settings.getBoolean(KEY_NOTIFY_RAIN, legacyNotifyEnabled())

    fun setNotifyRainEnabled(enabled: Boolean) {
        settings.edit().putBoolean(KEY_NOTIFY_RAIN, enabled).apply()
    }

    private fun legacyNotifyEnabled(): Boolean = settings.getBoolean(KEY_NOTIFY_ENABLED, true)

    /** 应用内字体大小档位 id，见 AppFontSize。 */
    fun getAppFontSize(): String = settings.getString(KEY_APP_FONT_SIZE, FONT_SIZE_STANDARD) ?: FONT_SIZE_STANDARD

    fun setAppFontSize(id: String) {
        settings.edit().putString(KEY_APP_FONT_SIZE, id).apply()
    }

    /** 桌面小组件字体大小档位 id（全局），见 WidgetFontSize。 */
    fun getWidgetFontSize(): String = settings.getString(KEY_WIDGET_FONT_SIZE, FONT_SIZE_STANDARD) ?: FONT_SIZE_STANDARD

    fun setWidgetFontSize(id: String) {
        settings.edit().putString(KEY_WIDGET_FONT_SIZE, id).apply()
    }

    // ---------- Widget style & font ----------

    /** 组件配色风格 id，见 [com.qingyu.weather.widget.WidgetStyle]。 */
    fun getWidgetStyle(widgetId: Int): String =
        prefs.getString(styleKey(widgetId), STYLE_DARK) ?: STYLE_DARK

    fun setWidgetStyle(widgetId: Int, style: String) {
        prefs.edit().putString(styleKey(widgetId), style).apply()
    }

    fun removeWidgetStyle(widgetId: Int) {
        prefs.edit().remove(styleKey(widgetId)).apply()
    }

    /** 组件字体 id，见 [com.qingyu.weather.widget.WidgetFont]。 */
    fun getWidgetFont(widgetId: Int): String =
        prefs.getString(fontKey(widgetId), FONT_SYSTEM) ?: FONT_SYSTEM

    fun setWidgetFont(widgetId: Int, font: String) {
        prefs.edit().putString(fontKey(widgetId), font).apply()
    }

    fun removeWidgetFont(widgetId: Int) {
        prefs.edit().remove(fontKey(widgetId)).apply()
    }

    // ---------- Keys ----------

    private fun rawKey(cityId: String) = "raw_$cityId"

    private fun fetchedKey(cityId: String) = "fetched_$cityId"

    private fun widgetKey(widgetId: Int) = "$KEY_WIDGET_PREFIX$widgetId"

    private fun styleKey(widgetId: Int) = "$KEY_WIDGET_STYLE_PREFIX$widgetId"

    private fun fontKey(widgetId: Int) = "$KEY_WIDGET_FONT_PREFIX$widgetId"

    companion object {
        private const val KEY_CITIES = "cities"
        private const val KEY_ACTIVE_CITY = "active_city_id"
        private const val KEY_WIDGET_PREFIX = "widget_city_"
        private const val KEY_WIDGET_STYLE_PREFIX = "widget_style_"
        private const val KEY_WIDGET_FONT_PREFIX = "widget_font_"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DATA_SOURCE = "data_source"
        private const val KEY_TIMEZONE_MODE = "timezone_mode"
        private const val KEY_REFRESH_MINUTES = "refresh_minutes"
        private const val KEY_NOTIFY_ENABLED = "notify_enabled"
        private const val KEY_NOTIFY_ALERTS = "notify_alerts_enabled"
        private const val KEY_NOTIFY_RAIN = "notify_rain_enabled"
        private const val KEY_APP_FONT_SIZE = "app_font_size"
        private const val KEY_WIDGET_FONT_SIZE = "widget_font_size"
        const val STYLE_DARK = "dark"
        const val STYLE_LIGHT = "light"
        const val FONT_SYSTEM = "system"
        const val FONT_SIZE_STANDARD = "standard"
    }
}