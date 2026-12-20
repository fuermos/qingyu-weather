package com.qingyu.weather.ui.theme

/**
 * 应用内字体大小档位。
 *
 * 通过 Compose 的 LocalDensity.fontScale 乘到系统字体缩放上，整个 App 的 sp 文字都会同步变化，
 * 会与系统「字体大小」设置叠加。默认 STANDARD（100%）。
 */
enum class AppFontSize(
    val id: String,
    val label: String,
    val scale: Float
) {
    SMALL("small", "小", 0.90f),
    STANDARD("standard", "标准", 1.00f),
    LARGE("large", "大", 1.12f),
    XLARGE("xlarge", "特大", 1.25f);

    val percentText: String get() = "${(scale * 100).toInt()}%"

    companion object {
        fun fromId(id: String?): AppFontSize =
            entries.firstOrNull { it.id == id } ?: STANDARD
    }
}