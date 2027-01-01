package com.qingyu.weather.i18n

import com.qingyu.weather.data.LunarCalendar
import com.qingyu.weather.tts.EdgeTtsOptions
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class I18nTest {

    @After
    fun resetLanguage() {
        I18n.setLanguage(AppLanguage.DEFAULT_ID)
    }

    @Test
    fun defaultLanguage_isChineseAndPassthrough() {
        I18n.setLanguage(null)
        assertEquals("zh", I18n.language)
        assertEquals("设置", I18n.tr("设置"))
        assertFalse(I18n.isEnglish)
    }

    @Test
    fun english_exactAndDynamicTranslations() {
        I18n.setLanguage("en")
        assertTrue(I18n.isEnglish)
        assertEquals("Settings", I18n.tr("设置"))
        assertEquals("Weather update failed: No network or request timed out. Please try again later., showing cached data",
            I18n.tr("天气更新失败：网络不可用或请求超时，请稍后重试，已保留上次缓存"))
        assertEquals("Level 3 · Moderate", I18n.tr("3级 · 中等"))
        assertEquals("US AQI 82 Moderate", I18n.tr("US AQI 82 良"))
        assertEquals("☔ Rain reminder for 长沙", I18n.tr("☔ 长沙 降雨提醒"))
        assertEquals("Rename city", I18n.tr("重命名城市"))
        assertEquals("Name cannot be empty", I18n.tr("名称不能为空"))
        assertEquals("Refresh Weather", I18n.tr("刷新天气"))
        assertEquals("Switch color theme", I18n.tr("切换颜色风格"))
        assertEquals("Switch font", I18n.tr("切换字体"))
    }

    @Test
    fun english_lunarCalendarFormats() {
        I18n.setLanguage("en")
        val date = LocalDate.of(2026, 12, 22)
        val line = LunarCalendar.dateLine(date, "周二")
        assertTrue("英文日期行：$line", line.startsWith("Dec 22"))
        assertTrue("英文日期行应含星期：$line", line.contains("Tue"))
        assertTrue("英文日期行应含农历：$line", line.contains("Lunar"))
        assertTrue("英文日期行应含冬至：$line", line.contains("Winter Solstice"))
        assertFalse("英文日期行不应残留中文：$line", I18n.hasCjk(line))
    }

    @Test
    fun chineseWeekdayLabels_areNotTranslated() {
        I18n.setLanguage(null)
        assertEquals("今天", I18n.formatWeekday("今天"))
        assertEquals("明天", I18n.formatWeekday("明天"))
        assertEquals("后天", I18n.formatWeekday("后天"))
        assertEquals("周六", I18n.formatWeekday("周六"))
        assertEquals("周日", I18n.formatWeekday("周日"))
    }

    @Test
    fun englishWeekdayLabels_areTranslated() {
        I18n.setLanguage("en")
        assertEquals("Today", I18n.formatWeekday("今天"))
        assertEquals("Tomorrow", I18n.formatWeekday("明天"))
        assertEquals("Day+2", I18n.formatWeekday("后天"))
        assertEquals("Sat", I18n.formatWeekday("周六"))
        assertEquals("Sun", I18n.formatWeekday("周日"))
    }

    @Test
    fun english_edgeVoiceMapping() {
        assertEquals("en-US-AriaNeural", EdgeTtsOptions.voiceForLanguage("zh-CN-XiaoxiaoNeural", true))
        assertEquals("zh-CN-XiaoxiaoNeural", EdgeTtsOptions.voiceForLanguage("zh-CN-XiaoxiaoNeural", false))
        assertTrue(EdgeTtsOptions.isKnownVoice("en-US-AriaNeural"))
    }
}