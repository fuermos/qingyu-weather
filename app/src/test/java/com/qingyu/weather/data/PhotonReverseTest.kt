package com.qingyu.weather.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhotonReverseTest {
    private fun feature(
        city: String = "",
        county: String = "",
        district: String = "",
        state: String = "湖南省",
        country: String = "中国"
    ): String = """
        {"features":[{"properties":{
          "city":"$city","county":"$county","district":"$district",
          "state":"$state","country":"$country"
        }}]}
    """.trimIndent()

    @Test
    fun ningxiangResolvesToCountyLevelCity() {
        val place = PhotonReverse.parse(
            feature(city = "宁乡市", county = "宁乡市", district = "玉潭街道")
        )
        assertEquals("宁乡市", place?.name)
        assertEquals("湖南省 · 中国", place?.affiliation)
        assertEquals("宁乡", OpenMeteoWeatherApi.cleanCityName(place?.name.orEmpty()))
    }

    @Test
    fun urbanChangshaCollapsesDistrictToPrefectureCity() {
        val place = PhotonReverse.parse(
            feature(city = "芙蓉区", county = "长沙市", district = "定王台街道")
        )
        assertEquals("长沙市", place?.name)
        assertEquals("湖南省 · 中国", place?.affiliation)
        assertEquals("长沙", OpenMeteoWeatherApi.cleanCityName(place?.name.orEmpty()))
    }

    @Test
    fun standaloneDistrictKeepsDistrictName() {
        val place = PhotonReverse.parse(
            feature(city = "岳麓区", county = "岳麓区", district = "天顶街道")
        )
        assertEquals("岳麓区", place?.name)
        assertEquals("湖南省 · 中国", place?.affiliation)
    }

    @Test
    fun countyLevelCityBeatsStreetName() {
        val place = PhotonReverse.parse(
            feature(city = "淮川街道", county = "浏阳市", district = "")
        )
        assertEquals("浏阳市", place?.name)
        assertEquals("湖南省 · 中国", place?.affiliation)
    }

    @Test
    fun countyInDistrictFieldBeatsPrefectureCity() {
        val place = PhotonReverse.parse(
            feature(city = "石家庄市", county = "", district = "正定县", state = "河北省")
        )
        assertEquals("正定县", place?.name)
        assertEquals("石家庄市 · 河北省 · 中国", place?.affiliation)
    }

    @Test
    fun emptyOrBrokenResponseReturnsNull() {
        assertNull(PhotonReverse.parse("""{"features":[]}"""))
        assertNull(PhotonReverse.parse("not json"))
    }
}