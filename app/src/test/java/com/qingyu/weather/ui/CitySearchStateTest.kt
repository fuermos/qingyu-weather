package com.qingyu.weather.ui

import com.qingyu.weather.data.City
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CitySearchStateTest {

    private val city = City("open_meteo:1795565", "长沙", "湖南", 28.1987, 112.9709, "1795565")

    @Test
    fun typingOrClearing_clearsOldSearchAndPageErrors() {
        val old = WeatherUiState(
            error = "定位失败：网络不可用",
            searchQuery = "广州",
            searchError = "搜索失败：网络不可用或请求超时，请稍后重试",
            searchResults = listOf(city)
        )

        val typing = old.beginSearch("北京")
        assertEquals("北京", typing.searchQuery)
        assertTrue(typing.searching)
        assertNull(typing.searchError)
        assertNull(typing.error)

        val failed = typing.failSearch("北京", "搜索失败：网络不可用或请求超时，请稍后重试")
        assertEquals("搜索失败：网络不可用或请求超时，请稍后重试", failed.searchError)
        assertNull(failed.error)
        assertTrue(failed.searchResults.isEmpty())
        assertFalse(failed.searching)

        val cleared = failed.beginSearch("")
        assertEquals("", cleared.searchQuery)
        assertFalse(cleared.searching)
        assertNull(cleared.searchError)
        assertNull(cleared.error)
        assertTrue(cleared.searchResults.isEmpty())
    }

    @Test
    fun staleSearchFailure_isIgnoredAfterQueryChanged() {
        val current = WeatherUiState(searchQuery = "长沙", searching = true)
        val after = current.failSearch("北京", "搜索失败：旧请求")

        assertEquals(current, after)
        assertNull(after.searchError)
        assertTrue(after.searching)
    }

    @Test
    fun searchSuccess_clearsPreviousErrorAndShowsResults() {
        val failed = WeatherUiState(
            searchQuery = "北京",
            searching = true,
            searchError = "搜索失败：网络不可用"
        )
        val success = failed.finishSearch("北京", listOf(city))

        assertEquals(listOf(city), success.searchResults)
        assertFalse(success.searching)
        assertNull(success.searchError)
        assertNull(WeatherUiState().searchError)
    }
}