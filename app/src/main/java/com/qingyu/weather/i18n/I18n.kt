package com.qingyu.weather.i18n

import java.util.Locale

/**
 * 轻量多语言运行时：
 * - 默认语言为简体中文；代码内中文文案是唯一源文案，无需为每种语言复制布局。
 * - English 通过「精确词条 + 动态句式」翻译；未命中时原样回退中文，保证不崩溃。
 * - 语言切换后调用方刷新界面/组件即可；不依赖系统 locale，默认始终中文。
 */
object I18n {
    @Volatile
    var language: String = AppLanguage.DEFAULT_ID
        private set

    val isEnglish: Boolean get() = language == AppLanguage.EN.id

    fun setLanguage(id: String?) {
        language = AppLanguage.normalize(id)
    }

    /** 翻译一段中文文案；非英文模式直接返回原文。 */
    fun tr(text: String): String {
        if (!isEnglish || text.isEmpty()) return text
        return EnglishPack.translate(text)
    }

    /** 动态文本中的数字/时间/日期等通用本地化，供常规翻译与语言包复用。 */
    fun formatWeekday(day: String): String {
        if (!isEnglish) return day
        return when (day) {
            "今天" -> "Today"
            "明天" -> "Tomorrow"
            "后天" -> "Day+2"
            "昨天" -> "Yesterday"
            "周一" -> "Mon"
            "周二" -> "Tue"
            "周三" -> "Wed"
            "周四" -> "Thu"
            "周五" -> "Fri"
            "周六" -> "Sat"
            "周日", "周天" -> "Sun"
            else -> day
        }
    }

    fun hasCjk(text: String): Boolean = text.any { it in '\u4E00'..'\u9FFF' }

    /** 数字保留 0 位小数用于温度/百分比等紧凑场景。 */
    fun formatInt(value: Double): String = String.format(Locale.US, "%.0f", value)
}