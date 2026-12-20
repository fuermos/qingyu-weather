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
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingyu.weather.MainActivity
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
                onConfirm = { cityId, style ->
                    repo.setWidgetCityId(widgetId, cityId)
                    repo.setWidgetStyle(widgetId, style)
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
    onConfirm: (String, String) -> Unit,
    onOpenApp: () -> Unit
) {
    BackHandler(onBack = onCancel)
    val cities = remember(widgetId) { repo.getCities() }
    var selectedId by remember(widgetId) {
        mutableStateOf(repo.getActiveCityId() ?: cities.firstOrNull()?.id)
    }
    var selectedStyle by remember(widgetId) {
        mutableStateOf(repo.getWidgetStyle(widgetId))
    }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFFF2F6FB)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Text(
                    text = "选择小组件城市",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF10233F)
                )
                Text(
                    text = "显示城市与外观样式，之后也可以在桌面长按组件重新配置。",
                    fontSize = 13.sp,
                    color = Color(0xFF6B7A90),
                    modifier = Modifier.padding(top = 6.dp, bottom = 14.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StyleOption(
                        title = "深色玻璃",
                        selected = selectedStyle != "light",
                        modifier = Modifier.weight(1f),
                        onClick = { selectedStyle = "dark" }
                    )
                    StyleOption(
                        title = "浅色卡片",
                        selected = selectedStyle == "light",
                        modifier = Modifier.weight(1f),
                        onClick = { selectedStyle = "light" },
                        light = true
                    )
                }
                Spacer(Modifier.height(14.dp))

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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selected,
                                        onClick = { selectedId = city.id }
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            city.name,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color(0xFF10233F)
                                        )
                                        if (city.affiliation.isNotBlank()) {
                                            Text(
                                                city.affiliation,
                                                fontSize = 12.sp,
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
                            .padding(top = 14.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        OutlinedButton(onClick = onCancel) { Text("取消") }
                        Spacer(Modifier.width(12.dp))
                        Button(
                            onClick = { selectedId?.let { onConfirm(it, selectedStyle) } },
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
    title: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    light: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = if (selected) BorderStroke(2.dp, Color(0xFF1E6FD9)) else null,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .background(
                    if (light) {
                        Brush.linearGradient(listOf(Color(0xFFFBFDFF), Color(0xFFE7F1FC)))
                    } else {
                        Brush.linearGradient(listOf(Color(0xFF162B4D), Color(0xFF2B5F8A)))
                    }
                )
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                title,
                color = if (light) Color(0xFF10233F) else Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                if (selected) "已选择" else "点按选择",
                color = if (light) Color(0x9966809E) else Color(0x99FFFFFF),
                fontSize = 10.sp
            )
        }
    }
}