package com.qingyu.weather.widget

/**
 * 桌面小组件字体大小档位（全局生效）。
 *
 * RemoteViews 不能直接改布局里的 textSize，由 [WidgetUpdater] 使用
 * `RemoteViews.setTextViewTextSize(..., COMPLEX_UNIT_DIP, 基准字号 × scale)` 逐个控件缩放。
 * 由于组件高度按桌面网格固定，最大档位控制在 120%，避免 4×4 多日行被裁切；
 * 同时组件文字不随系统字体大小放大，防止「特大组件字号 + 系统最大字体」叠加后溢出。
 */
enum class WidgetFontSize(
    val id: String,
    val label: String,
    val scale: Float
) {
    SMALL("small", "小", 0.85f),
    STANDARD("standard", "标准", 1.00f),
    LARGE("large", "大", 1.10f),
    XLARGE("xlarge", "特大", 1.20f);

    val percentText: String get() = "${(scale * 100).toInt()}%"

    companion object {
        fun fromId(id: String?): WidgetFontSize =
            entries.firstOrNull { it.id == id } ?: STANDARD
    }
}