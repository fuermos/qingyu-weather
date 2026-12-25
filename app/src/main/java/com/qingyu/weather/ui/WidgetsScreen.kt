package com.qingyu.weather.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.qingyu.weather.i18n.AppText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.LocalTextStyle
import com.qingyu.weather.data.WeatherRepository
import com.qingyu.weather.widget.WidgetFont
import com.qingyu.weather.widget.WidgetFontSize
import com.qingyu.weather.widget.WidgetOpacity
import com.qingyu.weather.widget.WidgetKind
import com.qingyu.weather.widget.WidgetPinHelper
import com.qingyu.weather.widget.WidgetStyle
import com.qingyu.weather.widget.previewFontFamily

private data class WidgetSpec(
    val kind: WidgetKind,
    val title: String,
    val size: String,
    val desc: String
)

private val widgetSpecs = listOf(
    WidgetSpec(WidgetKind.MINI, "迷你条", "2×1", "图标、温度与城市，带换肤 ◐ 与刷新按钮"),
    WidgetSpec(WidgetKind.COMPACT, "紧凑条", "4×1", "城市、温度、明天天气与 AQI，带换肤 / 字体 / 刷新按钮"),
    WidgetSpec(WidgetKind.SMALL, "当前天气", "2×2", "当前天气 + 未来 2 天，桌面角落也清爽"),
    WidgetSpec(WidgetKind.LARGE, "综合天气", "4×2", "实况 + 逐小时 + 未来 3 天，带换肤 / 字体 / 刷新"),
    WidgetSpec(WidgetKind.FORECAST, "多日预报", "4×3", "实况 + 逐小时 + 未来 5 天多日预报"),
    WidgetSpec(WidgetKind.FULL, "大号多日", "4×4", "实况 + 逐小时 + 短临降水 + 未来 6 天")
)

private const val MANUAL_GUIDE =
    "当前桌面不支持一键添加。请长按桌面空白处 → 小组件（或「卡片」）→ 找到「晴屿天气」→ 选择对应尺寸手动添加。"

private data class PreviewColors(
    val title: Color,
    val desc: Color,
    val secondary: Color,
    val muted: Color,
    val aqi: Color,
    val rain: Color,
    val hour: Color,
    val day: Color,
    val buttonBg: Color
)

private val LocalPreviewStyle = staticCompositionLocalOf { WidgetStyle.DARK }
private val LocalPreviewFont = staticCompositionLocalOf { WidgetFont.SYSTEM }

private fun parseHexColor(hex: String): Color = Color(android.graphics.Color.parseColor(hex))

private fun previewColors(style: WidgetStyle): PreviewColors = PreviewColors(
    title = parseHexColor(style.title),
    desc = parseHexColor(style.desc),
    secondary = parseHexColor(style.secondary),
    muted = parseHexColor(style.muted),
    aqi = parseHexColor(style.aqi),
    rain = parseHexColor(style.rain),
    hour = parseHexColor(style.hour),
    day = parseHexColor(style.day),
    buttonBg = if (style.darkBackground) Color.White.copy(alpha = 0.16f) else Color(0xFF10233F).copy(alpha = 0.09f)
)

@Composable
fun WidgetsScreen(
    onBack: () -> Unit,
    widgetFontSizeId: String,
    onWidgetFontSizeChange: (String) -> Unit,
    widgetOpacityId: String = WidgetOpacity.FULL.id,
    onWidgetOpacityChange: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val repo = remember { WeatherRepository(context.applicationContext) }
    var hint by remember { mutableStateOf<String?>(null) }
    var selectedStyleId by remember { mutableStateOf(repo.getWidgetDefaultStyle()) }
    var selectedFontId by remember { mutableStateOf(repo.getWidgetDefaultFont()) }
    val selectedStyle = WidgetStyle.resolve(context, selectedStyleId)
    val selectedFont = WidgetFont.fromId(selectedFontId)
    val selectedFontSize = WidgetFontSize.fromId(widgetFontSizeId)
    val selectedOpacity = WidgetOpacity.fromId(widgetOpacityId)
    val supported = remember { WidgetPinHelper.isSupported(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 6.dp, bottom = 28.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                "桌面小组件",
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Text(
            "点一下直接放到桌面；5 套配色 + 跟随系统、4 款开源字体、5 档字号、4 档背景透明度，每个组件可单独设置配色与字体。点组件上的城市名（带 ›）或天气内容进入应用；桌面上的 ◐ 换风格、Aa 换字体、↻ 刷新天气，都不会打开应用。\n\n字号支持最高 200%：超大档面向老人/大字号需求，4×4 / 4×3 / 4×2 会把温度、天气描述和主要预报放大到约 170%–200%，并自动收起逐小时、AQI、降雨提示等次要行；4×1 在超大档收起图标、AQI/时间和换肤按钮，温度最高 180%；2×1 受宽度限制温度最高 155%。\n\n组件落在哪一屏由手机桌面启动器决定，系统接口无法指定第一屏；如果没有落在第一屏，长按组件拖到第一屏即可。",
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 10.dp)
        )

        Text(
            "新组件默认配色（仅影响之后添加的组件，预览）",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 2.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WidgetStyle.entries.forEach { style ->
                StyleChip(
                    text = style.label,
                    selected = selectedStyleId == style.id,
                    onClick = {
                        selectedStyleId = style.id
                        repo.setWidgetDefaultStyle(style.id)
                    }
                )
            }
        }

        Text(
            "新组件默认字体（仅影响之后添加的组件，预览；已有组件点桌面上的 Aa 切换）",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 2.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WidgetFont.entries.forEach { font ->
                StyleChip(
                    text = font.label,
                    selected = selectedFontId == font.id,
                    onClick = {
                        selectedFontId = font.id
                        repo.setWidgetDefaultFont(font.id)
                    }
                )
            }
        }

        Text(
            "预览字号（所有组件同步） · 当前 ${selectedFontSize.label} ${selectedFontSize.percentText}（预览按安全比例示意）",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 2.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WidgetFontSize.entries.forEach { size ->
                StyleChip(
                    text = size.label,
                    selected = selectedFontSize.id == size.id,
                    onClick = { onWidgetFontSizeChange(size.id) }
                )
            }
        }

        Text(
            "背景透明度（所有组件同步） · 当前 ${selectedOpacity.label}",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 2.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WidgetOpacity.entries.forEach { opacity ->
                StyleChip(
                    text = opacity.label,
                    selected = selectedOpacity.id == opacity.id,
                    onClick = { onWidgetOpacityChange(opacity.id) }
                )
            }
        }

        if (!supported || hint != null) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFFFFF3D6),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
            ) {
                Text(
                    hint ?: MANUAL_GUIDE,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                    color = Color(0xFF7A5200),
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            widgetSpecs.forEach { spec ->
                WidgetSpecCard(
                    spec = spec,
                    style = selectedStyle,
                    font = selectedFont,
                    fontSize = selectedFontSize,
                    opacity = selectedOpacity,
                    onAdd = {
                        // 面板里选中的配色/字体作为新组件默认值；即使启动器跳过配置页也会生效。
                        repo.setWidgetDefaultStyle(selectedStyleId)
                        repo.setWidgetDefaultFont(selectedFontId)
                        val ok = WidgetPinHelper.requestPin(context, spec.kind)
                        if (ok) {
                            hint = null
                            com.qingyu.weather.i18n.localizedToast(
                                context,
                                "请在弹出的窗口里确认添加到桌面",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            hint = MANUAL_GUIDE
                            com.qingyu.weather.i18n.localizedToast(
                                context,
                                "当前桌面不支持一键添加，已显示手动添加方法",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    "找不到或想手动添加？",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "1. 长按桌面空白处，点「小组件」或「卡片」\n" +
                        "2. 找到「晴屿天气」，选择 2×1 / 4×1 / 2×2 / 4×2 / 4×3 / 4×4\n" +
                        "3. 添加后可选择城市、配色与字体；面板顶部可选择字号（全局同步），桌面上的 ◐ / Aa / ↻ 可随时切换风格、字体和刷新天气；点城市名（带 ›）或天气内容进入应用\n\n" +
                        "字体均为 SIL OFL 1.1 开源授权，可免费商用；一键添加是否生效取决于手机桌面启动器。",
                    fontSize = 12.sp,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun StyleChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(horizontal = 11.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun WidgetSpecCard(
    spec: WidgetSpec,
    style: WidgetStyle,
    font: WidgetFont,
    fontSize: WidgetFontSize,
    opacity: WidgetOpacity,
    onAdd: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            WidgetPreview(spec.kind, style, font, fontSize, opacity)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    spec.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        spec.size,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                spec.desc,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 3.dp)
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onAdd,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(vertical = 10.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("一键添加到桌面", fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun WidgetPreview(
    kind: WidgetKind,
    style: WidgetStyle,
    font: WidgetFont,
    fontSize: WidgetFontSize,
    opacity: WidgetOpacity
) {
    when (kind) {
        WidgetKind.MINI -> WidgetSurface(Modifier.height(54.dp), style, font, fontSize, opacity, kind) { MiniPreview() }
        WidgetKind.COMPACT -> WidgetSurface(Modifier.height(82.dp), style, font, fontSize, opacity, kind) { CompactPreview() }
        WidgetKind.SMALL -> Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            WidgetSurface(Modifier.width(176.dp).height(172.dp), style, font, fontSize, opacity, kind) { SmallPreview() }
        }
        WidgetKind.LARGE -> WidgetSurface(Modifier.height(148.dp), style, font, fontSize, opacity, kind) { LargePreview() }
        WidgetKind.FORECAST -> WidgetSurface(Modifier.height(246.dp), style, font, fontSize, opacity, kind) { ForecastPreview() }
        WidgetKind.FULL -> WidgetSurface(Modifier.height(260.dp), style, font, fontSize, opacity, kind) {
            FullPreview(hideRain = fontSize.scale > 1.30f)
        }
    }
}

@Composable
private fun WidgetSurface(
    modifier: Modifier = Modifier,
    style: WidgetStyle,
    font: WidgetFont,
    fontSize: WidgetFontSize,
    opacity: WidgetOpacity = WidgetOpacity.FULL,
    kind: WidgetKind,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    val alpha = opacity.percent / 100f
    val background = Brush.linearGradient(
        listOf(
            parseHexColor(style.gradientStart).let { it.copy(alpha = it.alpha * alpha) },
            parseHexColor(style.gradientEnd).let { it.copy(alpha = it.alpha * alpha) }
        )
    )
    val borderColor = if (style.darkBackground) Color.Transparent
    else parseHexColor(style.title).copy(alpha = 0.14f * alpha)
    val baseTextStyle = LocalTextStyle.current
    val family = remember(font) { previewFontFamily(font) }
    val density = LocalDensity.current
    // 预览要还原桌面上的真实字号：桌面 RemoteViews 用 dp 字号（不随系统字体放大），
    // 只乘「组件字号」，不叠加系统字体缩放与 App 自己的字号设置。
    // 预览用统一缩放近似展示；真实组件会限制次要文字并精简行，按组件尺寸取安全预览上限。
    val previewScale = fontSize.previewScaleFor(kind)
    val previewDensity = remember(density.density, previewScale) {
        Density(density.density, previewScale)
    }
    CompositionLocalProvider(
        LocalDensity provides previewDensity,
        LocalPreviewStyle provides style,
        LocalPreviewFont provides font,
        LocalTextStyle provides baseTextStyle.copy(fontFamily = family)
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(background)
                .border(1.dp, borderColor, shape)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            content = content
        )
    }
}

@Composable
private fun PreviewIconButton(text: String, c: PreviewColors, fontSize: Int = 10) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .background(c.buttonBg, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = c.secondary, fontSize = fontSize.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun PreviewTextButton(text: String, c: PreviewColors) {
    Box(
        modifier = Modifier
            .height(22.dp)
            .background(c.buttonBg, RoundedCornerShape(8.dp))
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = c.secondary, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun WidgetHeaderButtons(c: PreviewColors, withFont: Boolean = true, compact: Boolean = false) {
    PreviewIconButton("◐", c, if (compact) 9 else 10)
    if (withFont) {
        Spacer(Modifier.width(2.dp))
        PreviewIconButton("Aa", c, if (compact) 8 else 9)
    }
    Spacer(Modifier.width(2.dp))
    PreviewTextButton("↻ 刷新", c)
}

@Composable
private fun MiniPreview() {
    val c = previewColors(LocalPreviewStyle.current)
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("☀️", fontSize = 18.sp)
        Spacer(Modifier.width(3.dp))
        Text("12°", color = c.title, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(5.dp))
        Column(Modifier.weight(1f)) {
            Text("长沙市 ›", color = c.title, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("晴", color = c.desc, fontSize = 9.5.sp, maxLines = 1)
        }
        PreviewIconButton("◐", c, 9)
        Spacer(Modifier.width(2.dp))
        PreviewIconButton("↻", c, 13)
    }
}

@Composable
private fun CompactPreview() {
    val c = previewColors(LocalPreviewStyle.current)
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("☀️", fontSize = 21.sp)
        Spacer(Modifier.width(5.dp))
        Text("12°", color = c.title, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text("长沙市 ›", color = c.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("晴 · 明天 5°/11°", color = c.secondary, fontSize = 10.sp, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("AQI 49", color = c.aqi, fontSize = 9.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text("10:30", color = c.muted, fontSize = 8.5.sp, maxLines = 1)
        }
        Spacer(Modifier.width(4.dp))
        WidgetHeaderButtons(c, compact = true)
    }
}

@Composable
private fun SmallPreview() {
    val c = previewColors(LocalPreviewStyle.current)
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "长沙市 ›",
                color = c.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            WidgetHeaderButtons(c, compact = true)
        }
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("☀️", fontSize = 23.sp)
            Spacer(Modifier.width(4.dp))
            Text("12°", color = c.title, fontSize = 31.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text("晴", color = c.desc, fontSize = 11.sp, maxLines = 1)
                Text("5°/12° · AQI 49", color = c.secondary, fontSize = 9.sp, maxLines = 1)
            }
        }
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp)
                .height(1.dp)
                .background(c.title.copy(alpha = 0.16f))
        )
        Row(Modifier.fillMaxWidth()) {
            Text("明天 ☀️ 5°/11°", color = c.day, fontSize = 8.5.sp, modifier = Modifier.weight(1f), maxLines = 1)
            Text(
                "后天 ⛅ 6°/13°",
                color = c.day,
                fontSize = 8.5.sp,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HourCells(c: PreviewColors) {
    Row(Modifier.fillMaxWidth()) {
        listOf("11时 ☀️\n14°", "12时 ☀️\n15°", "13时 ⛅\n14°", "14时 ⛅\n13°").forEach { text ->
            Text(
                text,
                color = c.hour,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
                maxLines = 2
            )
        }
    }
}

@Composable
private fun PreviewDivider(c: PreviewColors, top: Int = 4, bottom: Int = 2) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = top.dp, bottom = bottom.dp)
            .height(1.dp)
            .background(c.title.copy(alpha = 0.16f))
    )
}

@Composable
private fun LargePreview() {
    val c = previewColors(LocalPreviewStyle.current)
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "长沙市 ›",
                color = c.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text("10:30 更新", color = c.muted, fontSize = 8.5.sp, maxLines = 1)
            Spacer(Modifier.width(3.dp))
            WidgetHeaderButtons(c, compact = true)
        }
        Row(
            modifier = Modifier.padding(top = 1.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("☀️", fontSize = 21.sp)
            Spacer(Modifier.width(4.dp))
            Text("12°", color = c.title, fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(7.dp))
            Column(Modifier.weight(1f)) {
                Text("晴 · 体感 9°", color = c.desc, fontSize = 10.sp, maxLines = 1)
                Text("最高 14° · 最低 4°", color = c.secondary, fontSize = 9.sp, maxLines = 1)
            }
            Text("AQI 49 优", color = c.aqi, fontSize = 9.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
        Spacer(Modifier.height(4.dp))
        HourCells(c)
        PreviewDivider(c, top = 4, bottom = 0)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("今天 ☀️ 5°/12°", "明天 ☀️ 6°/13°", "后天 ⛅ 7°/14°").forEach { text ->
                Text(
                    text,
                    color = c.day,
                    fontSize = 8.5.sp,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ForecastPreview() {
    val c = previewColors(LocalPreviewStyle.current)
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "长沙市 ›",
                color = c.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text("10:30 更新", color = c.muted, fontSize = 8.5.sp, maxLines = 1)
            Spacer(Modifier.width(3.dp))
            WidgetHeaderButtons(c, compact = true)
        }
        Row(
            modifier = Modifier.padding(top = 1.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("☀️", fontSize = 20.sp)
            Spacer(Modifier.width(4.dp))
            Text("12°", color = c.title, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(7.dp))
            Column(Modifier.weight(1f)) {
                Text("晴 · 体感 9°", color = c.desc, fontSize = 10.sp, maxLines = 1)
                Text("最高 14° · 最低 4°", color = c.secondary, fontSize = 9.sp, maxLines = 1)
            }
            Text("AQI 49 优", color = c.aqi, fontSize = 9.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
        Spacer(Modifier.height(3.dp))
        HourCells(c)
        PreviewDivider(c, top = 4, bottom = 1)
        listOf(
            Triple("今天", "☀️ 晴", "5° / 12°"),
            Triple("明天", "☀️ 晴", "6° / 13°"),
            Triple("后天", "⛅ 多云", "7° / 14°"),
            Triple("周三", "🌧️ 小雨", "5° / 11°"),
            Triple("周四", "⛅ 多云", "6° / 13°")
        ).forEach { (day, weather, range) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(day, color = c.title, fontSize = 9.5.sp, modifier = Modifier.width(34.dp), maxLines = 1)
                Text(weather, color = c.desc, fontSize = 9.5.sp, modifier = Modifier.weight(1f), maxLines = 1)
                Text(range, color = c.day, fontSize = 9.5.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun FullPreview(hideRain: Boolean = false) {
    val c = previewColors(LocalPreviewStyle.current)
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "长沙市 ›",
                color = c.title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text("10:30 更新", color = c.muted, fontSize = 8.5.sp, maxLines = 1)
            Spacer(Modifier.width(3.dp))
            WidgetHeaderButtons(c, compact = true)
        }
        Row(
            modifier = Modifier.padding(top = 1.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("☀️", fontSize = 19.sp)
            Spacer(Modifier.width(4.dp))
            Text("12°", color = c.title, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text("晴 · 体感 9°", color = c.desc, fontSize = 9.5.sp, maxLines = 1)
                Text("最高 14° · 最低 4°", color = c.secondary, fontSize = 8.5.sp, maxLines = 1)
            }
            Text("AQI 49 优", color = c.aqi, fontSize = 8.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
        Spacer(Modifier.height(2.dp))
        HourCells(c)
        if (!hideRain) {
            Text(
                "☔ 未来两小时不会下雨，放心出门",
                color = c.rain,
                fontSize = 8.5.sp,
                maxLines = 1,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        PreviewDivider(c, top = 3, bottom = 1)
        listOf(
            Triple("今天", "☀️ 晴", "5° / 12°"),
            Triple("明天", "☀️ 晴", "6° / 13°"),
            Triple("后天", "⛅ 多云", "7° / 14°"),
            Triple("周三", "🌧️ 小雨", "5° / 11°"),
            Triple("周四", "⛅ 多云", "6° / 13°"),
            Triple("周五", "🌧️ 小雨", "7° / 12°")
        ).forEach { (day, weather, range) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(day, color = c.title, fontSize = 8.5.sp, modifier = Modifier.width(30.dp), maxLines = 1)
                Text(weather, color = c.desc, fontSize = 8.5.sp, modifier = Modifier.weight(1f), maxLines = 1)
                Text(range, color = c.day, fontSize = 8.5.sp, maxLines = 1)
            }
        }
    }
}