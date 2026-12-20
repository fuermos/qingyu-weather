package com.qingyu.weather.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

private val LightColors = lightColorScheme(
    primary = Color(0xFF1E6FD9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9E9FF),
    onPrimaryContainer = Color(0xFF0B3B7A),
    secondary = Color(0xFF2E9E8F),
    onSecondary = Color.White,
    background = Color(0xFFF2F6FB),
    onBackground = Color(0xFF10233F),
    surface = Color.White,
    onSurface = Color(0xFF10233F),
    surfaceVariant = Color(0xFFEDF3FA),
    onSurfaceVariant = Color(0xFF66768C),
    outline = Color(0xFFD6E0EC),
    error = Color(0xFFD64545)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6DB7FF),
    onPrimary = Color(0xFF06264A),
    primaryContainer = Color(0xFF1B3A66),
    onPrimaryContainer = Color(0xFFD9E9FF),
    secondary = Color(0xFF6FD1C1),
    onSecondary = Color(0xFF05322C),
    background = Color(0xFF0D1626),
    onBackground = Color(0xFFF2F6FB),
    surface = Color(0xFF162235),
    onSurface = Color(0xFFF2F6FB),
    surfaceVariant = Color(0xFF213149),
    onSurfaceVariant = Color(0xFFA7B6CA),
    outline = Color(0xFF344760),
    error = Color(0xFFFF8A8A)
)

@Composable
fun QingyuTheme(
    themeMode: String,
    appFontSizeId: String = AppFontSize.STANDARD.id,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
    val density = LocalDensity.current
    val appScale = AppFontSize.fromId(appFontSizeId).scale
    // 应用字号与系统字体缩放叠加；只覆盖 fontScale，dp 尺寸保持不变，避免布局被整体放大溢出。
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale * appScale)
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            content = content
        )
    }
}

object WeatherPalette {
    fun aqiColor(aqi: Int): Color = when {
        aqi <= 50 -> Color(0xFF19B786)
        aqi <= 100 -> Color(0xFFE8B52C)
        aqi <= 150 -> Color(0xFFF28C28)
        aqi <= 200 -> Color(0xFFE85252)
        aqi <= 300 -> Color(0xFF9B59B6)
        else -> Color(0xFF8E2B2B)
    }

    fun alertColor(level: String): Color = when {
        level.contains("红") -> Color(0xFFD7302A)
        level.contains("橙") || level.contains("橘") -> Color(0xFFF98A1E)
        level.contains("黄") -> Color(0xFFE0B400)
        level.contains("蓝") -> Color(0xFF3364FF)
        else -> Color(0xFF6B7A90)
    }

    /** 首页主视觉渐变：按天气现象与昼夜区分。 */
    fun heroGradient(code: Int, isNight: Boolean): List<Color> {
        if (isNight) {
            return when {
                code in listOf(4, 5) -> listOf(Color(0xFF16162B), Color(0xFF33335C), Color(0xFF4B4B78))
                code >= 3 && code <= 31 -> listOf(Color(0xFF0E1B30), Color(0xFF223B57), Color(0xFF3A5A76))
                else -> listOf(Color(0xFF0B1730), Color(0xFF1A3359), Color(0xFF2B4F7E))
            }
        }
        return when {
            code in listOf(4, 5) -> listOf(Color(0xFF2A2D4A), Color(0xFF4A4E75), Color(0xFF6B7199))
            code == 0 -> listOf(Color(0xFF1D6FD8), Color(0xFF3F9BE8), Color(0xFF7CC4F2))
            code == 1 -> listOf(Color(0xFF3A78BE), Color(0xFF63A4D8), Color(0xFF9DCBE8))
            code == 2 -> listOf(Color(0xFF526E8A), Color(0xFF7D98B0), Color(0xFFAEC2D2))
            code in listOf(13, 14, 15, 16, 17, 26, 27, 28) ->
                listOf(Color(0xFF5B829A), Color(0xFF8FB1C4), Color(0xFFC6DBE6))
            code in listOf(18, 53, 54, 55, 56) ->
                listOf(Color(0xFF5C6672), Color(0xFF87919C), Color(0xFFB4BDC6))
            code in listOf(20, 29, 30, 31) ->
                listOf(Color(0xFF8A6A42), Color(0xFFB08E5F), Color(0xFFD3B587))
            code in listOf(7, 8, 9, 10, 11, 12, 21, 22, 23, 24, 25, 19, 6, 3) ->
                listOf(Color(0xFF2F4D63), Color(0xFF4E7188), Color(0xFF7FA0B2))
            else -> listOf(Color(0xFF2D6CB5), Color(0xFF5897D0), Color(0xFF95C2E3))
        }
    }

    /** 温度区间条渐变色。 */
    fun tempBarGradient(): List<Color> = listOf(
        Color(0xFF5AB2FF), Color(0xFF8FD3F4), Color(0xFFFFC46B), Color(0xFFFF8E53)
    )
}