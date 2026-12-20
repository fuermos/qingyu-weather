package com.qingyu.weather.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingyu.weather.MainActivity
import com.qingyu.weather.R
import com.qingyu.weather.data.WeatherRepository

class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(RESULT_CANCELED)
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val repo = WeatherRepository(this)
        setContent {
            WidgetConfigScreen(
                repo = repo,
                widgetId = widgetId,
                onCancel = {
                    setResult(RESULT_CANCELED)
                    finish()
                },
                onConfirm = { cityId, styleId, fontId ->
                    repo.setWidgetCityId(widgetId, cityId)
                    repo.setWidgetStyle(widgetId, styleId)
                    repo.setWidgetFont(widgetId, fontId)
                    WidgetUpdater.updateWidget(applicationContext, widgetId)
                    setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                    finish()
                },
                onOpenApp = {
                    startActivity(Intent(this@WidgetConfigActivity, MainActivity::class.java))
                    setResult(RESULT_CANCELED)
                    finish()
                }
            )
        }
    }
}

@Composable
private fun WidgetConfigScreen(
    repo: WeatherRepository,
    widgetId: Int,
    onCancel: () -> Unit,
    onConfirm: (String, String, String) -> Unit,
    onOpenApp: () -> Unit
) {
    BackHandler(onBack = onCancel)
    val cities = remember(widgetId) { repo.getCities() }
    var selectedId by remember(widgetId) {
        mutableStateOf(
            repo.getWidgetCityId(widgetId)?.takeIf { id -> cities.any { it.id == id } }
                ?: repo.getActiveCityId()
                ?: cities.firstOrNull()?.id
        )
    }
    var selectedStyle by remember(widgetId) {
        mutableStateOf(WidgetStyle.fromId(repo.getWidgetStyle(widgetId)).id)
    }
    var selectedFont by remember(widgetId) {
        mutableStateOf(WidgetFont.fromId(repo.getWidgetFont(widgetId)).id)
    }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFFF2F6FB)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "配置桌面小组件",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF10233F)
                )
                Text(
                    text = "选择显示城市、配色风格和字体；之后也可以在桌面上点 ◐ / Aa 直接切换，或长按组件重新配置。",
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = Color(0xFF6B7A90),
                    modifier = Modifier.padding(top = 5.dp, bottom = 10.dp)
                )

                Text(
                    "配色风格",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF10233F),
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WidgetStyle.entries.forEach { style ->
                        StyleOption(
                            style = style,
                            selected = selectedStyle == style.id,
                            onClick = { selectedStyle = style.id }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    "小组件字体（免费开源 · SIL OFL 1.1）",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF10233F),
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WidgetFont.entries.forEach { font ->
                        FontOption(
                            font = font,
                            selected = selectedFont == font.id,
                            onClick = { selectedFont = font.id }
                        )
                    }
                }
                Text(
                    "内置字体均为 SIL Open Font License 1.1 授权，可免费商用：Noto Sans SC（思源黑体）、LXGW WenKai Lite（霞鹜文楷）、JetBrains Mono（等宽极客）。授权文本随应用附带。",
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                    color = Color(0xFF7D8CA1),
                    modifier = Modifier.padding(top = 6.dp)
                )

                Spacer(Modifier.height(12.dp))
                Text(
                    "显示城市",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF10233F),
                    modifier = Modifier.padding(bottom = 6.dp)
                )

                if (cities.isEmpty()) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("还没有添加城市", fontSize = 17.sp, fontWeight = FontWeight.Medium)
                        Text(
                            "先打开晴屿天气添加一个城市，再回来添加桌面组件。",
                            fontSize = 13.sp,
                            color = Color(0xFF6B7A90),
                            modifier = Modifier.padding(top = 6.dp, bottom = 18.dp)
                        )
                        Button(onClick = onOpenApp) { Text("打开晴屿天气") }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(cities, key = { it.id }) { city ->
                            val selected = city.id == selectedId
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (selected) Color(0xFFE8F2FF) else Color.White,
                                tonalElevation = 0.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedId = city.id }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selected,
                                        onClick = { selectedId = city.id }
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            city.name,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color(0xFF10233F)
                                        )
                                        if (city.affiliation.isNotBlank()) {
                                            Text(
                                                city.affiliation,
                                                fontSize = 11.5.sp,
                                                color = Color(0xFF6B7A90)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        OutlinedButton(onClick = onCancel) { Text("取消") }
                        Spacer(Modifier.width(12.dp))
                        Button(
                            onClick = { selectedId?.let { onConfirm(it, selectedStyle, selectedFont) } },
                            enabled = selectedId != null
                        ) { Text("完成") }
                    }
                }
            }
        }
    }
}

@Composable
private fun StyleOption(
    style: WidgetStyle,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = if (selected) BorderStroke(2.dp, Color(0xFF1E6FD9)) else BorderStroke(1.dp, Color(0x14000000)),
        modifier = Modifier
            .width(96.dp)
            .clickable(onClick = onClick)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(parseHex(style.gradientStart), parseHex(style.gradientEnd))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "12° 晴",
                    color = parseHex(style.title),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                style.label,
                color = Color(0xFF10233F),
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun FontOption(
    font: WidgetFont,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) Color(0xFFE8F2FF) else Color.White,
        border = if (selected) BorderStroke(2.dp, Color(0xFF1E6FD9)) else BorderStroke(1.dp, Color(0x14000000)),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "晴 12° Aa",
                color = Color(0xFF10233F),
                fontSize = 15.sp,
                fontFamily = previewFontFamily(font)
            )
            Text(
                font.label,
                color = Color(0xFF5B6B82),
                fontSize = 10.5.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

internal fun previewFontFamily(font: WidgetFont): FontFamily = when (font) {
    WidgetFont.SYSTEM -> FontFamily.Default
    WidgetFont.NOTO -> FontFamily(Font(R.font.noto_sans_sc_medium))
    WidgetFont.WENKAI -> FontFamily(Font(R.font.lxgwwenkai_lite_regular))
    WidgetFont.MONO -> FontFamily(Font(R.font.jetbrains_mono_medium))
}

private fun parseHex(hex: String): Color = Color(android.graphics.Color.parseColor(hex))