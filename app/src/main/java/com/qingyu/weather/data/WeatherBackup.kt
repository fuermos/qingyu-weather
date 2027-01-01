package com.qingyu.weather.data

import org.json.JSONArray
import org.json.JSONObject

/** 可随本地备份导出/恢复的设置快照（不包含天气缓存、地震去重状态和组件实例绑定）。 */
data class BackupSettings(
    val dataSource: String = WeatherSource.OPEN_METEO.id,
    val timeZoneMode: String = TimeZoneMode.CHINA.id,
    val appSkin: String = "system",
    val language: String = "zh",
    val refreshMinutes: Int = 60,
    val appFontSize: String = "standard",
    val widgetFontSize: String = "standard",
    val widgetOpacity: String = "100",
    val widgetDefaultStyle: String = WeatherRepository.STYLE_DARK,
    val widgetDefaultFont: String = WeatherRepository.FONT_SYSTEM,
    val notifyAlertsEnabled: Boolean = true,
    val notifyRainEnabled: Boolean = true,
    val notifyChangeEnabled: Boolean = true,
    val alertMinLevel: String = "orange",
    val alertTypes: Set<String> = emptySet(),
    val rainProbThreshold: Int = 60,
    val changeTempThreshold: Int = 6,
    val changePrecipThreshold: Int = 40,
    val voiceAlertsEnabled: Boolean = true,
    val ttsEngine: String = "system",
    val ttsVoice: String = "zh-CN-XiaoxiaoNeural",
    val ttsMiliVoice: String = "suqing",
    val alarmEnabled: Boolean = false,
    val alarmHour: Int = 7,
    val alarmMinute: Int = 0,
    val alarmRepeat: String = "daily",
    val earthquakeEnabled: Boolean = false,
    val earthquakeMinMag: Float = 5.0f,
    val earthquakeMaxDistanceKm: Int = 500,
    val stepSyncEnabled: Boolean = false,
    val stepSyncHost: String = ""
)

/** 晴屿天气本地备份文件的完整内容。 */
data class WeatherBackupData(
    val appVersion: String,
    val exportedAt: Long,
    val cities: List<City>,
    val activeCityId: String?,
    val settings: BackupSettings = BackupSettings()
)

/**
 * 本地备份 JSON 编解码：
 * - 文件只包含城市与用户设置，不包含天气缓存、账号或任何密钥；
 * - 写入时带固定 format 与 schema 版本，导入时严格校验结构，未知的新版本拒绝导入。
 */
object WeatherBackupCodec {
    const val FORMAT = "qingyu-weather-backup"
    const val SCHEMA_VERSION = 1
    const val MAX_FILE_BYTES = 512 * 1024

    fun encode(data: WeatherBackupData): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("schema", SCHEMA_VERSION)
        root.put("appVersion", data.appVersion)
        root.put("exportedAt", data.exportedAt)
        val cities = JSONArray()
        data.cities.forEach { cities.put(it.toJson()) }
        root.put("cities", cities)
        if (data.activeCityId.isNullOrBlank()) {
            root.put("activeCityId", JSONObject.NULL)
        } else {
            root.put("activeCityId", data.activeCityId)
        }
        root.put("settings", settingsToJson(data.settings))
        return root.toString(2)
    }

    fun parse(raw: String): WeatherBackupData {
        if (raw.toByteArray(Charsets.UTF_8).size > MAX_FILE_BYTES) {
            throw IllegalArgumentException("备份文件过大，请选择 512KB 以内的文件")
        }
        val root = try {
            JSONObject(raw)
        } catch (_: Exception) {
            throw IllegalArgumentException("这不是有效的 JSON 备份文件")
        }
        if (!root.has("format") || root.isNull("format") || root.optString("format") != FORMAT) {
            throw IllegalArgumentException("不是晴屿天气备份文件")
        }
        if (!root.has("schema") || root.isNull("schema")) {
            throw IllegalArgumentException("备份文件缺少版本信息")
        }
        val schema = root.optInt("schema", 0)
        if (schema <= 0) {
            throw IllegalArgumentException("备份文件缺少版本信息")
        }
        if (schema > SCHEMA_VERSION) {
            throw IllegalArgumentException("备份文件版本过新，请先升级晴屿天气")
        }

        val cityArray = root.optJSONArray("cities")
            ?: throw IllegalArgumentException("备份文件缺少城市数据")
        val cities = ArrayList<City>(cityArray.length())
        val ids = HashSet<String>()
        for (i in 0 until cityArray.length()) {
            val obj = cityArray.optJSONObject(i)
                ?: throw IllegalArgumentException("备份文件中的城市数据格式不正确")
            val id = obj.optString("id").trim()
            val name = obj.optString("name").trim()
            val locationKey = obj.optString("locationKey").trim()
            if (id.isBlank() || name.isBlank() || locationKey.isBlank() ||
                !obj.has("lat") || !obj.has("lon") || obj.isNull("lat") || obj.isNull("lon")) {
                throw IllegalArgumentException("备份文件中的城市数据不完整")
            }
            val lat = obj.optDouble("lat", Double.NaN)
            val lon = obj.optDouble("lon", Double.NaN)
            if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
                throw IllegalArgumentException("备份文件中的城市数据格式不正确")
            }
            if (!ids.add(id)) {
                throw IllegalArgumentException("备份文件中存在重复城市")
            }
            cities.add(
                City(
                    id = id,
                    name = name,
                    affiliation = obj.optString("affiliation", "").trim(),
                    lat = lat,
                    lon = lon,
                    locationKey = locationKey
                )
            )
        }
        if (cities.isEmpty()) {
            throw IllegalArgumentException("备份文件中没有城市数据")
        }

        val rawActive = if (root.isNull("activeCityId")) null else root.optString("activeCityId").trim()
        val activeCityId = cities.firstOrNull { it.id == rawActive }?.id ?: cities.first().id
        val settingsObj = root.optJSONObject("settings")
            ?: throw IllegalArgumentException("备份文件缺少设置数据")
        val appVersion = root.optString("appVersion", "").trim().ifBlank { "未知" }
        val exportedAt = root.optLong("exportedAt", 0L).coerceAtLeast(0L)

        return WeatherBackupData(
            appVersion = appVersion,
            exportedAt = exportedAt,
            cities = cities,
            activeCityId = activeCityId,
            settings = parseSettings(settingsObj)
        )
    }

    private fun settingsToJson(s: BackupSettings): JSONObject = JSONObject().apply {
        put("dataSource", s.dataSource)
        put("timeZoneMode", s.timeZoneMode)
        put("appSkin", s.appSkin)
        put("language", s.language)
        put("refreshMinutes", s.refreshMinutes)
        put("appFontSize", s.appFontSize)
        put("widgetFontSize", s.widgetFontSize)
        put("widgetOpacity", s.widgetOpacity)
        put("widgetDefaultStyle", s.widgetDefaultStyle)
        put("widgetDefaultFont", s.widgetDefaultFont)
        put("notifyAlertsEnabled", s.notifyAlertsEnabled)
        put("notifyRainEnabled", s.notifyRainEnabled)
        put("notifyChangeEnabled", s.notifyChangeEnabled)
        put("alertMinLevel", s.alertMinLevel)
        val types = JSONArray()
        s.alertTypes.sorted().forEach { types.put(it) }
        put("alertTypes", types)
        put("rainProbThreshold", s.rainProbThreshold)
        put("changeTempThreshold", s.changeTempThreshold)
        put("changePrecipThreshold", s.changePrecipThreshold)
        put("voiceAlertsEnabled", s.voiceAlertsEnabled)
        put("ttsEngine", s.ttsEngine)
        put("ttsVoice", s.ttsVoice)
        put("ttsMiliVoice", s.ttsMiliVoice)
        put("alarmEnabled", s.alarmEnabled)
        put("alarmHour", s.alarmHour)
        put("alarmMinute", s.alarmMinute)
        put("alarmRepeat", s.alarmRepeat)
        put("earthquakeEnabled", s.earthquakeEnabled)
        put("earthquakeMinMag", s.earthquakeMinMag.toDouble())
        put("earthquakeMaxDistanceKm", s.earthquakeMaxDistanceKm)
        put("stepSyncEnabled", s.stepSyncEnabled)
        put("stepSyncHost", s.stepSyncHost)
    }

    private fun parseSettings(o: JSONObject): BackupSettings {
        val defaults = BackupSettings()
        val alertTypes = LinkedHashSet<String>()
        o.optJSONArray("alertTypes")?.let { arr ->
            for (i in 0 until arr.length()) {
                val type = arr.optString(i).trim()
                if (type in AlertPolicy.ALERT_TYPES) alertTypes.add(type)
            }
        }
        val refreshMinutes = o.intOr("refreshMinutes", defaults.refreshMinutes)
            .takeIf { it in setOf(0, 30, 60, 120) } ?: defaults.refreshMinutes
        val alarmRepeat = o.stringOr("alarmRepeat", defaults.alarmRepeat)
            .takeIf { it == "daily" || it == "weekdays" || it == "weekend" } ?: defaults.alarmRepeat
        return BackupSettings(
            dataSource = o.stringOr("dataSource", defaults.dataSource),
            timeZoneMode = o.stringOr("timeZoneMode", defaults.timeZoneMode),
            appSkin = o.stringOr("appSkin", defaults.appSkin),
            language = o.stringOr("language", defaults.language),
            refreshMinutes = refreshMinutes,
            appFontSize = o.stringOr("appFontSize", defaults.appFontSize),
            widgetFontSize = o.stringOr("widgetFontSize", defaults.widgetFontSize),
            widgetOpacity = o.stringOr("widgetOpacity", defaults.widgetOpacity),
            widgetDefaultStyle = o.stringOr("widgetDefaultStyle", defaults.widgetDefaultStyle),
            widgetDefaultFont = o.stringOr("widgetDefaultFont", defaults.widgetDefaultFont),
            notifyAlertsEnabled = o.boolOr("notifyAlertsEnabled", defaults.notifyAlertsEnabled),
            notifyRainEnabled = o.boolOr("notifyRainEnabled", defaults.notifyRainEnabled),
            notifyChangeEnabled = o.boolOr("notifyChangeEnabled", defaults.notifyChangeEnabled),
            alertMinLevel = AlertPolicy.normalizeLevel(o.stringOr("alertMinLevel", defaults.alertMinLevel)),
            alertTypes = alertTypes,
            rainProbThreshold = o.intOr("rainProbThreshold", defaults.rainProbThreshold).coerceIn(40, 90),
            changeTempThreshold = o.intOr("changeTempThreshold", defaults.changeTempThreshold).coerceIn(4, 10),
            changePrecipThreshold = o.intOr("changePrecipThreshold", defaults.changePrecipThreshold).coerceIn(30, 60),
            voiceAlertsEnabled = o.boolOr("voiceAlertsEnabled", defaults.voiceAlertsEnabled),
            ttsEngine = o.stringOr("ttsEngine", defaults.ttsEngine),
            ttsVoice = o.stringOr("ttsVoice", defaults.ttsVoice),
            ttsMiliVoice = o.stringOr("ttsMiliVoice", defaults.ttsMiliVoice),
            alarmEnabled = o.boolOr("alarmEnabled", defaults.alarmEnabled),
            alarmHour = o.intOr("alarmHour", defaults.alarmHour).coerceIn(0, 23),
            alarmMinute = o.intOr("alarmMinute", defaults.alarmMinute).coerceIn(0, 59),
            alarmRepeat = alarmRepeat,
            earthquakeEnabled = o.boolOr("earthquakeEnabled", defaults.earthquakeEnabled),
            earthquakeMinMag = o.floatOr("earthquakeMinMag", defaults.earthquakeMinMag).coerceIn(4.0f, 7.0f),
            earthquakeMaxDistanceKm = o.intOr("earthquakeMaxDistanceKm", defaults.earthquakeMaxDistanceKm)
                .coerceIn(100, 1000),
            stepSyncEnabled = o.boolOr("stepSyncEnabled", defaults.stepSyncEnabled),
            stepSyncHost = o.stringOr("stepSyncHost", defaults.stepSyncHost)
        )
    }

    private fun JSONObject.stringOr(key: String, default: String): String {
        if (!has(key) || isNull(key)) return default
        return optString(key, default).trim().takeIf { it.isNotBlank() } ?: default
    }

    private fun JSONObject.boolOr(key: String, default: Boolean): Boolean =
        if (has(key) && !isNull(key)) optBoolean(key, default) else default

    private fun JSONObject.intOr(key: String, default: Int): Int =
        if (has(key) && !isNull(key)) optInt(key, default) else default

    private fun JSONObject.floatOr(key: String, default: Float): Float {
        if (!has(key) || isNull(key)) return default
        val value = optDouble(key, default.toDouble())
        return if (value.isFinite()) value.toFloat() else default
    }
}