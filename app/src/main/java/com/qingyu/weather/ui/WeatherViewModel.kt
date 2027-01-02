package com.qingyu.weather.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.qingyu.weather.BuildConfig
import com.qingyu.weather.alarm.WeatherAlarmScheduler
import com.qingyu.weather.data.AlertPolicy
import com.qingyu.weather.data.City
import com.qingyu.weather.data.WeatherBackupCodec
import com.qingyu.weather.data.WeatherBackupData
import com.qingyu.weather.data.WeatherData
import com.qingyu.weather.data.WeatherProvider
import com.qingyu.weather.data.WeatherRepository
import com.qingyu.weather.data.WeatherSource
import com.qingyu.weather.data.TimeZoneMode
import com.qingyu.weather.i18n.AppLanguage
import com.qingyu.weather.i18n.I18n
import com.qingyu.weather.notify.NotificationHelper
import com.qingyu.weather.sync.StepSyncClient
import com.qingyu.weather.tts.EdgeTtsOptions
import com.qingyu.weather.tts.MiliTtsAssets
import com.qingyu.weather.tts.TtsPlayer
import com.qingyu.weather.tts.WeatherBroadcastText
import com.qingyu.weather.update.UpdateChecker
import com.qingyu.weather.update.UpdateInfo
import com.qingyu.weather.ui.theme.AppFontSize
import com.qingyu.weather.ui.theme.AppSkin
import com.qingyu.weather.widget.WidgetFont
import com.qingyu.weather.widget.WidgetFontSize
import com.qingyu.weather.widget.WidgetOpacity
import com.qingyu.weather.widget.WidgetStyle
import com.qingyu.weather.widget.WidgetUpdater
import com.qingyu.weather.work.EarthquakeScheduler
import com.qingyu.weather.work.WeatherRefreshScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

data class WeatherUiState(
    val cities: List<City> = emptyList(),
    val activeCity: City? = null,
    val weather: WeatherData? = null,
    /** 每个已保存城市的最新/缓存天气，首页左右滑动时直接用于渲染对应城市页。 */
    val weatherByCity: Map<String, WeatherData> = emptyMap(),
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val refreshingAll: Boolean = false,
    val error: String? = null,
    val searchQuery: String = "",
    val searchError: String? = null,
    val searchResults: List<City> = emptyList(),
    val searching: Boolean = false,
    val locating: Boolean = false,
    val dataSource: WeatherSource = WeatherSource.OPEN_METEO,
    val timeZoneMode: TimeZoneMode = TimeZoneMode.CHINA,
    val language: String = com.qingyu.weather.i18n.AppLanguage.DEFAULT_ID,
    val appSkin: String = "system",
    val refreshMinutes: Int = 60,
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
    val appFontSize: String = "standard",
    val widgetFontSize: String = "standard",
    val widgetOpacity: String = "100",
    val updateChecking: Boolean = false,
    val updateChecked: Boolean = false,
    val updateInfo: UpdateInfo? = null,
    val updateDownloading: Boolean = false,
    val updateProgress: Int = 0,
    val updateApkPath: String? = null,
    val updateError: String? = null
)

/**
 * 城市搜索的状态转移（纯函数，便于单测）：
 * - 输入变化/清空时立即清掉上一次搜索错误与页面错误，避免旧报错残留；
 * - 搜索失败只写 searchError，不再与天气/定位错误共用 error；
 * - 异步结果/失败只在查询词仍匹配时落地，忽略过期请求。
 */
internal fun WeatherUiState.beginSearch(query: String): WeatherUiState = copy(
    searchQuery = query,
    searching = query.isNotBlank(),
    searchError = null,
    error = null,
    searchResults = if (query.isBlank()) emptyList() else searchResults
)

internal fun WeatherUiState.finishSearch(query: String, results: List<City>): WeatherUiState {
    if (searchQuery != query) return this
    return copy(searchResults = results, searching = false, searchError = null)
}

internal fun WeatherUiState.failSearch(query: String, message: String): WeatherUiState {
    if (searchQuery != query) return this
    return copy(searchResults = emptyList(), searching = false, searchError = message)
}

class WeatherViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val repo = WeatherRepository(app)
    private val updatePrefs by lazy { app.getSharedPreferences("update_prefs", Context.MODE_PRIVATE) }
    private val _ui = MutableStateFlow(WeatherUiState())
    val uiState: StateFlow<WeatherUiState> = _ui.asStateFlow()
    private val _openHomeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val openHomeEvents: SharedFlow<Unit> = _openHomeEvents.asSharedFlow()
    private var searchJob: Job? = null
    private var activeRequestId = 0

    init {
        warmMiliModelsIfNeeded()
        val cities = repo.getCities()
        val active = repo.getActiveCity()
        val cachedByCity = loadCachedMap(cities)
        val cached = active?.let { cachedByCity[it.id] }
        _ui.value = WeatherUiState(
            cities = cities,
            activeCity = active,
            weather = cached,
            weatherByCity = cachedByCity,
            loading = active != null && cached == null,
            dataSource = repo.getDataSource(),
            timeZoneMode = repo.getTimeZoneMode(),
            language = repo.getLanguage(),
            appSkin = repo.getAppSkin(),
            refreshMinutes = repo.getRefreshMinutes(),
            notifyAlertsEnabled = repo.getNotifyAlertsEnabled(),
            notifyRainEnabled = repo.getNotifyRainEnabled(),
            notifyChangeEnabled = repo.getNotifyChangeEnabled(),
            alertMinLevel = repo.getAlertMinLevel(),
            alertTypes = repo.getAlertTypes(),
            rainProbThreshold = repo.getRainProbThreshold(),
            changeTempThreshold = repo.getChangeTempThreshold(),
            changePrecipThreshold = repo.getChangePrecipThreshold(),
            voiceAlertsEnabled = repo.getVoiceAlertsEnabled(),
            ttsEngine = repo.getTtsEngine(),
            ttsVoice = repo.getTtsVoice(),
            ttsMiliVoice = repo.getTtsMiliVoice(),
            alarmEnabled = repo.getAlarmEnabled(),
            alarmHour = repo.getAlarmHour(),
            alarmMinute = repo.getAlarmMinute(),
            alarmRepeat = repo.getAlarmRepeat(),
            earthquakeEnabled = repo.getEarthquakeEnabled(),
            earthquakeMinMag = repo.getEarthquakeMinMagnitude(),
            earthquakeMaxDistanceKm = repo.getEarthquakeMaxDistanceKm(),
            appFontSize = repo.getAppFontSize(),
            widgetFontSize = repo.getWidgetFontSize(),
            widgetOpacity = repo.getWidgetOpacity()
        )
        WeatherRefreshScheduler.schedule(app, repo.getRefreshMinutes())
        if (active != null && needsRefresh(cached)) {
            refresh()
        }
    }

    private fun loadCachedMap(cities: List<City>): Map<String, WeatherData> =
        cities.mapNotNull { city ->
            repo.getCachedWeather(city)?.let { city.id to it }
        }.toMap()

    fun onAppResume() {
        if (_ui.value.refreshing) return
        val cities = repo.getCities()
        val cityIds = cities.map { it.id }.toSet()
        val active = repo.getActiveCity() ?: cities.firstOrNull()
        val cachedByCity = loadCachedMap(cities)
        val cached = active?.let { cachedByCity[it.id] }
        _ui.update { state ->
            state.copy(
                cities = cities,
                activeCity = active,
                weather = if (active != null) cached ?: state.weather?.takeIf { it.city.id == active.id } else null,
                weatherByCity = state.weatherByCity.filterKeys { it in cityIds } + cachedByCity,
                dataSource = repo.getDataSource(),
                timeZoneMode = repo.getTimeZoneMode(),
                language = repo.getLanguage(),
                notifyAlertsEnabled = repo.getNotifyAlertsEnabled(),
                notifyRainEnabled = repo.getNotifyRainEnabled(),
                notifyChangeEnabled = repo.getNotifyChangeEnabled(),
                alertMinLevel = repo.getAlertMinLevel(),
                alertTypes = repo.getAlertTypes(),
                rainProbThreshold = repo.getRainProbThreshold(),
                changeTempThreshold = repo.getChangeTempThreshold(),
                changePrecipThreshold = repo.getChangePrecipThreshold(),
                voiceAlertsEnabled = repo.getVoiceAlertsEnabled(),
                ttsEngine = repo.getTtsEngine(),
                ttsVoice = repo.getTtsVoice(),
                ttsMiliVoice = repo.getTtsMiliVoice(),
                alarmEnabled = repo.getAlarmEnabled(),
                alarmHour = repo.getAlarmHour(),
                alarmMinute = repo.getAlarmMinute(),
                alarmRepeat = repo.getAlarmRepeat(),
                earthquakeEnabled = repo.getEarthquakeEnabled(),
                earthquakeMinMag = repo.getEarthquakeMinMagnitude(),
                earthquakeMaxDistanceKm = repo.getEarthquakeMaxDistanceKm(),
                appFontSize = repo.getAppFontSize(),
                widgetFontSize = repo.getWidgetFontSize(),
                widgetOpacity = repo.getWidgetOpacity()
            )
        }
        if (active != null && needsRefresh(cached)) {
            refresh()
        }
        checkForUpdatesIfStale()
    }

    private fun needsRefresh(cached: WeatherData?): Boolean {
        if (cached == null) return true
        return System.currentTimeMillis() - cached.fetchedAt > 15 * 60 * 1000L
    }

    fun refresh() {
        val city = _ui.value.activeCity ?: return
        val requestId = ++activeRequestId
        _ui.update {
            it.copy(
                refreshing = true,
                loading = it.weather?.city?.id != city.id,
                error = null
            )
        }
        viewModelScope.launch {
            try {
                val data = repo.refreshWeather(city)
                var stillSaved = false
                var boundData = data
                _ui.update { state ->
                    stillSaved = state.cities.any { it.id == city.id }
                    boundData = data.withSavedCity(state.cities)
                    val nextMap = if (stillSaved) state.weatherByCity + (city.id to boundData) else state.weatherByCity
                    if (requestId == activeRequestId && state.activeCity?.id == city.id) {
                        state.copy(
                            weather = boundData,
                            weatherByCity = nextMap,
                            refreshing = false,
                            loading = false
                        )
                    } else {
                        state.copy(weatherByCity = nextMap)
                    }
                }
                if (stillSaved) {
                    NotificationHelper.notifyIfNeeded(app, boundData)
                }
                if (requestId == activeRequestId && _ui.value.activeCity?.id == city.id) {
                    WidgetUpdater.updateAll(app)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId == activeRequestId) {
                    val hasCached = _ui.value.weather?.city?.id == city.id
                    _ui.update {
                        it.copy(
                            refreshing = false,
                            loading = false,
                            error = "天气更新失败：${friendlyError(e)}" +
                                if (hasCached) "，已保留上次缓存" else ""
                        )
                    }
                }
            }
        }
    }

    fun selectCity(city: City) {
        val previous = _ui.value
        val wasActive = previous.activeCity?.id == city.id
        repo.addCity(city)
        // addCity 会保留已有城市的自定义显示名，后续状态与缓存解析都使用仓库里的最终城市。
        val savedCity = repo.getCity(city.id) ?: city
        repo.setActiveCityId(savedCity.id)
        val cached = repo.getCachedWeather(savedCity) ?: previous.weatherByCity[savedCity.id]
        if (!wasActive) {
            // 离开原城市时作废它尚未完成的刷新，避免旧请求把新城市的刷新状态卡住。
            activeRequestId++
        }
        _ui.update { state ->
            state.copy(
                cities = repo.getCities(),
                activeCity = savedCity,
                weather = cached,
                weatherByCity = if (cached != null) state.weatherByCity + (savedCity.id to cached) else state.weatherByCity,
                loading = cached == null,
                refreshing = if (wasActive) state.refreshing else false,
                error = if (wasActive) state.error else null,
                searchError = null
            )
        }
        val shouldRefresh = !wasActive || needsRefresh(cached)
        if (shouldRefresh && !(wasActive && _ui.value.refreshing)) {
            refresh()
        }
        WidgetUpdater.updateAll(app)
    }

    fun selectCityByIdIfExists(cityId: String) {
        val city = repo.getCity(cityId) ?: return
        _openHomeEvents.tryEmit(Unit)
        if (city.id == _ui.value.activeCity?.id) return
        selectCity(city)
    }

    /** 调整已保存城市的顺序；首页左右滑动顺序、城市管理列表和组件配置页城市顺序都会同步。 */
    fun moveCity(cityId: String, delta: Int) {
        val cities = repo.getCities().toMutableList()
        val index = cities.indexOfFirst { it.id == cityId }
        if (index < 0) return
        val target = index + delta
        if (target !in cities.indices) return
        val city = cities.removeAt(index)
        cities.add(target, city)
        repo.saveCities(cities)
        _ui.update { it.copy(cities = cities) }
    }

    /**
     * 重命名已保存城市的显示名；只改名称，id、坐标、天气缓存与桌面组件绑定都保持不变。
     * 同时更新界面里已缓存的 WeatherData.city，确保首页、组件、后续通知与语音立即用新名称。
     */
    fun renameCity(cityId: String, newName: String): Boolean {
        val updated = repo.renameCity(cityId, newName) ?: return false
        _ui.update { state ->
            state.copy(
                cities = repo.getCities(),
                activeCity = if (state.activeCity?.id == cityId) updated else state.activeCity,
                weather = state.weather?.let { data ->
                    if (data.city.id == cityId) data.copy(city = updated) else data
                },
                weatherByCity = state.weatherByCity.mapValues { (id, data) ->
                    if (id == cityId) data.copy(city = updated) else data
                }
            )
        }
        WidgetUpdater.updateAll(app)
        return true
    }

    fun removeCity(cityId: String) {
        val previousActiveId = _ui.value.activeCity?.id
        repo.removeCity(cityId)
        val cities = repo.getCities()
        val active = repo.getActiveCity()
        val cachedByCity = _ui.value.weatherByCity - cityId
        val cached = active?.let { repo.getCachedWeather(it) ?: cachedByCity[it.id] }
        val activeChanged = previousActiveId != active?.id
        if (activeChanged) activeRequestId++
        _ui.update {
            it.copy(
                cities = cities,
                activeCity = active,
                weather = cached,
                weatherByCity = cachedByCity,
                loading = active != null && cached == null,
                error = null,
                searchError = null,
                refreshing = if (active == null || activeChanged) false else it.refreshing
            )
        }
        WidgetUpdater.updateAll(app)
        if (active != null && (activeChanged || needsRefresh(cached))) {
            refresh()
        }
    }

    /**
     * 刷新全部已保存城市，供城市管理页展示最新实况/温度。
     * [onlyStale] 为 true 时只补刷新缺少缓存或超过 15 分钟的城市。
     */
    fun refreshAllCities(onlyStale: Boolean = false) {
        if (_ui.value.refreshingAll) return
        val cities = repo.getCities()
        if (cities.isEmpty()) return
        val targets = cities.filter { city ->
            if (city.id == _ui.value.activeCity?.id && _ui.value.refreshing) return@filter false
            if (!onlyStale) return@filter true
            val cached = _ui.value.weatherByCity[city.id] ?: repo.getCachedWeather(city)
            cached == null || needsRefresh(cached)
        }
        if (targets.isEmpty()) return
        _ui.update { it.copy(refreshingAll = true) }
        viewModelScope.launch {
            var anySuccess = false
            try {
                for (city in targets) {
                    try {
                        val data = repo.refreshWeather(city)
                        anySuccess = true
                        var boundData = data
                        _ui.update { state ->
                            if (state.cities.none { it.id == city.id }) {
                                state
                            } else {
                                boundData = data.withSavedCity(state.cities)
                                val nextMap = state.weatherByCity + (city.id to boundData)
                                if (state.activeCity?.id == city.id) {
                                    state.copy(weather = boundData, weatherByCity = nextMap, loading = false, error = null)
                                } else {
                                    state.copy(weatherByCity = nextMap)
                                }
                            }
                        }
                        NotificationHelper.notifyIfNeeded(app, boundData)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (city.id == _ui.value.activeCity?.id && _ui.value.weather == null) {
                            _ui.update { it.copy(error = "天气更新失败：${friendlyError(e)}") }
                        }
                    }
                }
                if (anySuccess) {
                    WidgetUpdater.updateAll(app)
                }
            } finally {
                _ui.update { it.copy(refreshingAll = false) }
            }
        }
    }

    fun search(query: String) {
        searchJob?.cancel()
        _ui.update { it.beginSearch(query) }
        if (query.isBlank()) {
            return
        }
        val source = _ui.value.dataSource
        searchJob = viewModelScope.launch {
            try {
                delay(320)
                val results = WeatherProvider.searchCity(query, source)
                if (_ui.value.searchQuery == query && _ui.value.dataSource == source) {
                    _ui.update { it.finishSearch(query, results) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_ui.value.searchQuery == query && _ui.value.dataSource == source) {
                    _ui.update { it.failSearch(query, "搜索失败：${friendlyError(e)}") }
                }
            }
        }
    }

    fun clearSearchError() {
        _ui.update { it.copy(searchError = null) }
    }

    fun addCurrentLocation(lat: Double, lon: Double) {
        if (_ui.value.locating) return
        _ui.update { it.copy(locating = true, error = null) }
        viewModelScope.launch {
            try {
                val city = WeatherProvider.geoCity(app, lat, lon, _ui.value.dataSource)
                _ui.update { it.copy(locating = false) }
                if (city != null) {
                    selectCity(city)
                } else {
                    _ui.update { it.copy(error = "未找到附近城市，请手动搜索") }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update {
                    it.copy(locating = false, error = "定位失败：${friendlyError(e)}")
                }
            }
        }
    }

    fun setDataSource(source: WeatherSource) {
        if (_ui.value.dataSource == source) return
        repo.setDataSource(source)
        activeRequestId++
        val cities = repo.getCities()
        val active = repo.getActiveCity()
        val cachedByCity = loadCachedMap(cities)
        val cached = active?.let { cachedByCity[it.id] }
        _ui.update {
            it.copy(
                dataSource = source,
                cities = cities,
                activeCity = active,
                weather = cached,
                weatherByCity = cachedByCity,
                loading = active != null && cached == null,
                refreshing = false,
                error = null,
                searchResults = emptyList(),
                searchError = null
            )
        }
        WidgetUpdater.updateAll(app)
        if (active != null) {
            refresh()
            if (cities.size > 1) refreshAllCities(onlyStale = false)
        }
    }

    fun setTimeZoneMode(mode: TimeZoneMode) {
        if (_ui.value.timeZoneMode == mode) return
        repo.setTimeZoneMode(mode)
        activeRequestId++
        val cities = repo.getCities()
        val active = repo.getActiveCity()
        _ui.update {
            it.copy(
                timeZoneMode = mode,
                weather = null,
                weatherByCity = emptyMap(),
                loading = active != null,
                refreshing = false,
                error = null,
                searchError = null
            )
        }
        if (active != null) {
            refresh()
            if (cities.size > 1) refreshAllCities(onlyStale = false)
        }
    }

    fun setAppSkin(skinId: String) {
        repo.setAppSkin(skinId)
        _ui.update { it.copy(appSkin = skinId) }
    }

    fun setLanguage(languageId: String) {
        val normalized = com.qingyu.weather.i18n.AppLanguage.normalize(languageId)
        repo.setLanguage(normalized)
        com.qingyu.weather.i18n.I18n.setLanguage(normalized)
        _ui.update { it.copy(language = normalized) }
        WidgetUpdater.updateAll(app)
    }

    fun setRefreshMinutes(minutes: Int) {
        repo.setRefreshMinutes(minutes)
        WeatherRefreshScheduler.schedule(app, minutes)
        _ui.update { it.copy(refreshMinutes = minutes) }
    }

    fun setAppFontSize(sizeId: String) {
        repo.setAppFontSize(sizeId)
        _ui.update { it.copy(appFontSize = sizeId) }
    }

    fun setWidgetFontSize(sizeId: String) {
        repo.setWidgetFontSize(sizeId)
        _ui.update { it.copy(widgetFontSize = sizeId) }
        WidgetUpdater.updateAll(app)
    }

    fun setWidgetOpacity(opacityId: String) {
        repo.setWidgetOpacity(opacityId)
        _ui.update { it.copy(widgetOpacity = opacityId) }
        WidgetUpdater.updateAll(app)
    }

    fun setNotifyAlertsEnabled(enabled: Boolean) {
        repo.setNotifyAlertsEnabled(enabled)
        _ui.update { it.copy(notifyAlertsEnabled = enabled) }
        onNotifySettingsChanged()
    }

    fun setNotifyRainEnabled(enabled: Boolean) {
        repo.setNotifyRainEnabled(enabled)
        _ui.update { it.copy(notifyRainEnabled = enabled) }
        onNotifySettingsChanged()
    }

    fun setNotifyChangeEnabled(enabled: Boolean) {
        repo.setNotifyChangeEnabled(enabled)
        _ui.update { it.copy(notifyChangeEnabled = enabled) }
        onNotifySettingsChanged()
    }

    fun setAlertMinLevel(level: String) {
        val normalized = AlertPolicy.normalizeLevel(level)
        repo.setAlertMinLevel(normalized)
        _ui.update { it.copy(alertMinLevel = normalized) }
        reapplyNotifications()
    }

    fun setAlertTypes(types: Set<String>) {
        repo.setAlertTypes(types)
        _ui.update { it.copy(alertTypes = types) }
        reapplyNotifications()
    }

    fun setRainProbThreshold(value: Int) {
        val clamped = value.coerceIn(40, 90)
        repo.setRainProbThreshold(clamped)
        _ui.update { it.copy(rainProbThreshold = clamped) }
        reapplyNotifications()
    }

    fun setChangeTempThreshold(value: Int) {
        val clamped = value.coerceIn(4, 10)
        repo.setChangeTempThreshold(clamped)
        _ui.update { it.copy(changeTempThreshold = clamped) }
        reapplyNotifications()
    }

    fun setChangePrecipThreshold(value: Int) {
        val clamped = value.coerceIn(30, 60)
        repo.setChangePrecipThreshold(clamped)
        _ui.update { it.copy(changePrecipThreshold = clamped) }
        reapplyNotifications()
    }

    fun setVoiceAlertsEnabled(enabled: Boolean) {
        repo.setVoiceAlertsEnabled(enabled)
        _ui.update { it.copy(voiceAlertsEnabled = enabled) }
    }

    fun setTtsEngine(engine: String) {
        val normalized = EdgeTtsOptions.normalizeEngine(engine)
        repo.setTtsEngine(normalized)
        _ui.update { it.copy(ttsEngine = normalized) }
        if (normalized == EdgeTtsOptions.ENGINE_MILI) warmMiliModelsIfNeeded()
    }

    fun setTtsVoice(voice: String) {
        val normalized = EdgeTtsOptions.normalizeVoice(voice)
        repo.setTtsVoice(normalized)
        _ui.update { it.copy(ttsVoice = normalized) }
    }

    fun setTtsMiliVoice(voice: String) {
        val normalized = EdgeTtsOptions.normalizeMiliVoice(voice)
        repo.setTtsMiliVoice(normalized)
        _ui.update { it.copy(ttsMiliVoice = normalized) }
    }

    /** 选中内置精修音色时提前解压模型，避免首次试听/闹钟才临时拷贝约 9.2 MB。 */
    private fun warmMiliModelsIfNeeded() {
        if (repo.getTtsEngine() != EdgeTtsOptions.ENGINE_MILI) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { MiliTtsAssets.ensurePrepared(app) }
        }
    }

    fun previewVoice() {
        TtsPlayer.speak(app, WeatherBroadcastText.PREVIEW_TEXT, asAlarm = false)
    }

    fun setAlarmEnabled(enabled: Boolean) {
        repo.setAlarmEnabled(enabled)
        _ui.update { it.copy(alarmEnabled = enabled) }
        NotificationHelper.ensureChannels(app)
        WeatherAlarmScheduler.sync(app)
    }

    fun setAlarmTime(hour: Int, minute: Int) {
        repo.setAlarmTime(hour, minute)
        _ui.update { it.copy(alarmHour = hour.coerceIn(0, 23), alarmMinute = minute.coerceIn(0, 59)) }
        if (_ui.value.alarmEnabled) WeatherAlarmScheduler.sync(app)
    }

    fun setAlarmRepeat(repeat: String) {
        val normalized = when (repeat) {
            WeatherAlarmScheduler.REPEAT_WEEKDAYS -> WeatherAlarmScheduler.REPEAT_WEEKDAYS
            WeatherAlarmScheduler.REPEAT_WEEKEND -> WeatherAlarmScheduler.REPEAT_WEEKEND
            else -> WeatherAlarmScheduler.REPEAT_DAILY
        }
        repo.setAlarmRepeat(normalized)
        _ui.update { it.copy(alarmRepeat = normalized) }
        if (_ui.value.alarmEnabled) WeatherAlarmScheduler.sync(app)
    }

    fun onAlarmPermissionMaybeChanged() {
        if (_ui.value.alarmEnabled) WeatherAlarmScheduler.sync(app)
    }

    fun setEarthquakeEnabled(enabled: Boolean) {
        repo.setEarthquakeEnabled(enabled)
        _ui.update { it.copy(earthquakeEnabled = enabled) }
        NotificationHelper.ensureChannels(app)
        EarthquakeScheduler.sync(app)
    }

    fun setEarthquakeMinMagnitude(value: Float) {
        val clamped = (value.coerceIn(4.0f, 7.0f) * 10f).toInt() / 10f
        repo.setEarthquakeMinMagnitude(clamped)
        _ui.update { it.copy(earthquakeMinMag = clamped) }
    }

    fun setEarthquakeMaxDistanceKm(value: Int) {
        val clamped = (value.coerceIn(100, 1000) / 100) * 100
        repo.setEarthquakeMaxDistanceKm(clamped)
        _ui.update { it.copy(earthquakeMaxDistanceKm = clamped) }
    }

    /** 提醒设置变化：立即按缓存数据重算并撤下过期/已关闭通知，同时安排一次后台刷新。 */
    private fun onNotifySettingsChanged() {
        NotificationHelper.clearDisabled(app)
        NotificationHelper.ensureChannels(app)
        _ui.value.weather?.let { NotificationHelper.notifyIfNeeded(app, it) }
        WeatherRefreshScheduler.enqueueImmediate(app)
    }

    /** 只调整等级/类型/阈值时：仅重算现有缓存，不必立刻发起网络请求。 */
    private fun reapplyNotifications() {
        NotificationHelper.clearDisabled(app)
        NotificationHelper.ensureChannels(app)
        _ui.value.weather?.let { NotificationHelper.notifyIfNeeded(app, it) }
    }

    fun onNotificationPermissionGranted() {
        onNotifySettingsChanged()
    }

    fun checkForUpdatesIfStale() {
        val last = updatePrefs.getLong(KEY_UPDATE_LAST_CHECK, 0L)
        if (System.currentTimeMillis() - last < 12 * 60 * 60 * 1000L) return
        checkForUpdates(silent = true)
    }

    fun checkForUpdates(silent: Boolean = false) {
        val current = _ui.value
        if (current.updateChecking || current.updateDownloading) return
        updatePrefs.edit().putLong(KEY_UPDATE_LAST_CHECK, System.currentTimeMillis()).apply()
        _ui.update { it.copy(updateChecking = true, updateError = null) }
        viewModelScope.launch {
            try {
                val info = UpdateChecker.checkLatest()
                _ui.update {
                    it.copy(
                        updateChecking = false,
                        updateChecked = true,
                        updateInfo = info,
                        updateError = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        updateChecking = false,
                        updateChecked = true,
                        updateError = if (silent) null else "检查更新失败：${friendlyError(e)}"
                    )
                }
            }
        }
    }

    fun downloadUpdate() {
        if (_ui.value.updateInfo == null) return
        if (_ui.value.updateDownloading) return
        _ui.update {
            it.copy(
                updateDownloading = true,
                updateProgress = 0,
                updateApkPath = null,
                updateError = null
            )
        }
        viewModelScope.launch {
            try {
                // 点击升级时重新检查一次，避免使用进入页面时的旧版本信息而升级两次。
                val latest = UpdateChecker.checkLatest()
                if (latest == null) {
                    _ui.update {
                        it.copy(
                            updateDownloading = false,
                            updateProgress = 0,
                            updateChecked = true,
                            updateInfo = null,
                            updateError = null
                        )
                    }
                    return@launch
                }
                if (latest.apkUrl == null) {
                    _ui.update {
                        it.copy(
                            updateDownloading = false,
                            updateInfo = latest,
                            updateError = "该版本没有可用的 APK 安装包，请稍后重试或前往 GitHub Release 下载"
                        )
                    }
                    return@launch
                }
                _ui.update { it.copy(updateInfo = latest) }
                val file = UpdateChecker.downloadApk(app, latest) { pct ->
                    _ui.update { it.copy(updateProgress = pct) }
                }
                _ui.update {
                    it.copy(
                        updateDownloading = false,
                        updateProgress = 100,
                        updateApkPath = file.absolutePath
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        updateDownloading = false,
                        updateError = "下载失败：${friendlyError(e)}"
                    )
                }
            }
        }
    }

    fun clearUpdateError() {
        _ui.update { it.copy(updateError = null) }
    }

    /** 生成当前城市与设置的本地备份 JSON；不包含天气缓存。 */
    fun exportBackupJson(): String {
        val active = repo.getActiveCity()
        return WeatherBackupCodec.encode(
            WeatherBackupData(
                appVersion = BuildConfig.VERSION_NAME,
                exportedAt = System.currentTimeMillis(),
                cities = repo.getCities(),
                activeCityId = active?.id,
                settings = repo.getBackupSettings()
            )
        )
    }

    /**
     * 恢复已校验的本地备份：覆盖城市与设置、清空旧天气缓存，重新加载界面状态并重排后台刷新、
     * 天气闹钟、地震轮询、通知与桌面组件；随后立即刷新当前城市天气。
     */
    fun restoreBackup(data: WeatherBackupData) {
        searchJob?.cancel()
        activeRequestId++
        val cities = data.cities
        val activeId = cities.firstOrNull { it.id == data.activeCityId }?.id ?: cities.firstOrNull()?.id
        repo.replaceCitiesForRestore(cities, activeId)

        val s = data.settings
        repo.setDataSource(WeatherSource.fromId(s.dataSource))
        repo.setTimeZoneMode(TimeZoneMode.fromId(s.timeZoneMode))
        repo.setAppSkin(AppSkin.fromId(s.appSkin).id)
        repo.setLanguage(AppLanguage.normalize(s.language))
        I18n.setLanguage(repo.getLanguage())
        repo.setRefreshMinutes(s.refreshMinutes.takeIf { it in setOf(0, 30, 60, 120) } ?: 60)
        repo.setNotifyAlertsEnabled(s.notifyAlertsEnabled)
        repo.setNotifyRainEnabled(s.notifyRainEnabled)
        repo.setNotifyChangeEnabled(s.notifyChangeEnabled)
        repo.setAlertMinLevel(AlertPolicy.normalizeLevel(s.alertMinLevel))
        repo.setAlertTypes(s.alertTypes.filter { it in AlertPolicy.ALERT_TYPES }.toSet())
        repo.setRainProbThreshold(s.rainProbThreshold.coerceIn(40, 90))
        repo.setChangeTempThreshold(s.changeTempThreshold.coerceIn(4, 10))
        repo.setChangePrecipThreshold(s.changePrecipThreshold.coerceIn(30, 60))
        repo.setVoiceAlertsEnabled(s.voiceAlertsEnabled)
        repo.setTtsEngine(EdgeTtsOptions.normalizeEngine(s.ttsEngine))
        repo.setTtsVoice(EdgeTtsOptions.normalizeVoice(s.ttsVoice))
        repo.setTtsMiliVoice(EdgeTtsOptions.normalizeMiliVoice(s.ttsMiliVoice))
        warmMiliModelsIfNeeded()
        repo.setAlarmEnabled(s.alarmEnabled)
        repo.setAlarmTime(s.alarmHour.coerceIn(0, 23), s.alarmMinute.coerceIn(0, 59))
        repo.setAlarmRepeat(s.alarmRepeat.takeIf { it in setOf("daily", "weekdays", "weekend") } ?: "daily")
        repo.setAlarmScheduledAt(0L)
        repo.setEarthquakeEnabled(s.earthquakeEnabled)
        repo.setEarthquakeMinMagnitude(s.earthquakeMinMag.coerceIn(4.0f, 7.0f))
        repo.setEarthquakeMaxDistanceKm((s.earthquakeMaxDistanceKm.coerceIn(100, 1000) / 100) * 100)
        repo.setAppFontSize(AppFontSize.fromId(s.appFontSize).id)
        repo.setWidgetFontSize(WidgetFontSize.fromId(s.widgetFontSize).id)
        repo.setWidgetOpacity(WidgetOpacity.fromId(s.widgetOpacity).id)
        repo.setWidgetDefaultStyle(WidgetStyle.fromId(s.widgetDefaultStyle).id)
        repo.setWidgetDefaultFont(WidgetFont.fromId(s.widgetDefaultFont).id)
        repo.setStepSyncEnabled(s.stepSyncEnabled)
        repo.setStepSyncHost(StepSyncClient.normalizeHost(s.stepSyncHost).orEmpty())
        repo.setStepSyncStatus("")

        val active = repo.getActiveCity()
        _ui.update { current ->
            current.copy(
                cities = repo.getCities(),
                activeCity = active,
                weather = null,
                weatherByCity = emptyMap(),
                loading = active != null,
                refreshing = false,
                refreshingAll = false,
                error = null,
                searchQuery = "",
                searchError = null,
                searchResults = emptyList(),
                searching = false,
                locating = false,
                dataSource = repo.getDataSource(),
                timeZoneMode = repo.getTimeZoneMode(),
                language = repo.getLanguage(),
                appSkin = repo.getAppSkin(),
                refreshMinutes = repo.getRefreshMinutes(),
                notifyAlertsEnabled = repo.getNotifyAlertsEnabled(),
                notifyRainEnabled = repo.getNotifyRainEnabled(),
                notifyChangeEnabled = repo.getNotifyChangeEnabled(),
                alertMinLevel = repo.getAlertMinLevel(),
                alertTypes = repo.getAlertTypes(),
                rainProbThreshold = repo.getRainProbThreshold(),
                changeTempThreshold = repo.getChangeTempThreshold(),
                changePrecipThreshold = repo.getChangePrecipThreshold(),
                voiceAlertsEnabled = repo.getVoiceAlertsEnabled(),
                ttsEngine = repo.getTtsEngine(),
                ttsVoice = repo.getTtsVoice(),
                ttsMiliVoice = repo.getTtsMiliVoice(),
                alarmEnabled = repo.getAlarmEnabled(),
                alarmHour = repo.getAlarmHour(),
                alarmMinute = repo.getAlarmMinute(),
                alarmRepeat = repo.getAlarmRepeat(),
                earthquakeEnabled = repo.getEarthquakeEnabled(),
                earthquakeMinMag = repo.getEarthquakeMinMagnitude(),
                earthquakeMaxDistanceKm = repo.getEarthquakeMaxDistanceKm(),
                appFontSize = repo.getAppFontSize(),
                widgetFontSize = repo.getWidgetFontSize(),
                widgetOpacity = repo.getWidgetOpacity()
            )
        }

        WeatherRefreshScheduler.schedule(app, repo.getRefreshMinutes())
        NotificationHelper.ensureChannels(app)
        NotificationHelper.clearDisabled(app)
        WeatherAlarmScheduler.sync(app)
        EarthquakeScheduler.sync(app)
        WidgetUpdater.updateAll(app)
        if (active != null) {
            refresh()
            if (cities.size > 1) refreshAllCities(onlyStale = false)
        }
    }

    fun clearError() {
        _ui.update { it.copy(error = null) }
    }

    /** 网络请求返回期间若城市被重命名，以仓库中最新的显示名为准，避免旧名称覆盖界面与通知。 */
    private fun WeatherData.withSavedCity(cities: List<City>): WeatherData {
        val saved = cities.firstOrNull { it.id == city.id } ?: return this
        return if (saved == city) this else copy(city = saved)
    }

    private fun friendlyError(e: Exception): String = when (e) {
        is IOException -> "网络不可用或请求超时，请稍后重试"
        else -> e.message?.takeIf { it.isNotBlank() } ?: "未知错误"
    }

    companion object {
        private const val KEY_UPDATE_LAST_CHECK = "last_check"
    }
}