package com.qingyu.weather.widget

import com.qingyu.weather.R

/**
 * 桌面小组件背景透明度档位（全局生效）。
 *
 * 通过预先生成的同色系渐变 drawable 调整背景 alpha，文字与按钮保持清晰可读；
 * 默认 100% 使用原背景，不改变旧版本观感。
 */
enum class WidgetOpacity(
    val id: String,
    val label: String,
    val percent: Int
) {
    FULL("100", "100%", 100),
    EIGHTY("80", "80%", 80),
    SIXTY("60", "60%", 60),
    FORTY("40", "40%", 40);

    val percentText: String get() = "$percent%"

    fun backgroundRes(style: WidgetStyle): Int = when (style) {
        WidgetStyle.DARK -> when (this) {
            FULL -> R.drawable.widget_bg
            EIGHTY -> R.drawable.widget_bg_dark_80
            SIXTY -> R.drawable.widget_bg_dark_60
            FORTY -> R.drawable.widget_bg_dark_40
        }
        WidgetStyle.LIGHT, WidgetStyle.AUTO -> when (this) {
            FULL -> R.drawable.widget_bg_light
            EIGHTY -> R.drawable.widget_bg_light_80
            SIXTY -> R.drawable.widget_bg_light_60
            FORTY -> R.drawable.widget_bg_light_40
        }
        WidgetStyle.SUNSET -> when (this) {
            FULL -> R.drawable.widget_bg_sunset
            EIGHTY -> R.drawable.widget_bg_sunset_80
            SIXTY -> R.drawable.widget_bg_sunset_60
            FORTY -> R.drawable.widget_bg_sunset_40
        }
        WidgetStyle.OCEAN -> when (this) {
            FULL -> R.drawable.widget_bg_ocean
            EIGHTY -> R.drawable.widget_bg_ocean_80
            SIXTY -> R.drawable.widget_bg_ocean_60
            FORTY -> R.drawable.widget_bg_ocean_40
        }
        WidgetStyle.MONO -> when (this) {
            FULL -> R.drawable.widget_bg_mono
            EIGHTY -> R.drawable.widget_bg_mono_80
            SIXTY -> R.drawable.widget_bg_mono_60
            FORTY -> R.drawable.widget_bg_mono_40
        }
    }

    companion object {
        fun fromId(id: String?): WidgetOpacity =
            entries.firstOrNull { it.id == id } ?: FULL
    }
}