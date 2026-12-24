package com.qingyu.weather.widget

/**
 * 桌面小组件字体大小档位（全局生效）。
 *
 * RemoteViews 不能直接改布局里的 textSize，由 [WidgetUpdater] 使用
 * `RemoteViews.setTextViewTextSize(..., COMPLEX_UNIT_DIP, 基准字号 × scale)` 逐个控件缩放。
 * 由于组件高度按桌面网格固定，[WidgetUpdater] 会按组件尺寸限制次要文字的最大放大比例，
 * 并在超大字号时精简最次要的信息（4×4 的降雨提示、4×2 的日期行、4×1 的 AQI/时间），避免多日行被裁切；
 * 同时组件文字不随系统字体大小放大，防止「超大组件字号 + 系统最大字体」叠加后溢出。
 */
enum class WidgetFontSize(
    val id: String,
    val label: String,
    val scale: Float
) {
    SMALL("small", "小", 0.85f),
    STANDARD("standard", "标准", 1.00f),
    LARGE("large", "大", 1.15f),
    XLARGE("xlarge", "特大", 1.35f),
    XXLARGE("xxlarge", "超大", 2.00f);

    val percentText: String get() = "${(scale * 100).toInt()}%"

    /**
     * 预览画布允许的字体缩放。预览用统一 fontScale 近似展示，真实组件会按主/次文字分档放大，
     * 这里按组件尺寸取安全上限，避免预览文字溢出卡片。
     */
    fun previewScaleFor(kind: WidgetKind): Float = when (kind) {
        WidgetKind.MINI, WidgetKind.COMPACT -> minOf(scale, 1.20f)
        WidgetKind.SMALL -> minOf(scale, 1.40f)
        WidgetKind.LARGE -> minOf(scale, 1.25f)
        WidgetKind.FORECAST -> minOf(scale, 1.45f)
        WidgetKind.FULL -> minOf(scale, 1.40f)
    }

    companion object {
        fun fromId(id: String?): WidgetFontSize =
            entries.firstOrNull { it.id == id } ?: STANDARD
    }
}