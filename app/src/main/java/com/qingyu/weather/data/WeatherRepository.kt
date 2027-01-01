package com.qingyu.weather.data

import android.content.Context
import com.qingyu.weather.tts.EdgeTtsOptions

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
            current[index] = CityDisplayName.mergeForExisting(current[index], city)
        } else {
            current.add(city)
        }
        saveCities(current)
        return current
    }

    /** 重命名已保存城市：仅修改显示名，id、坐标与 locationKey 保持不变。 */
    fun renameCity(cityId: String, newName: String): City? {
        val current = getCities().toMutableList()
        val index = current.indexOfFirst { it.id == cityId }
        if (index < 0) return null
        val updated = CityDisplayName.renamed(current[index], newName) ?: return null
        if (updated != current[index]) {
            current[index] = updated
            saveCities(current)
        }
        return updated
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

    /** 导出当前城市与设置快照；不包含任何天气缓存或组件实例绑定。 */
    fun getBackupSettings(): BackupSettings = BackupSettings(
        dataSource = getDataSource().id,
        timeZoneMode = getTimeZoneMode().id,
        appSkin = getAppSkin(),
        language = getLanguage(),
        refreshMinutes = getRefreshMinutes(),
        appFontSize = getAppFontSize(),
        widgetFontSize = getWidgetFontSize(),
        widgetOpacity = getWidgetOpacity(),
        widgetDefaultStyle = getWidgetDefaultStyle(),
        widgetDefaultFont = getWidgetDefaultFont(),
        notifyAlertsEnabled = getNotifyAlertsEnabled(),
        notifyRainEnabled = getNotifyRainEnabled(),
        notifyChangeEnabled = getNotifyChangeEnabled(),
        alertMinLevel = getAlertMinLevel(),
        alertTypes = getAlertTypes(),
        rainProbThreshold = getRainProbThreshold(),
        changeTempThreshold = getChangeTempThreshold(),
        changePrecipThreshold = getChangePrecipThreshold(),
        voiceAlertsEnabled = getVoiceAlertsEnabled(),
        ttsEngine = getTtsEngine(),
        ttsVoice = getTtsVoice(),
        ttsMiliVoice = getTtsMiliVoice(),
        alarmEnabled = getAlarmEnabled(),
        alarmHour = getAlarmHour(),
        alarmMinute = getAlarmMinute(),
        alarmRepeat = getAlarmRepeat(),
        earthquakeEnabled = getEarthquakeEnabled(),
        earthquakeMinMag = getEarthquakeMinMagnitude(),
        earthquakeMaxDistanceKm = getEarthquakeMaxDistanceKm(),
        stepSyncEnabled = getStepSyncEnabled(),
        stepSyncHost = getStepSyncHost()
    )

    /**
     * 恢复备份时整体替换城市列表并清空旧天气缓存，避免旧数据源/旧城市缓存串入；
     * 同时移除已不存在的城市对应的桌面组件绑定，保留仍存在城市的组件配色/字体设置。
     */
    fun replaceCitiesForRestore(cities: List<City>, activeCityId: String?) {
        val cityIds = cities.map { it.id }.toSet()
        val editor = prefs.edit()
            .putString(KEY_CITIES, City.listToJson(cities))
        if (activeCityId.isNullOrBlank()) {
            editor.remove(KEY_ACTIVE_CITY)
        } else {
            editor.putString(KEY_ACTIVE_CITY, activeCityId)
        }
        prefs.all.forEach { (key, value) ->
            when {
                key.startsWith("raw_") || key.startsWith("fetched_") -> editor.remove(key)
                key.startsWith(KEY_WIDGET_PREFIX) && value is String && value.isNotBlank() && value !in cityIds ->
                    editor.remove(key)
            }
        }
        editor.apply()
    }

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

    /** App 皮肤 id（见 AppSkin）；旧版本只有 theme_mode，按深浅映射到深色玻璃/浅色卡片。 */
    fun getAppSkin(): String {
        val saved = settings.getString(KEY_APP_SKIN, null)
        if (!saved.isNullOrBlank()) return saved
        return when (getThemeMode()) {
            "light" -> "light_card"
            "dark" -> "dark_glass"
            else -> "system"
        }
    }

    fun setAppSkin(id: String) {
        val legacy = when (id) {
            "system" -> "system"
            "dark_glass", "deep_sea", "cyber_neon", "forest_adventure", "epic_rune" -> "dark"
            else -> "light"
        }
        settings.edit()
            .putString(KEY_APP_SKIN, id)
            .putString(KEY_THEME_MODE, legacy)
            .apply()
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

    /** 一天中天气突变提醒开关。 */
    fun getNotifyChangeEnabled(): Boolean =
        settings.getBoolean(KEY_NOTIFY_CHANGE, legacyNotifyEnabled())

    fun setNotifyChangeEnabled(enabled: Boolean) {
        settings.edit().putBoolean(KEY_NOTIFY_CHANGE, enabled).apply()
    }

    /** 极端天气预警最低等级：blue / yellow / orange / red，默认橙色。 */
    fun getAlertMinLevel(): String =
        AlertPolicy.normalizeLevel(settings.getString(KEY_ALERT_MIN_LEVEL, "orange"))

    fun setAlertMinLevel(level: String) {
        settings.edit().putString(KEY_ALERT_MIN_LEVEL, AlertPolicy.normalizeLevel(level)).apply()
    }

    /** 选中的极端天气类型；空集合表示全部类型。 */
    fun getAlertTypes(): Set<String> {
        val raw = settings.getString(KEY_ALERT_TYPES, "") ?: ""
        return raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun setAlertTypes(types: Set<String>) {
        settings.edit().putString(KEY_ALERT_TYPES, types.sorted().joinToString(",")).apply()
    }

    /** Open-Meteo 未来 3 小时降水概率提醒阈值（40–90，步进 10）。 */
    fun getRainProbThreshold(): Int =
        settings.getInt(KEY_RAIN_PROB_THRESHOLD, 60).coerceIn(40, 90)

    fun setRainProbThreshold(value: Int) {
        settings.edit().putInt(KEY_RAIN_PROB_THRESHOLD, value.coerceIn(40, 90)).apply()
    }

    fun getChangeTempThreshold(): Int =
        settings.getInt(KEY_CHANGE_TEMP_THRESHOLD, WeatherChangeAdvisor.DEFAULT_TEMP_DELTA)
            .coerceIn(4, 10)

    fun setChangeTempThreshold(value: Int) {
        settings.edit().putInt(KEY_CHANGE_TEMP_THRESHOLD, value.coerceIn(4, 10)).apply()
    }

    fun getChangePrecipThreshold(): Int =
        settings.getInt(KEY_CHANGE_PRECIP_THRESHOLD, WeatherChangeAdvisor.DEFAULT_PRECIP_JUMP)
            .coerceIn(30, 60)

    fun setChangePrecipThreshold(value: Int) {
        settings.edit().putInt(KEY_CHANGE_PRECIP_THRESHOLD, value.coerceIn(30, 60)).apply()
    }

    /** 极端预警、地震速报的语音播报总开关（天气闹钟始终语音）。 */
    fun getVoiceAlertsEnabled(): Boolean = settings.getBoolean(KEY_VOICE_ALERTS, true)

    fun setVoiceAlertsEnabled(enabled: Boolean) {
        settings.edit().putBoolean(KEY_VOICE_ALERTS, enabled).apply()
    }

    /** 语音引擎：system、mili（内置离线精修）或 edge。 */
    fun getTtsEngine(): String =
        EdgeTtsOptions.normalizeEngine(settings.getString(KEY_TTS_ENGINE, EdgeTtsOptions.ENGINE_SYSTEM))

    fun setTtsEngine(engine: String) {
        settings.edit().putString(KEY_TTS_ENGINE, EdgeTtsOptions.normalizeEngine(engine)).apply()
    }

    fun getTtsVoice(): String =
        settings.getString(KEY_TTS_VOICE, "zh-CN-XiaoxiaoNeural") ?: "zh-CN-XiaoxiaoNeural"

    fun setTtsVoice(voice: String) {
        settings.edit().putString(KEY_TTS_VOICE, voice).apply()
    }

    fun getTtsMiliVoice(): String =
        EdgeTtsOptions.normalizeMiliVoice(settings.getString(KEY_TTS_MILI_VOICE, EdgeTtsOptions.DEFAULT_MILI_VOICE))

    fun setTtsMiliVoice(voice: String) {
        settings.edit().putString(KEY_TTS_MILI_VOICE, EdgeTtsOptions.normalizeMiliVoice(voice)).apply()
    }

    // ---------- Weather alarm ----------

    fun getAlarmEnabled(): Boolean = settings.getBoolean(KEY_ALARM_ENABLED, false)

    fun setAlarmEnabled(enabled: Boolean) {
        settings.edit().putBoolean(KEY_ALARM_ENABLED, enabled).apply()
    }

    fun getAlarmHour(): Int = settings.getInt(KEY_ALARM_HOUR, 7).coerceIn(0, 23)

    fun getAlarmMinute(): Int = settings.getInt(KEY_ALARM_MINUTE, 0).coerceIn(0, 59)

    fun setAlarmTime(hour: Int, minute: Int) {
        settings.edit()
            .putInt(KEY_ALARM_HOUR, hour.coerceIn(0, 23))
            .putInt(KEY_ALARM_MINUTE, minute.coerceIn(0, 59))
            .apply()
    }

    /** 重复模式：daily / weekdays / weekend。 */
    fun getAlarmRepeat(): String =
        settings.getString(KEY_ALARM_REPEAT, "daily")?.takeIf {
            it == "daily" || it == "weekdays" || it == "weekend"
        } ?: "daily"

    fun setAlarmRepeat(repeat: String) {
        settings.edit().putString(KEY_ALARM_REPEAT, repeat).apply()
    }

    /** 记录最近一次由 AlarmManager 预约的触发时间（毫秒），用于识别系统/OEM 提前触发。 */
    fun getAlarmScheduledAt(): Long = settings.getLong(KEY_ALARM_SCHEDULED_AT, 0L)

    fun setAlarmScheduledAt(triggerAt: Long) {
        settings.edit().putLong(KEY_ALARM_SCHEDULED_AT, triggerAt.coerceAtLeast(0L)).apply()
    }

    // ---------- Earthquake (USGS, default off) ----------

    fun getEarthquakeEnabled(): Boolean = settings.getBoolean(KEY_EQ_ENABLED, false)

    fun setEarthquakeEnabled(enabled: Boolean) {
        settings.edit().putBoolean(KEY_EQ_ENABLED, enabled).apply()
    }

    fun getEarthquakeMinMagnitude(): Float =
        settings.getFloat(KEY_EQ_MIN_MAG, 5.0f).coerceIn(4.0f, 7.0f)

    fun setEarthquakeMinMagnitude(value: Float) {
        settings.edit().putFloat(KEY_EQ_MIN_MAG, value.coerceIn(4.0f, 7.0f)).apply()
    }

    fun getEarthquakeMaxDistanceKm(): Int =
        settings.getInt(KEY_EQ_MAX_DIST, 500).coerceIn(100, 1000)

    fun setEarthquakeMaxDistanceKm(value: Int) {
        settings.edit().putInt(KEY_EQ_MAX_DIST, value.coerceIn(100, 1000)).apply()
    }

    private fun legacyNotifyEnabled(): Boolean = settings.getBoolean(KEY_NOTIFY_ENABLED, true)

    /** 应用语言 id：zh（默认）/ en。 */
    fun getLanguage(): String {
        val saved = settings.getString(KEY_LANGUAGE, null)
        return com.qingyu.weather.i18n.AppLanguage.normalize(saved)
    }

    fun setLanguage(id: String) {
        settings.edit().putString(KEY_LANGUAGE, com.qingyu.weather.i18n.AppLanguage.normalize(id)).apply()
    }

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

    /** 桌面小组件背景透明度 id（全局），见 WidgetOpacity。 */
    fun getWidgetOpacity(): String = settings.getString(KEY_WIDGET_OPACITY, "100") ?: "100"

    fun setWidgetOpacity(id: String) {
        settings.edit().putString(KEY_WIDGET_OPACITY, id).apply()
    }

    // ---------- Widget style & font ----------

    /** 新添加组件的默认配色（面板里选中的预览项），未单独配置的组件也回落到这里。 */
    fun getWidgetDefaultStyle(): String =
        settings.getString(KEY_WIDGET_DEFAULT_STYLE, STYLE_DARK) ?: STYLE_DARK

    fun setWidgetDefaultStyle(style: String) {
        settings.edit().putString(KEY_WIDGET_DEFAULT_STYLE, style).apply()
    }

    /** 新添加组件的默认字体（面板里选中的预览项），未单独配置的组件也回落到这里。 */
    fun getWidgetDefaultFont(): String =
        settings.getString(KEY_WIDGET_DEFAULT_FONT, FONT_SYSTEM) ?: FONT_SYSTEM

    fun setWidgetDefaultFont(font: String) {
        settings.edit().putString(KEY_WIDGET_DEFAULT_FONT, font).apply()
    }

    /** 组件配色风格 id，见 [com.qingyu.weather.widget.WidgetStyle]。 */
    fun getWidgetStyle(widgetId: Int): String =
        prefs.getString(styleKey(widgetId), null)?.takeIf { it.isNotBlank() } ?: getWidgetDefaultStyle()

    fun setWidgetStyle(widgetId: Int, style: String) {
        prefs.edit().putString(styleKey(widgetId), style).apply()
    }

    fun removeWidgetStyle(widgetId: Int) {
        prefs.edit().remove(styleKey(widgetId)).apply()
    }

    /** 组件字体 id，见 [com.qingyu.weather.widget.WidgetFont]。 */
    fun getWidgetFont(widgetId: Int): String =
        prefs.getString(fontKey(widgetId), null)?.takeIf { it.isNotBlank() } ?: getWidgetDefaultFont()

    fun setWidgetFont(widgetId: Int, font: String) {
        prefs.edit().putString(fontKey(widgetId), font).apply()
    }

    fun removeWidgetFont(widgetId: Int) {
        prefs.edit().remove(fontKey(widgetId)).apply()
    }

    /** 桌面计步同步开关。 */
    fun getStepSyncEnabled(): Boolean = settings.getBoolean(KEY_STEP_SYNC_ENABLED, false)

    fun setStepSyncEnabled(enabled: Boolean) {
        settings.edit().putBoolean(KEY_STEP_SYNC_ENABLED, enabled).apply()
    }

    /** 桌面组件地址，例如 192.168.0.14:8765。 */
    fun getStepSyncHost(): String = settings.getString(KEY_STEP_SYNC_HOST, "") ?: ""

    fun setStepSyncHost(host: String) {
        settings.edit().putString(KEY_STEP_SYNC_HOST, host.trim()).apply()
    }

    fun getStepSyncStatus(): String = settings.getString(KEY_STEP_SYNC_STATUS, "") ?: ""

    fun setStepSyncStatus(status: String) {
        settings.edit().putString(KEY_STEP_SYNC_STATUS, status).apply()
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
        private const val KEY_WIDGET_DEFAULT_STYLE = "widget_default_style"
        private const val KEY_WIDGET_DEFAULT_FONT = "widget_default_font"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_APP_SKIN = "app_skin"
        private const val KEY_DATA_SOURCE = "data_source"
        private const val KEY_TIMEZONE_MODE = "timezone_mode"
        private const val KEY_REFRESH_MINUTES = "refresh_minutes"
        private const val KEY_NOTIFY_ENABLED = "notify_enabled"
        private const val KEY_NOTIFY_ALERTS = "notify_alerts_enabled"
        private const val KEY_NOTIFY_RAIN = "notify_rain_enabled"
        private const val KEY_NOTIFY_CHANGE = "notify_change_enabled"
        private const val KEY_ALERT_MIN_LEVEL = "alert_min_level"
        private const val KEY_ALERT_TYPES = "alert_types"
        private const val KEY_RAIN_PROB_THRESHOLD = "rain_prob_threshold"
        private const val KEY_CHANGE_TEMP_THRESHOLD = "change_temp_threshold"
        private const val KEY_CHANGE_PRECIP_THRESHOLD = "change_precip_threshold"
        private const val KEY_VOICE_ALERTS = "voice_alerts_enabled"
        private const val KEY_TTS_ENGINE = "tts_engine"
        private const val KEY_TTS_VOICE = "tts_voice"
        private const val KEY_TTS_MILI_VOICE = "tts_mili_voice"
        private const val KEY_ALARM_ENABLED = "alarm_enabled"
        private const val KEY_ALARM_HOUR = "alarm_hour"
        private const val KEY_ALARM_MINUTE = "alarm_minute"
        private const val KEY_ALARM_REPEAT = "alarm_repeat"
        private const val KEY_ALARM_SCHEDULED_AT = "alarm_scheduled_at"
        private const val KEY_EQ_ENABLED = "earthquake_enabled"
        private const val KEY_EQ_MIN_MAG = "earthquake_min_mag"
        private const val KEY_EQ_MAX_DIST = "earthquake_max_distance_km"
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_APP_FONT_SIZE = "app_font_size"
        private const val KEY_WIDGET_FONT_SIZE = "widget_font_size"
        private const val KEY_WIDGET_OPACITY = "widget_opacity"
        private const val KEY_STEP_SYNC_ENABLED = "step_sync_enabled"
        private const val KEY_STEP_SYNC_HOST = "step_sync_host"
        private const val KEY_STEP_SYNC_STATUS = "step_sync_status"
        const val STYLE_DARK = "dark"
        const val STYLE_LIGHT = "light"
        const val FONT_SYSTEM = "system"
        const val FONT_SIZE_STANDARD = "standard"
    }
}