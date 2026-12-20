package com.qingyu.weather.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingyu.weather.widget.WidgetKind
import com.qingyu.weather.widget.WidgetPinHelper

private data class WidgetSpec(
    val kind: WidgetKind,
    val title: String,
    val size: String,
    val desc: String
)

private val widgetSpecs = listOf(
    WidgetSpec(WidgetKind.MINI, "迷你条", "2×1", "图标、温度与城市，带一键刷新按钮"),
    WidgetSpec(WidgetKind.COMPACT, "紧凑条", "4×1", "城市、温度、明天天气与 AQI，一行看完"),
    WidgetSpec(WidgetKind.SMALL, "当前天气", "2×2", "当前天气 + 未来 2 天，适合桌面角落"),
    WidgetSpec(WidgetKind.LARGE, "综合天气", "4×2", "实况 + 未来 3 天 + 短临降水提醒"),
    WidgetSpec(WidgetKind.FORECAST, "多日预报", "4×3", "实况 + 未来 5 天多日预报"),
    WidgetSpec(WidgetKind.FULL, "大号多日", "4×4", "实况 + 逐小时 + 未来 6 天完整概览")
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
    val hour: Color
)

private val LocalPreviewLight = staticCompositionLocalOf { false }

private fun previewColors(light: Boolean): PreviewColors =
    if (light) {
        PreviewColors(
            title = Color(0xFF10233F),
            desc = Color(0xE610233F),
            secondary = Color(0xCC1F3350),
            muted = Color(0x9966809E),
            aqi = Color(0xFFB36B00),
            rain = Color(0xFFB45309),
            hour = Color(0xE61F3350)
        )
    } else {
        PreviewColors(
            title = Color(0xFFFFFFFF),
            desc = Color(0xF2FFFFFF),
            secondary = Color(0xCCFFFFFF),
            muted = Color(0x99FFFFFF),
            aqi = Color(0xFFFFD166),
            rain = Color(0xFFFFD166),
            hour = Color(0xE6FFFFFF)
        )
    }

@Composable
fun WidgetsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var hint by remember { mutableStateOf<String?>(null) }
    var lightPreview by remember { mutableStateOf(false) }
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
            "点一下直接放到桌面；每个组件添加时可单独选城市和深色/浅色样式。",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 10.dp)
        )

        Row(
            modifier = Modifier.padding(start = 4.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("预览样式", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            StyleChip(
                text = "深色玻璃",
                selected = !lightPreview,
                onClick = { lightPreview = false }
            )
            Spacer(Modifier.width(6.dp))
            StyleChip(
                text = "浅色卡片",
                selected = lightPreview,
                onClick = { lightPreview = true }
            )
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
                    light = lightPreview,
                    onAdd = {
                        val ok = WidgetPinHelper.requestPin(context, spec.kind)
                        if (ok) {
                            hint = null
                            Toast.makeText(
                                context,
                                "请在弹出的窗口里确认添加到桌面",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            hint = MANUAL_GUIDE
                            Toast.makeText(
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
                        "3. 添加到桌面后即可选择城市与深色/浅色样式\n\n" +
                        "一键添加是否生效取决于手机桌面启动器；部分国产桌面会忽略系统请求，此时按上面步骤手动添加即可。",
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
private fun WidgetSpecCard(spec: WidgetSpec, light: Boolean, onAdd: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            WidgetPreview(spec.kind, light)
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
private fun WidgetPreview(kind: WidgetKind, light: Boolean) {
    when (kind) {
        WidgetKind.MINI -> WidgetSurface(Modifier.height(52.dp), light) { MiniPreview() }
        WidgetKind.COMPACT -> WidgetSurface(Modifier.height(78.dp), light) { CompactPreview() }
        WidgetKind.SMALL -> Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            WidgetSurface(Modifier.width(172.dp).height(164.dp), light) { SmallPreview() }
        }
        WidgetKind.LARGE -> WidgetSurface(Modifier.height(132.dp), light) { LargePreview() }
        WidgetKind.FORECAST -> WidgetSurface(Modifier.height(228.dp), light) { ForecastPreview() }
        WidgetKind.FULL -> WidgetSurface(Modifier.height(232.dp), light) { FullPreview() }
    }
}

@Composable
private fun WidgetSurface(
    modifier: Modifier = Modifier,
    light: Boolean,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    val background = if (light) {
        Brush.linearGradient(listOf(Color(0xFFFBFDFF), Color(0xFFE7F1FC)))
    } else {
        Brush.linearGradient(listOf(Color(0xF2162B4D), Color(0xF22B5F8A)))
    }
    CompositionLocalProvider(LocalPreviewLight provides light) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(background)
                .border(1.dp, if (light) Color(0x332B5F8A) else Color.Transparent, shape)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            content = content
        )
    }
}

@Composable
private fun MiniPreview() {
    val c = previewColors(LocalPreviewLight.current)
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("☀️", fontSize = 19.sp)
        Spacer(Modifier.width(4.dp))
        Text("12°", color = c.title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(7.dp))
        Column(Modifier.weight(1f)) {
            Text("长沙市", color = c.title, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            Text("晴", color = c.desc, fontSize = 9.5.sp)
        }
        Text("↻", color = c.secondary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CompactPreview() {
    val c = previewColors(LocalPreviewLight.current)
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("☀️", fontSize = 23.sp)
        Spacer(Modifier.width(6.dp))
        Text("12°", color = c.title, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("长沙市", color = c.title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text("晴 · 明天 5°/11°", color = c.secondary, fontSize = 10.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("AQI 49 优", color = c.aqi, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            Text("10:30 更新", color = c.muted, fontSize = 9.sp)
        }
        Spacer(Modifier.width(4.dp))
        Text("↻", color = c.secondary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SmallPreview() {
    val c = previewColors(LocalPreviewLight.current)
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "长沙市",
                color = c.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Text("AQI 49", color = c.aqi, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(3.dp))
            Text("↻", color = c.secondary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("☀️", fontSize = 24.sp)
            Spacer(Modifier.width(4.dp))
            Text("12°", color = c.title, fontSize = 33.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(5.dp))
            Column(Modifier.weight(1f)) {
                Text("晴", color = c.desc, fontSize = 11.sp)
                Text("5° / 12°", color = c.secondary, fontSize = 9.5.sp)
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
            Text("明天 ☀️ 5°/11°", color = c.secondary, fontSize = 8.5.sp, modifier = Modifier.weight(1f))
            Text(
                "后天 ⛅ 6°/13°",
                color = c.secondary,
                fontSize = 8.5.sp,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun LargePreview() {
    val c = previewColors(LocalPreviewLight.current)
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "长沙市 · 岳麓",
                color = c.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Text("10:30 更新", color = c.muted, fontSize = 9.5.sp)
            Spacer(Modifier.width(3.dp))
            Text("↻", color = c.secondary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Row(
            modifier = Modifier.padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("☀️", fontSize = 23.sp)
            Spacer(Modifier.width(5.dp))
            Text("12°", color = c.title, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text("晴 · 体感 9°", color = c.desc, fontSize = 10.5.sp)
                Text("最高 14° · 最低 4°", color = c.secondary, fontSize = 9.5.sp)
            }
            Text("AQI 49 优", color = c.aqi, fontSize = 10.sp, fontWeight = FontWeight.Medium)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 3.dp)
                .height(1.dp)
                .background(c.title.copy(alpha = 0.16f))
        )
        Row(Modifier.fillMaxWidth()) {
            listOf("今天 ☀️ 5°/12°", "明天 ☀️ 6°/13°", "后天 ⛅ 7°/14°").forEach { text ->
                Text(
                    text,
                    color = c.secondary,
                    fontSize = 8.5.sp,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Text(
            "☔ 未来两小时不会下雨，放心出门",
            color = c.rain,
            fontSize = 9.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun ForecastPreview() {
    val c = previewColors(LocalPreviewLight.current)
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "长沙市 · 岳麓",
                color = c.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Text("10:30 更新", color = c.muted, fontSize = 9.5.sp)
            Spacer(Modifier.width(3.dp))
            Text("↻", color = c.secondary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Row(
            modifier = Modifier.padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("☀️", fontSize = 21.sp)
            Spacer(Modifier.width(4.dp))
            Text("12°", color = c.title, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("晴 · 体感 9°", color = c.desc, fontSize = 10.sp)
                Text("最高 14° · 最低 4°", color = c.secondary, fontSize = 9.sp)
            }
            Text("AQI 49", color = c.aqi, fontSize = 9.5.sp, fontWeight = FontWeight.Medium)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 5.dp, bottom = 2.dp)
                .height(1.dp)
                .background(c.title.copy(alpha = 0.16f))
        )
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
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(day, color = c.title, fontSize = 9.5.sp, modifier = Modifier.width(34.dp))
                Text(weather, color = c.desc, fontSize = 9.5.sp, modifier = Modifier.weight(1f))
                Text(range, color = c.title, fontSize = 9.5.sp)
            }
        }
    }
}

@Composable
private fun FullPreview() {
    val c = previewColors(LocalPreviewLight.current)
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "长沙市",
                color = c.title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Text("10:30 更新", color = c.muted, fontSize = 9.sp)
            Spacer(Modifier.width(3.dp))
            Text("↻", color = c.secondary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Row(
            modifier = Modifier.padding(top = 1.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("☀️", fontSize = 20.sp)
            Spacer(Modifier.width(4.dp))
            Text("12°", color = c.title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(7.dp))
            Column(Modifier.weight(1f)) {
                Text("晴 · 体感 9°", color = c.desc, fontSize = 9.5.sp)
                Text("最高 14° · 最低 4°", color = c.secondary, fontSize = 8.5.sp)
            }
            Text("AQI 49 优", color = c.aqi, fontSize = 9.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(3.dp))
        Row(Modifier.fillMaxWidth()) {
            listOf("现在 ☀️\n12°", "14时 ☀️\n14°", "15时 ⛅\n13°", "16时 ⛅\n12°").forEach { text ->
                Text(
                    text,
                    color = c.hour,
                    fontSize = 8.5.sp,
                    lineHeight = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Text(
            "☔ 未来两小时不会下雨，放心出门",
            color = c.rain,
            fontSize = 8.5.sp,
            modifier = Modifier.padding(top = 3.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 3.dp, bottom = 1.dp)
                .height(1.dp)
                .background(c.title.copy(alpha = 0.16f))
        )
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
                    .padding(top = 3.5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(day, color = c.title, fontSize = 8.5.sp, modifier = Modifier.width(30.dp))
                Text(weather, color = c.desc, fontSize = 8.5.sp, modifier = Modifier.weight(1f))
                Text(range, color = c.title, fontSize = 8.5.sp)
            }
        }
    }
}