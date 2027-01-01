package com.qingyu.weather.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class WeatherBackupCodecTest {

    private val changsha = City("open_meteo:1795565", "长沙", "湖南", 28.1987, 112.9709, "1795565")
    private val beijing = City("open_meteo:1816670", "北京", "北京", 39.9075, 116.3972, "1816670")

    private fun sampleData() = WeatherBackupData(
        appVersion = "1.16.0",
        exportedAt = 1798339016000L,
        cities = listOf(changsha, beijing),
        activeCityId = beijing.id,
        settings = BackupSettings(
            dataSource = "xiaomi",
            timeZoneMode = "auto",
            appSkin = "forest_adventure",
            language = "en",
            refreshMinutes = 30,
            appFontSize = "xlarge",
            widgetFontSize = "xxlarge",
            widgetOpacity = "60",
            widgetDefaultStyle = "ocean",
            widgetDefaultFont = "wenkai",
            notifyAlertsEnabled = false,
            notifyRainEnabled = true,
            notifyChangeEnabled = false,
            alertMinLevel = "red",
            alertTypes = setOf("暴雨", "高温"),
            rainProbThreshold = 70,
            changeTempThreshold = 8,
            changePrecipThreshold = 50,
            voiceAlertsEnabled = false,
            ttsEngine = "edge",
            ttsVoice = "zh-CN-YunxiNeural",
            ttsMiliVoice = "linxi",
            alarmEnabled = true,
            alarmHour = 6,
            alarmMinute = 20,
            alarmRepeat = "weekdays",
            earthquakeEnabled = true,
            earthquakeMinMag = 5.5f,
            earthquakeMaxDistanceKm = 700,
            stepSyncEnabled = true,
            stepSyncHost = "192.168.0.14:8765"
        )
    )

    private fun expectIllegalMessage(expected: String, raw: String) {
        try {
            WeatherBackupCodec.parse(raw)
            fail("应当拒绝无效备份：$raw")
        } catch (e: IllegalArgumentException) {
            assertEquals(expected, e.message)
        }
    }

    @Test
    fun encodeAndParse_roundTripPreservesCitiesAndSettings() {
        val data = sampleData()
        val parsed = WeatherBackupCodec.parse(WeatherBackupCodec.encode(data))

        assertEquals(data, parsed)
        assertTrue(WeatherBackupCodec.encode(data).contains("\"format\": \"qingyu-weather-backup\""))
    }

    @Test
    fun parse_rejectsInvalidFormatOrNewerSchema() {
        expectIllegalMessage("这不是有效的 JSON 备份文件", "{not json")
        expectIllegalMessage("不是晴屿天气备份文件", "{\"format\":\"other\",\"schema\":1}")
        expectIllegalMessage(
            "备份文件版本过新，请先升级晴屿天气",
            """{"format":"qingyu-weather-backup","schema":2,"cities":[]}"""
        )
        expectIllegalMessage(
            "备份文件缺少版本信息",
            """{"format":"qingyu-weather-backup","cities":[]}"""
        )
    }

    @Test
    fun parse_rejectsMissingEmptyInvalidOrDuplicateCities() {
        val base = """{"format":"qingyu-weather-backup","schema":1,"settings":{}}"""
        expectIllegalMessage("备份文件缺少城市数据", base)
        expectIllegalMessage(
            "备份文件中没有城市数据",
            """{"format":"qingyu-weather-backup","schema":1,"cities":[],"settings":{}}"""
        )
        expectIllegalMessage(
            "备份文件中的城市数据不完整",
            """{"format":"qingyu-weather-backup","schema":1,"cities":[{"id":"a","name":"长沙","lat":28.2,"lon":112.9}],"settings":{}}"""
        )
        expectIllegalMessage(
            "备份文件中的城市数据格式不正确",
            """{"format":"qingyu-weather-backup","schema":1,"cities":[{"id":"a","name":"长沙","locationKey":"1","lat":128.2,"lon":112.9}],"settings":{}}"""
        )
        val city = """{"id":"a","name":"长沙","affiliation":"","locationKey":"1","lat":28.2,"lon":112.9}"""
        expectIllegalMessage(
            "备份文件中存在重复城市",
            """{"format":"qingyu-weather-backup","schema":1,"cities":[$city,$city],"settings":{}}"""
        )
    }

    @Test
    fun parse_normalizesActiveCityAndDefaultsMissingSettings() {
        val raw = """
            {
              "format": "qingyu-weather-backup",
              "schema": 1,
              "cities": [
                {"id":"a","name":"长沙","affiliation":"湖南","locationKey":"1","lat":28.2,"lon":112.9},
                {"id":"b","name":"北京","affiliation":"北京","locationKey":"2","lat":39.9,"lon":116.4}
              ],
              "activeCityId": "missing",
              "settings": {
                "rainProbThreshold": 999,
                "alarmHour": 99,
                "alertMinLevel": "weird",
                "alertTypes": ["暴雨", "不存在"],
                "earthquakeMinMag": 99,
                "refreshMinutes": 99
              }
            }
        """.trimIndent()
        val parsed = WeatherBackupCodec.parse(raw)

        assertEquals("a", parsed.activeCityId)
        assertEquals("未知", parsed.appVersion)
        assertEquals(60, parsed.settings.refreshMinutes)
        assertEquals(90, parsed.settings.rainProbThreshold)
        assertEquals(23, parsed.settings.alarmHour)
        assertEquals("orange", parsed.settings.alertMinLevel)
        assertEquals(setOf("暴雨"), parsed.settings.alertTypes)
        assertEquals(7.0f, parsed.settings.earthquakeMinMag, 0.0001f)
        assertFalse(parsed.settings.alarmEnabled)
    }

    @Test
    fun parse_rejectsOversizedFile() {
        val huge = " ".repeat(WeatherBackupCodec.MAX_FILE_BYTES + 1)
        expectIllegalMessage("备份文件过大，请选择 512KB 以内的文件", huge)
    }
}