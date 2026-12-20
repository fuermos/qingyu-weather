package com.qingyu.weather.widget

import com.qingyu.weather.R

/**
 * 小组件可选的字体方案。
 *
 * 所有内置字体均采用 SIL Open Font License 1.1（OFL-1.1）授权，
 * 允许免费使用、修改与再分发（包括商业用途），不会触发商业字体版权问题。
 * 授权全文见 app/src/main/assets/licenses/ 目录。
 *
 * RemoteViews 不支持在运行时反射调用 setTypeface，因此每种字体都有对应的布局副本
 * （由基础布局 widget_*.xml 生成 widget_*_noto / _wenkai / _mono.xml）。
 */
enum class WidgetFont(
    val id: String,
    val label: String,
    val license: String
) {
    SYSTEM("system", "系统默认", "系统内置字体"),
    NOTO("noto", "思源黑体", "Noto Sans SC · SIL OFL 1.1"),
    WENKAI("wenkai", "霞鹜文楷", "LXGW WenKai Lite · SIL OFL 1.1"),
    MONO("mono", "等宽极客", "JetBrains Mono · SIL OFL 1.1");

    fun layoutId(kind: WidgetKind): Int = when (this) {
        SYSTEM -> kind.layoutId
        NOTO -> when (kind) {
            WidgetKind.MINI -> R.layout.widget_mini_noto
            WidgetKind.COMPACT -> R.layout.widget_compact_noto
            WidgetKind.SMALL -> R.layout.widget_small_noto
            WidgetKind.LARGE -> R.layout.widget_large_noto
            WidgetKind.FORECAST -> R.layout.widget_forecast_noto
            WidgetKind.FULL -> R.layout.widget_full_noto
        }
        WENKAI -> when (kind) {
            WidgetKind.MINI -> R.layout.widget_mini_wenkai
            WidgetKind.COMPACT -> R.layout.widget_compact_wenkai
            WidgetKind.SMALL -> R.layout.widget_small_wenkai
            WidgetKind.LARGE -> R.layout.widget_large_wenkai
            WidgetKind.FORECAST -> R.layout.widget_forecast_wenkai
            WidgetKind.FULL -> R.layout.widget_full_wenkai
        }
        MONO -> when (kind) {
            WidgetKind.MINI -> R.layout.widget_mini_mono
            WidgetKind.COMPACT -> R.layout.widget_compact_mono
            WidgetKind.SMALL -> R.layout.widget_small_mono
            WidgetKind.LARGE -> R.layout.widget_large_mono
            WidgetKind.FORECAST -> R.layout.widget_forecast_mono
            WidgetKind.FULL -> R.layout.widget_full_mono
        }
    }

    companion object {
        fun fromId(id: String?): WidgetFont =
            entries.firstOrNull { it.id == id } ?: SYSTEM

        fun next(id: String?): WidgetFont {
            val current = fromId(id)
            return entries[(current.ordinal + 1) % entries.size]
        }
    }
}