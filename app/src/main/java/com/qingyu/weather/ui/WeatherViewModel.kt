package com.qingyu.weather.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.qingyu.weather.data.City
import com.qingyu.weather.data.WeatherData
import com.qingyu.weather.data.WeatherRepository
import com.qingyu.weather.data.XiaomiWeatherApi
import com.qingyu.weather.notify.NotificationHelper
import com.qingyu.weather.update.UpdateChecker
import com.qingyu.weather.update.UpdateInfo
import com.qingyu.weather.widget.WidgetUpdater
import com.qingyu.weather.work.WeatherRefreshScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

data class WeatherUiState(
    val cities: List<City> = emptyList(),
    val activeCity: City? = null,
    val weather: WeatherData? = null,
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val error: String? = null,
    val searchQuery: String = "",
    val searchResults: List<City> = emptyList(),
    val searching: Boolean = false,
    val locating: Boolean = false,
    val themeMode: String = "system",
    val refreshMinutes: Int = 60,
    val notifyEnabled: Boolean = true,
    val appFontSize: String = "standard",
    val widgetFontSize: String = "standard",
    val updateChecking: Boolean = false,
    val updateChecked: Boolean = false,
    val updateInfo: UpdateInfo? = null,
    val updateDownloading: Boolean = false,
    val updateProgress: Int = 0,
    val updateApkPath: String? = null,
    val updateError: String? = null
)

class WeatherViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val repo = WeatherRepository(app)
    private val updatePrefs by lazy { app.getSharedPreferences("update_prefs", Context.MODE_PRIVATE) }
    private val _ui = MutableStateFlow(WeatherUiState())
    val uiState: StateFlow<WeatherUiState> = _ui.asStateFlow()
    private var searchJob: Job? = null
    private var activeRequestId = 0

    init {
        val cities = repo.getCities()
        val active = repo.getActiveCity()
        val cached = active?.let { repo.getCachedWeather(it) }
        _ui.value = WeatherUiState(
            cities = cities,
            activeCity = active,
            weather = cached,
            loading = active != null && cached == null,
            themeMode = repo.getThemeMode(),
            refreshMinutes = repo.getRefreshMinutes(),
            notifyEnabled = repo.getNotifyEnabled(),
            appFontSize = repo.getAppFontSize(),
            widgetFontSize = repo.getWidgetFontSize()
        )
        WeatherRefreshScheduler.schedule(app, repo.getRefreshMinutes())
        if (active != null && needsRefresh(cached)) {
            refresh()
        }
    }

    fun onAppResume() {
        if (_ui.value.refreshing) return
        val cities = repo.getCities()
        val active = repo.getActiveCity() ?: cities.firstOrNull()
        val cached = active?.let { repo.getCachedWeather(it) }
        _ui.update { state ->
            state.copy(
                cities = cities,
                activeCity = active,
                weather = if (active != null) cached ?: state.weather?.takeIf { it.city.id == active.id } else null,
                appFontSize = repo.getAppFontSize(),
                widgetFontSize = repo.getWidgetFontSize()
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
                if (requestId == activeRequestId) {
                    _ui.update { state ->
                        if (state.activeCity?.id == city.id) {
                            state.copy(weather = data, refreshing = false, loading = false)
                        } else {
                            state.copy(refreshing = false, loading = false)
                        }
                    }
                    WidgetUpdater.updateAll(app)
                    NotificationHelper.notifyIfNeeded(app, data)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId == activeRequestId) {
                    _ui.update {
                        it.copy(
                            refreshing = false,
                            loading = false,
                            error = "天气更新失败：${friendlyError(e)}"
                        )
                    }
                }
            }
        }
    }

    fun selectCity(city: City) {
        repo.addCity(city)
        repo.setActiveCityId(city.id)
        val cached = repo.getCachedWeather(city)
        _ui.update {
            it.copy(
                cities = repo.getCities(),
                activeCity = city,
                weather = cached,
                loading = cached == null,
                error = null
            )
        }
        refresh()
        WidgetUpdater.updateAll(app)
    }

    fun selectCityByIdIfExists(cityId: String) {
        val city = repo.getCity(cityId) ?: return
        if (city.id == _ui.value.activeCity?.id) return
        selectCity(city)
    }

    fun removeCity(cityId: String) {
        repo.removeCity(cityId)
        val cities = repo.getCities()
        val active = repo.getActiveCity()
        val cached = active?.let { repo.getCachedWeather(it) }
        _ui.update {
            it.copy(
                cities = cities,
                activeCity = active,
                weather = cached,
                loading = active != null && cached == null,
                error = null
            )
        }
        WidgetUpdater.updateAll(app)
        if (active != null) refresh()
    }

    fun search(query: String) {
        searchJob?.cancel()
        _ui.update { it.copy(searchQuery = query, searching = query.isNotBlank()) }
        if (query.isBlank()) {
            _ui.update { it.copy(searchResults = emptyList(), searching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            try {
                delay(320)
                val results = XiaomiWeatherApi.searchCity(query)
                if (_ui.value.searchQuery == query) {
                    _ui.update { it.copy(searchResults = results, searching = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_ui.value.searchQuery == query) {
                    _ui.update {
                        it.copy(
                            searchResults = emptyList(),
                            searching = false,
                            error = "搜索失败：${friendlyError(e)}"
                        )
                    }
                }
            }
        }
    }

    fun addCurrentLocation(lat: Double, lon: Double) {
        if (_ui.value.locating) return
        _ui.update { it.copy(locating = true, error = null) }
        viewModelScope.launch {
            try {
                val city = XiaomiWeatherApi.geoCity(lat, lon)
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

    fun setThemeMode(mode: String) {
        repo.setThemeMode(mode)
        _ui.update { it.copy(themeMode = mode) }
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

    fun setNotifyEnabled(enabled: Boolean) {
        repo.setNotifyEnabled(enabled)
        _ui.update { it.copy(notifyEnabled = enabled) }
        if (enabled) {
            NotificationHelper.ensureChannels(app)
            _ui.value.weather?.let { NotificationHelper.notifyIfNeeded(app, it) }
            WeatherRefreshScheduler.enqueueImmediate(app)
        }
    }

    fun onNotificationPermissionGranted() {
        NotificationHelper.ensureChannels(app)
        _ui.value.weather?.let { NotificationHelper.notifyIfNeeded(app, it) }
        WeatherRefreshScheduler.enqueueImmediate(app)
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
        val info = _ui.value.updateInfo ?: return
        if (info.apkUrl == null) {
            _ui.update { it.copy(updateError = "该版本没有可用的 APK 安装包，请前往 GitHub Release 下载") }
            return
        }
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
                val file = UpdateChecker.downloadApk(app, info) { pct ->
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

    fun clearError() {
        _ui.update { it.copy(error = null) }
    }

    private fun friendlyError(e: Exception): String = when (e) {
        is IOException -> "网络不可用或请求超时，请稍后重试"
        else -> e.message?.takeIf { it.isNotBlank() } ?: "未知错误"
    }

    companion object {
        private const val KEY_UPDATE_LAST_CHECK = "last_check"
    }
}