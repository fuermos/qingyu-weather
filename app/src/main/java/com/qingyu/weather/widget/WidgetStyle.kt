package com.qingyu.weather.widget

import android.content.Context
import android.content.res.Configuration
import com.qingyu.weather.R

/**
 * 桌面小组件的配色风格。所有颜色与背景都为应用内置资源，不依赖网络。
 * 旧版本保存的 "dark" / "light" 仍然可以直接识别。
 */
enum class WidgetStyle(
    val id: String,
    val label: String,
    val bgRes: Int,
    val buttonBgRes: Int,
    val dividerBgRes: Int,
    val gradientStart: String,
    val gradientEnd: String,
    val title: String,
    val desc: String,
    val secondary: String,
    val muted: String,
    val aqi: String,
    val rain: String,
    val hour: String,
    val day: String,
    val refresh: String,
    val darkBackground: Boolean
) {
    DARK(
        id = "dark",
        label = "深色玻璃",
        bgRes = R.drawable.widget_bg,
        buttonBgRes = R.drawable.widget_btn_dark,
        dividerBgRes = R.drawable.widget_divider_dark,
        gradientStart = "#F2162B4D",
        gradientEnd = "#F22B5F8A",
        title = "#FFFFFF",
        desc = "#F2FFFFFF",
        secondary = "#CCFFFFFF",
        muted = "#99FFFFFF",
        aqi = "#FFD166",
        rain = "#FFD166",
        hour = "#E6FFFFFF",
        day = "#F2FFFFFF",
        refresh = "#CCFFFFFF",
        darkBackground = true
    ),
    LIGHT(
        id = "light",
        label = "浅色卡片",
        bgRes = R.drawable.widget_bg_light,
        buttonBgRes = R.drawable.widget_btn_light,
        dividerBgRes = R.drawable.widget_divider_light,
        gradientStart = "#FAFFFFFF",
        gradientEnd = "#F2E7F1FC",
        title = "#10233F",
        desc = "#E610233F",
        secondary = "#CC1F3350",
        muted = "#9966809E",
        aqi = "#B36B00",
        rain = "#B45309",
        hour = "#E61F3350",
        day = "#F21F3350",
        refresh = "#CC1F3350",
        darkBackground = false
    ),
    SUNSET(
        id = "sunset",
        label = "暖阳橘",
        bgRes = R.drawable.widget_bg_sunset,
        buttonBgRes = R.drawable.widget_btn_sunset,
        dividerBgRes = R.drawable.widget_divider_sunset,
        gradientStart = "#FFFFF6E8",
        gradientEnd = "#FCFCE2B8",
        title = "#4A2412",
        desc = "#E64A2412",
        secondary = "#CC6B3418",
        muted = "#997A4A2A",
        aqi = "#B45309",
        rain = "#C2410C",
        hour = "#E65A2B12",
        day = "#F24A2412",
        refresh = "#CC5A2B12",
        darkBackground = false
    ),
    OCEAN(
        id = "ocean",
        label = "深海蓝",
        bgRes = R.drawable.widget_bg_ocean,
        buttonBgRes = R.drawable.widget_btn_ocean,
        dividerBgRes = R.drawable.widget_divider_ocean,
        gradientStart = "#FF0B2533",
        gradientEnd = "#FF124A5E",
        title = "#FFFFFF",
        desc = "#F2FFFFFF",
        secondary = "#CCFFFFFF",
        muted = "#99D7F4FF",
        aqi = "#8DE8FF",
        rain = "#8DE8FF",
        hour = "#E6FFFFFF",
        day = "#F2FFFFFF",
        refresh = "#CCFFFFFF",
        darkBackground = true
    ),
    MONO(
        id = "mono",
        label = "极简灰",
        bgRes = R.drawable.widget_bg_mono,
        buttonBgRes = R.drawable.widget_btn_mono,
        dividerBgRes = R.drawable.widget_divider_mono,
        gradientStart = "#FFFFFFFF",
        gradientEnd = "#FFF1F3F5",
        title = "#111827",
        desc = "#E6111827",
        secondary = "#CC374151",
        muted = "#996B7280",
        aqi = "#111827",
        rain = "#374151",
        hour = "#E6374151",
        day = "#F2111827",
        refresh = "#CC374151",
        darkBackground = false
    ),
    AUTO(
        id = "auto",
        label = "跟随系统",
        // 仅作为兜底；实际渲染由 resolve() 按系统深浅色选择 DARK 或 LIGHT。
        bgRes = R.drawable.widget_bg_light,
        buttonBgRes = R.drawable.widget_btn_light,
        dividerBgRes = R.drawable.widget_divider_light,
        gradientStart = "#FAFFFFFF",
        gradientEnd = "#F2E7F1FC",
        title = "#10233F",
        desc = "#E610233F",
        secondary = "#CC1F3350",
        muted = "#9966809E",
        aqi = "#B36B00",
        rain = "#B45309",
        hour = "#E61F3350",
        day = "#F21F3350",
        refresh = "#CC1F3350",
        darkBackground = false
    );

    companion object {
        fun fromId(id: String?): WidgetStyle =
            entries.firstOrNull { it.id == id } ?: DARK

        /** 解析「跟随系统」：系统夜间模式用深色玻璃，否则用浅色卡片。 */
        fun resolve(context: Context, id: String?): WidgetStyle {
            val selected = fromId(id)
            if (selected != AUTO) return selected
            val night = (context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            return if (night) DARK else LIGHT
        }

        fun next(id: String?): WidgetStyle {
            val current = fromId(id)
            return entries[(current.ordinal + 1) % entries.size]
        }
    }
}