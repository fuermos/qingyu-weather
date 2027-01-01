package com.qingyu.weather.data

import android.content.Context

/** 统一调度天气数据源，设置中切换后即时生效。 */
object WeatherProvider {
    suspend fun searchCity(query: String, source: WeatherSource): List<City> = when (source) {
        WeatherSource.OPEN_METEO -> OpenMeteoWeatherApi.searchCity(query)
        WeatherSource.XIAOMI -> XiaomiWeatherApi.searchCity(query)
    }

    suspend fun geoCity(
        context: Context,
        lat: Double,
        lon: Double,
        source: WeatherSource
    ): City? = when (source) {
        WeatherSource.OPEN_METEO -> OpenMeteoWeatherApi.geoCity(context, lat, lon)
        WeatherSource.XIAOMI -> XiaomiWeatherApi.geoCity(lat, lon)
    }

    suspend fun fetchWeather(
        city: City,
        source: WeatherSource,
        timeZoneMode: TimeZoneMode = TimeZoneMode.CHINA
    ): WeatherFetch = when (source) {
        WeatherSource.OPEN_METEO -> OpenMeteoWeatherApi.fetchWeather(city, timeZoneMode)
        WeatherSource.XIAOMI -> XiaomiWeatherApi.fetchWeather(city)
    }

    fun parseCached(
        source: WeatherSource,
        city: City,
        raw: String,
        fetchedAt: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): WeatherData? {
        val parsed = when (source) {
            WeatherSource.OPEN_METEO -> OpenMeteoWeatherApi.parse(city, raw, fetchedAt)
            WeatherSource.XIAOMI -> WeatherParser.parse(city, raw, fetchedAt)
        }
        return parsed?.let { WeatherDayAlignment.align(it, nowMillis) }
    }
}