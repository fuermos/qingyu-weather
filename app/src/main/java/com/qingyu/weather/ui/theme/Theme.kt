package com.qingyu.weather.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/** 当前生效的 App 皮肤（永不包含 SYSTEM，SYSTEM 在 QingyuTheme 中已解析为深/浅）。 */
val LocalAppSkin = staticCompositionLocalOf { AppSkin.LIGHT_CARD }

@Composable
fun QingyuTheme(
    skinId: String,
    appFontSizeId: String = AppFontSize.STANDARD.id,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val skin = AppSkin.resolve(skinId, systemDark)
    val density = LocalDensity.current
    val appScale = AppFontSize.fromId(appFontSizeId).scale
    // 应用字号与系统字体缩放叠加；只覆盖 fontScale，dp 尺寸保持不变，避免布局被整体放大溢出。
    CompositionLocalProvider(
        LocalAppSkin provides skin,
        LocalDensity provides Density(density.density, density.fontScale * appScale)
    ) {
        MaterialTheme(
            colorScheme = skin.scheme,
            content = content
        )
    }
}

/** 全局皮肤背景：渐变 + 当前皮肤的原创抽象纹理，所有页面共用。 */
@Composable
fun SkinBackdrop(content: @Composable BoxScope.() -> Unit) {
    val skin = LocalAppSkin.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(skin.bgTop, skin.bgBottom)))
    ) {
        SkinPatternCanvas(
            pattern = skin.pattern,
            color = skin.patternColor,
            modifier = Modifier.matchParentSize()
        )
        content()
    }
}

/** 皮肤纹理：赛博网格、林境光斑、精灵圆点、史诗符文、少女气泡、国风远山，全部为原创程序绘制。 */
@Composable
fun SkinPatternCanvas(
    pattern: SkinPattern,
    color: Color,
    modifier: Modifier = Modifier
) {
    if (pattern == SkinPattern.None || color.alpha <= 0.001f) return
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        when (pattern) {
            SkinPattern.Grid -> {
                val step = 34.dp.toPx()
                val stroke = 1.dp.toPx()
                var x = 0f
                while (x <= w) {
                    drawLine(color, Offset(x, 0f), Offset(x, h), strokeWidth = stroke)
                    x += step
                }
                var y = 0f
                while (y <= h) {
                    drawLine(color, Offset(0f, y), Offset(w, y), strokeWidth = stroke)
                    y += step
                }
                val accent = color.copy(alpha = (color.alpha * 1.9f).coerceAtMost(0.55f))
                val lineW = 2.dp.toPx()
                drawLine(accent, Offset(w * 0.64f, 0f), Offset(w * 0.90f, h * 0.24f), strokeWidth = lineW)
                drawLine(accent, Offset(w * 0.82f, h * 0.26f), Offset(w * 0.68f, h * 0.26f), strokeWidth = lineW)
            }
            SkinPattern.Orbs -> {
                drawCircle(
                    color = color,
                    radius = w * 0.42f,
                    center = Offset(w * 0.90f, h * 0.04f)
                )
                drawCircle(
                    color = color.copy(alpha = color.alpha * 0.55f),
                    radius = w * 0.26f,
                    center = Offset(w * 0.04f, h * 0.90f)
                )
                drawCircle(
                    color = color.copy(alpha = (color.alpha * 1.6f).coerceAtMost(0.45f)),
                    radius = w * 0.30f,
                    center = Offset(w * 0.90f, h * 0.04f),
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
            SkinPattern.Dots -> {
                val stepX = 34.dp.toPx()
                val stepY = 30.dp.toPx()
                val radius = 2.4.dp.toPx()
                var row = 0
                var y = 12.dp.toPx()
                while (y < h) {
                    var x = if (row % 2 == 0) 10.dp.toPx() else 27.dp.toPx()
                    while (x < w) {
                        drawCircle(color, radius = radius, center = Offset(x, y))
                        x += stepX
                    }
                    row++
                    y += stepY
                }
            }
            SkinPattern.Runes -> {
                val cx = w * 0.86f
                val cy = h * 0.16f
                val r = minOf(w, h) * 0.10f
                val stroke = 1.6.dp.toPx()
                val diamond = Path().apply {
                    moveTo(cx, cy - r)
                    lineTo(cx + r * 0.85f, cy)
                    lineTo(cx, cy + r)
                    lineTo(cx - r * 0.85f, cy)
                    close()
                }
                drawPath(diamond, color, style = Stroke(width = stroke))
                val innerR = r * 0.55f
                val inner = Path().apply {
                    moveTo(cx, cy - innerR)
                    lineTo(cx + innerR * 0.85f, cy)
                    lineTo(cx, cy + innerR)
                    lineTo(cx - innerR * 0.85f, cy)
                    close()
                }
                drawPath(inner, color, style = Stroke(width = stroke * 0.8f))
                drawLine(color, Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = stroke * 0.7f)
                drawLine(color, Offset(cx - r * 0.85f, cy), Offset(cx + r * 0.85f, cy), strokeWidth = stroke * 0.7f)
                val chevronW = 18.dp.toPx()
                for (i in 0..2) {
                    val x = 22.dp.toPx() + i * 26.dp.toPx()
                    val y = h - 68.dp.toPx() - i * 18.dp.toPx()
                    drawLine(color, Offset(x, y), Offset(x + 12.dp.toPx(), y - chevronW * 0.7f), strokeWidth = stroke * 0.8f)
                    drawLine(color, Offset(x + 12.dp.toPx(), y - chevronW * 0.7f), Offset(x + 24.dp.toPx(), y), strokeWidth = stroke * 0.8f)
                }
            }
            SkinPattern.Bubbles -> {
                drawCircle(
                    color = color.copy(alpha = color.alpha * 0.55f),
                    radius = w * 0.34f,
                    center = Offset(w * 0.92f, h * 0.05f)
                )
                drawCircle(
                    color = color.copy(alpha = color.alpha * 0.42f),
                    radius = w * 0.26f,
                    center = Offset(w * 0.04f, h * 0.92f)
                )
                val stroke = Stroke(width = 1.6.dp.toPx())
                drawCircle(color, radius = 26.dp.toPx(), center = Offset(w * 0.82f, h * 0.16f), style = stroke)
                drawCircle(color, radius = 16.dp.toPx(), center = Offset(w * 0.70f, h * 0.25f), style = stroke)
                drawCircle(color, radius = 22.dp.toPx(), center = Offset(w * 0.10f, h * 0.72f), style = stroke)
                drawCircle(color.copy(alpha = color.alpha * 0.8f), radius = 11.dp.toPx(), center = Offset(w * 0.92f, h * 0.66f), style = stroke)
            }
            SkinPattern.Ink -> {
                val sun = color.copy(alpha = (color.alpha * 1.25f).coerceAtMost(0.30f))
                drawCircle(sun, radius = 38.dp.toPx(), center = Offset(w * 0.82f, h * 0.13f))
                val far = Path().apply {
                    moveTo(0f, h * 0.88f)
                    cubicTo(w * 0.20f, h * 0.82f, w * 0.38f, h * 0.92f, w * 0.60f, h * 0.86f)
                    cubicTo(w * 0.76f, h * 0.82f, w * 0.90f, h * 0.80f, w, h * 0.86f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(far, color.copy(alpha = color.alpha * 0.55f))
                val near = Path().apply {
                    moveTo(0f, h * 0.93f)
                    cubicTo(w * 0.22f, h * 0.88f, w * 0.42f, h * 0.97f, w * 0.66f, h * 0.92f)
                    cubicTo(w * 0.82f, h * 0.88f, w * 0.92f, h * 0.90f, w, h * 0.93f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(near, color)
            }
            SkinPattern.None -> Unit
        }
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

    /** 温度区间条渐变色。 */
    fun tempBarGradient(): List<Color> = listOf(
        Color(0xFF5AB2FF), Color(0xFF8FD3F4), Color(0xFFFFC46B), Color(0xFFFF8E53)
    )
}