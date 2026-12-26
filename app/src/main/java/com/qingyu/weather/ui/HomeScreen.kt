package com.qingyu.weather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.qingyu.weather.i18n.AppText as Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.qingyu.weather.data.AlertItem
import com.qingyu.weather.data.City
import com.qingyu.weather.data.DailyItem
import com.qingyu.weather.data.DeviceStatus
import com.qingyu.weather.data.HourlyItem
import com.qingyu.weather.data.LifeIndices
import com.qingyu.weather.data.WeatherSource
import com.qingyu.weather.data.MinutelyData
import com.qingyu.weather.data.RidingAdvisor
import com.qingyu.weather.data.WalkingAdvisor
import com.qingyu.weather.data.WeatherCodes
import com.qingyu.weather.data.WeatherData
import com.qingyu.weather.ui.theme.LocalAppSkin
import com.qingyu.weather.ui.theme.SkinPatternCanvas
import com.qingyu.weather.ui.theme.WeatherPalette
import com.qingyu.weather.widget.WidgetUpdater
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    state: WeatherUiState,
    vm: WeatherViewModel,
    onOpenCities: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWidgets: () -> Unit
) {
    val cities = state.cities
    val initialIndex = remember {
        cities.indexOfFirst { it.id == state.activeCity?.id }.let { if (it >= 0) it else 0 }
    }
    val pagerState = rememberPagerState(
        initialPage = initialIndex,
        pageCount = { state.cities.size }
    )
    val latestCities by rememberUpdatedState(state.cities)
    val latestActiveId by rememberUpdatedState(state.activeCity?.id)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasAnyWidget by remember { mutableStateOf(WidgetUpdater.hasAnyWidget(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAnyWidget = WidgetUpdater.hasAnyWidget(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 外部切换当前城市（城市管理、组件入口）时，首页同步翻到对应页面。
    LaunchedEffect(state.cities.map { it.id }, state.activeCity?.id) {
        val target = state.cities.indexOfFirst { it.id == state.activeCity?.id }
        if (target >= 0 && (pagerState.currentPage != target || pagerState.settledPage != target)) {
            pagerState.scrollToPage(target)
        }
    }

    // 左右滑动停稳后切换当前城市；缓存会先展示，过期时自动刷新。
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { page ->
                val city = latestCities.getOrNull(page) ?: return@collect
                if (city.id != latestActiveId) {
                    vm.selectCity(city)
                }
            }
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            key = { index -> state.cities.getOrNull(index)?.id ?: index },
            beyondViewportPageCount = 1
        ) { page ->
            val city = latestCities.getOrNull(page)
            if (city != null) {
                val data = state.weatherByCity[city.id]
                    ?: state.weather?.takeIf { it.city.id == city.id }
                CityWeatherPage(
                    city = city,
                    data = data,
                    pageIndex = page,
                    pageCount = state.cities.size,
                    isActive = city.id == state.activeCity?.id,
                    hasAnyWidget = hasAnyWidget,
                    state = state,
                    vm = vm,
                    onOpenCities = onOpenCities,
                    onOpenSettings = onOpenSettings,
                    onOpenWidgets = onOpenWidgets,
                    onJumpToPage = { target ->
                        scope.launch { pagerState.animateScrollToPage(target) }
                    }
                )
            }
        }
    }
}

@Composable
private fun CityWeatherPage(
    city: City,
    data: WeatherData?,
    pageIndex: Int,
    pageCount: Int,
    isActive: Boolean,
    hasAnyWidget: Boolean,
    state: WeatherUiState,
    vm: WeatherViewModel,
    onOpenCities: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWidgets: () -> Unit,
    onJumpToPage: (Int) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        if (data == null) {
            LoadingHome(
                city = city,
                state = state,
                isActive = isActive,
                onOpenCities = onOpenCities,
                onOpenSettings = onOpenSettings,
                onRefresh = { if (isActive) vm.refresh() else vm.selectCity(city) }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                HeroSection(
                    data = data,
                    pageIndex = pageIndex,
                    pageCount = pageCount,
                    onJumpToPage = onJumpToPage,
                    onOpenCities = onOpenCities,
                    onRefresh = { if (isActive) vm.refresh() },
                    onOpenSettings = onOpenSettings
                )
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (isActive) {
                        state.error?.takeIf { it.isNotBlank() }?.let {
                            ErrorBanner(it, vm::clearError)
                        }
                    }
                    if (data.alerts.isNotEmpty()) {
                        AlertsCard(data.alerts)
                    }
                    WidgetShortcutCard(hasAnyWidget = hasAnyWidget, onClick = onOpenWidgets)
                    HourlyCard(data)
                    data.minutely?.let { MinutelyCard(it) }
                    DailyCard(data)
                    WalkingCard(data)
                    RidingCard(data)
                    data.aqi?.let { AirQualityCard(it) }
                    LifeIndicesCard(data)
                    DetailsCard(data)
                    DeviceStatusCard(updatedAt = data.updatedAt)
                    Footer(data)
                    Spacer(Modifier.navigationBarsPadding())
                }
            }
        }
        if (isActive && state.refreshing && data != null) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.18f)
            )
        }
    }
}

@Composable
private fun LoadingHome(
    city: City?,
    state: WeatherUiState,
    isActive: Boolean,
    onOpenCities: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit
) {
    val skin = LocalAppSkin.current
    val gradient = skin.heroGradient(isNightNow())
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(gradient))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp)
            .padding(top = 6.dp, bottom = 24.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onOpenCities)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    city?.name ?: "晴屿天气",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(" ▾", color = Color.White.copy(alpha = 0.9f), fontSize = 16.sp)
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = Color.White)
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Default.Settings, contentDescription = "设置", tint = Color.White)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            if (isActive && !state.error.isNullOrBlank()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("😕", fontSize = 40.sp)
                    Text(
                        state.error ?: "",
                        color = Color.White,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                    Button(
                        onClick = onRefresh,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.22f),
                            contentColor = Color.White
                        )
                    ) { Text("重新加载") }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "正在获取${city?.name ?: ""}的天气…",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroSection(
    data: WeatherData,
    pageIndex: Int,
    pageCount: Int,
    onJumpToPage: (Int) -> Unit,
    onOpenCities: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val current = data.current
    val today = data.today
    val isNight = remember(current.pubTime) { isNightOf(current.pubTime) }
    val skin = LocalAppSkin.current
    val gradient = skin.heroGradient(isNight)
    val emoji = WeatherCodes.emoji(current.code, isNight)
    val zoneOffset = remember(data.utcOffsetSeconds) { ZoneOffset.ofTotalSeconds(data.utcOffsetSeconds) }
    val localNow = Instant.now().atOffset(zoneOffset)
    val localDate = localNow.toLocalDate()
    val updateText = remember(data.updatedAt, data.utcOffsetSeconds) {
        Instant.ofEpochMilli(data.updatedAt).atOffset(zoneOffset)
            .format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))
    }
    val ageMinutes = ((System.currentTimeMillis() - data.fetchedAt) / 60_000L).coerceAtLeast(0L)
    val updateLabel = if (ageMinutes >= 30) {
        val ago = when {
            ageMinutes >= 1440 -> "${ageMinutes / 1440} 天前"
            ageMinutes >= 60 -> "${ageMinutes / 60} 小时前"
            else -> "$ageMinutes 分钟前"
        }
        "缓存 · $ago"
    } else {
        "$updateText 更新"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(gradient),
                RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp)
            )
    ) {
        SkinPatternCanvas(
            pattern = skin.pattern,
            color = skin.patternColor,
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp))
        )
        Column(
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 6.dp, bottom = 22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onOpenCities)
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        data.city.name,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(" ▾", color = Color.White.copy(alpha = 0.9f), fontSize = 16.sp)
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = Color.White)
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, contentDescription = "设置", tint = Color.White)
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "${tempInt(current.temp)}°",
                        color = Color.White,
                        fontSize = 88.sp,
                        fontWeight = FontWeight.ExtraLight,
                        lineHeight = 92.sp
                    )
                    Text(
                        text = buildString {
                            append(current.text)
                            current.feelsLike?.let { append(" · 体感 ${tempInt(it)}°") }
                        },
                        color = Color.White.copy(alpha = 0.95f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(emoji, fontSize = 52.sp, lineHeight = 56.sp)
                    Spacer(Modifier.height(2.dp))
                    if (today?.high != null && today.low != null) {
                        Text(
                            "最高 ${today.high}°  最低 ${today.low}°",
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 12.sp
                        )
                    }
                    val aqiName = if (data.source == WeatherSource.OPEN_METEO) "US AQI" else "AQI"
                    data.aqi?.let { aqi ->
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            color = Color.White.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                "$aqiName ${aqi.aqi} · ${aqi.category}",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    com.qingyu.weather.data.LunarCalendar.dateLine(
                        localDate,
                        weekdayCn(localDate.dayOfWeek)
                    ),
                    color = Color.White.copy(alpha = 0.82f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    updateLabel,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }

            if (pageCount > 1) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val compactDots = pageCount > 10
                    val hitWidth = if (compactDots) 14.dp else 18.dp
                    for (index in 0 until pageCount) {
                        val selected = index == pageIndex
                        Box(
                            modifier = Modifier
                                .size(width = hitWidth, height = 18.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable { onJumpToPage(index) },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(
                                        width = if (selected) (if (compactDots) 14.dp else 20.dp) else 6.dp,
                                        height = 6.dp
                                    )
                                    .background(
                                        Color.White.copy(alpha = if (selected) 0.96f else 0.4f),
                                        RoundedCornerShape(50)
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetShortcutCard(hasAnyWidget: Boolean, onClick: () -> Unit) {
    if (hasAnyWidget) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClick)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("📌", fontSize = 15.sp)
                Spacer(Modifier.width(8.dp))
                Text(
                    "桌面小组件",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "管理 / 再添加 ›",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        return
    }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("📌", fontSize = 20.sp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "一键添加桌面小组件",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    "6 种尺寸，支持 5 套配色 + 跟随系统、开源字体与 4 档字号，点一下直接放到桌面",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                    modifier = Modifier.padding(top = 1.dp)
                )
            }
            Text(
                "去添加 ›",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun ErrorBanner(message: String, onDismiss: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "⚠️ $message",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onDismiss) { Text("知道了") }
        }
    }
}

@Composable
private fun AlertsCard(alerts: List<AlertItem>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        alerts.take(3).forEach { alert ->
            val color = WeatherPalette.alertColor(alert.level)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = color.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text("⚠️", fontSize = 20.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                alert.title,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (alert.level.isNotBlank()) {
                                Surface(
                                    color = color,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        "${alert.level}预警",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        if (alert.detail.isNotBlank()) {
                            Text(
                                alert.detail,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class HourCell(
    val time: String,
    val code: Int,
    val temp: Int?,
    val isNight: Boolean,
    val precipProb: Int?,
    val precipMm: Double?
)

@Composable
private fun HourlyCard(data: WeatherData) {
    val current = data.current
    val cells = remember(data) {
        val list = ArrayList<HourCell>(24)
        list.add(
            HourCell(
                time = "现在",
                code = current.code,
                temp = current.temp?.let { Math.round(it).toInt() },
                isNight = isNightOf(current.pubTime),
                precipProb = data.hourly.firstOrNull()?.precipProb,
                precipMm = data.hourly.firstOrNull()?.precipMm
            )
        )
        data.hourly.take(23).forEach { item: HourlyItem ->
            list.add(
                HourCell(
                    time = item.hourLabel,
                    code = item.code,
                    temp = item.temp,
                    isNight = isNightAtHour(item.hourLabel),
                    precipProb = item.precipProb,
                    precipMm = item.precipMm
                )
            )
        }
        list
    }
    WeatherCard {
        SectionHeader("逐小时预报", "未来 24 小时")
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            itemsIndexed(cells) { index, cell ->
                Column(
                    modifier = Modifier.width(54.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        if (index == 0) "现在" else cell.time,
                        fontSize = 12.sp,
                        color = if (index == 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(WeatherCodes.emoji(cell.code, cell.isNight), fontSize = 22.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${cell.temp ?: "--"}°",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val rain = cell.precipProb?.takeIf { it >= 20 }
                    Text(
                        text = if (rain != null) "💧$rain%" else " ",
                        fontSize = 10.sp,
                        color = Color(0xFF3E97E8),
                        maxLines = 1
                    )
                    // 降水量仅 Open-Meteo 提供且 >=0.1mm 时显示；小米源/旧缓存为空则留空占位。
                    val precipMm = cell.precipMm?.takeIf { it >= 0.1 }
                    Text(
                        text = if (precipMm != null) String.format(Locale.US, "%.1fmm", precipMm) else " ",
                        fontSize = 10.sp,
                        color = Color(0xFF3E97E8),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun MinutelyCard(minutely: MinutelyData) {
    WeatherCard {
        SectionHeader("近两小时降水", "分钟级降水预报")
        Spacer(Modifier.height(8.dp))
        Text(
            minutely.description.ifBlank { minutely.shortDescription },
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (minutely.maxValue > 0.001 && minutely.values.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            val barColor = Color(0xFF3E97E8)
            val values = minutely.values
            val maxValue = minutely.maxValue
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
            ) {
                val n = values.size
                val barSlot = size.width / n
                val barWidth = (barSlot * 0.72f).coerceAtLeast(1.5f)
                values.forEachIndexed { i, v ->
                    val h = (v / maxValue * size.height).toFloat()
                    if (h > 1f) {
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(i * barSlot, size.height - h),
                            size = Size(barWidth, h),
                            cornerRadius = CornerRadius(barWidth * 0.35f)
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth()) {
                Text("现在", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text("60 分钟", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text("120 分钟", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DailyCard(data: WeatherData) {
    val daily = data.daily
    if (daily.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    val shown = if (expanded) daily else daily.take(7)
    val minTemp = daily.mapNotNull { it.low }.minOrNull() ?: 0
    val maxTemp = daily.mapNotNull { it.high }.maxOrNull() ?: (minTemp + 1)
    val span = (maxTemp - minTemp).coerceAtLeast(1)

    WeatherCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader("15 日预报", "最高 / 最低温度趋势", modifier = Modifier.weight(1f))
            if (daily.size > 7) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "收起" else "展开全部")
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            shown.forEach { day ->
                DailyRow(day, minTemp, span)
            }
        }
    }
}

@Composable
private fun DailyRow(day: DailyItem, minTemp: Int, span: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.width(46.dp)) {
            Text(
                day.weekdayLabel,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                day.dateLabel,
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            modifier = Modifier.width(86.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(WeatherCodes.emoji(day.codeDay), fontSize = 17.sp)
            Spacer(Modifier.width(4.dp))
            Text(
                day.textDay,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val low = day.low ?: minTemp
        val high = day.high ?: (low + 1)
        val startFrac = ((low - minTemp).toFloat() / span).coerceIn(0f, 1f)
        val widthFrac = ((high - low).toFloat() / span).coerceAtLeast(0.08f).coerceAtMost(1f - startFrac)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .padding(horizontal = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(50)
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = maxWidth * startFrac)
                    .width(maxWidth * widthFrac)
                    .height(6.dp)
                    .background(
                        Brush.horizontalGradient(WeatherPalette.tempBarGradient()),
                        RoundedCornerShape(50)
                    )
            )
        }
        Column(
            modifier = Modifier
                .width(76.dp)
                .padding(start = 6.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                "${day.low ?: "--"}° / ${day.high ?: "--"}°",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if ((day.precipProb ?: 0) >= 10) {
                Text(
                    "💧 ${day.precipProb}%",
                    fontSize = 10.sp,
                    color = Color(0xFF3E97E8)
                )
            }
        }
    }
}

@Composable
private fun AirQualityCard(aqi: com.qingyu.weather.data.AirQualityData) {
    val color = WeatherPalette.aqiColor(aqi.aqi)
    val isUsAqi = aqi.src.startsWith("Open-Meteo")
    val aqiLabel = if (isUsAqi) "US AQI" else "AQI"
    WeatherCard {
        SectionHeader("空气质量", if (isUsAqi) "US AQI 参考值（美标）" else "实时空气质量")
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .background(color, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${aqi.aqi}",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(aqiLabel, color = Color.White.copy(alpha = 0.9f), fontSize = 8.5.sp)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    aqi.category,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = color
                )
                Text(
                    "首要污染物：${aqi.primary}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
                if (aqi.suggest.isNotBlank()) {
                    Text(
                        aqi.suggest,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        val pollutants = listOf(
            "PM2.5" to (aqi.pm25?.toString() ?: "--"),
            "PM10" to (aqi.pm10?.toString() ?: "--"),
            "O₃" to (aqi.o3?.toString() ?: "--"),
            "NO₂" to (aqi.no2?.toString() ?: "--"),
            "SO₂" to (aqi.so2?.toString() ?: "--"),
            "CO" to (aqi.co?.let { formatCo(it) } ?: "--")
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            pollutants.chunked(3).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowItems.forEach { (label, value) ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    value,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    label,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
        Text(
            "单位：µg/m³（CO 为 mg/m³）",
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@Composable
private fun LifeIndicesCard(data: WeatherData) {
    val indices = remember(data) { LifeIndices.compute(data) }
    if (indices.isEmpty()) return
    WeatherCard {
        SectionHeader("生活指数", "根据实况与预报本地计算")
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            indices.chunked(2).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowItems.forEach { index ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(index.emoji, fontSize = 17.sp)
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        index.title,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    index.level,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                                Text(
                                    index.advice,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        }
                    }
                    if (rowItems.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun WalkingCard(data: WeatherData) {
    val plan = remember(data) { WalkingAdvisor.compute(data) }
    val primary = MaterialTheme.colorScheme.primary
    val verdictColor = when (plan.verdict) {
        "适合散步" -> primary
        "今晚已过" -> Color(0xFFB26A00)
        else -> MaterialTheme.colorScheme.error
    }
    WeatherCard {
        SectionHeader("散步建议", "结合逐小时天气、气温、风力、降水概率与空气质量")
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(primary.copy(alpha = 0.12f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("🚶", fontSize = 22.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        plan.headline,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = verdictColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            plan.verdict,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = verdictColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    plan.tip,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
        if (plan.windows.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                plan.windows.forEach { window ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = primary.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    window.dayLabel,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(Modifier.width(9.dp))
                            Text(
                                "${window.start}–${window.end}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                window.reason,
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SunTimeTile("🌅", "日出", plan.sunrise, "清晨第一缕阳光", Modifier.weight(1f))
            SunTimeTile("🌇", "日落", plan.sunset, "黄昏散步好时光", Modifier.weight(1f))
        }
        if (plan.daylight.isNotBlank()) {
            Text(
                "今日${plan.daylight}，日落前 1 小时光线柔和，适合散步与拍照。",
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun RidingCard(data: WeatherData) {
    val plan = remember(data) { RidingAdvisor.compute(data) }
    val primary = MaterialTheme.colorScheme.primary
    val verdictColor = when (plan.verdict) {
        "适合骑行" -> primary
        "今晚已过" -> Color(0xFFB26A00)
        else -> MaterialTheme.colorScheme.error
    }
    WeatherCard {
        SectionHeader("骑摩托建议", "结合逐小时天气、能见度、风力、降水与空气质量，推荐白天适合骑行的时段")
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(primary.copy(alpha = 0.12f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("🏍️", fontSize = 22.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        plan.headline,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = verdictColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            plan.verdict,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = verdictColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    plan.tip,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
        if (plan.windows.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                plan.windows.forEach { window ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = primary.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    window.dayLabel,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(Modifier.width(9.dp))
                            Text(
                                "${window.start}–${window.end}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                window.reason,
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SunTimeTile(
    emoji: String,
    label: String,
    time: String,
    hint: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(emoji, fontSize = 20.sp)
            Spacer(Modifier.width(8.dp))
            Column {
                Text(label, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    time,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    hint,
                    fontSize = 9.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun DetailsCard(data: WeatherData) {
    val current = data.current
    val items = listOf(
        "体感温度" to current.feelsLike?.let { "${tempInt(it)}°" }.orEmpty().ifBlank { "—" },
        "相对湿度" to current.humidity?.let { "$it%" }.orEmpty().ifBlank { "—" },
        "风况" to buildString {
            append(current.windDirText)
            if (current.windSpeedKmh != null) {
                append(" ${current.windLevel}级 · ${Math.round(current.windSpeedKmh)} km/h")
            }
        },
        "气压" to current.pressure?.let { "$it hPa" }.orEmpty().ifBlank { "—" },
        "能见度" to current.visibilityKm?.let { "${trimNumber(it)} km" }.orEmpty().ifBlank { "—" },
        "紫外线" to current.uvIndex?.let { "$it · ${WeatherCodes.uvLevel(it)}" }.orEmpty().ifBlank { "—" }
    )
    WeatherCard {
        SectionHeader("当前详情", "实况与体感")
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items.chunked(2).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    rowItems.forEach { (label, value) ->
                        Column(Modifier.weight(1f)) {
                            Text(
                                label,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                value,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                    if (rowItems.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceStatusCard(updatedAt: Long) {
    val context = LocalContext.current
    val status = remember(updatedAt) { DeviceStatus.sample(context) }
    WeatherCard {
        SectionHeader("设备状态", "本机内存与存储 · 仅本地读取，不上传")
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    "内存占用",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    status.appMemoryValue(),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Text(
                    status.appMemoryDetail(),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "可用存储",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    status.appStorageValue(),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Text(
                    status.appStorageDetail(),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "CPU ${status.cpuCores} 核 · 刷新天气时同步读取，不常驻后台",
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Footer(data: WeatherData) {
    val uriHandler = LocalUriHandler.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            when (data.source) {
                WeatherSource.OPEN_METEO ->
                    "天气数据 by Open-Meteo.com（CC BY 4.0，点击访问官网）"
                WeatherSource.XIAOMI ->
                    "数据来源：小米天气（北京市气象局 / 彩云天气 / 中国环境监测总站）· 非官方接口，仅供学习自用"
            },
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = if (data.source == WeatherSource.OPEN_METEO) {
                Modifier.clickable {
                    try {
                        uriHandler.openUri("https://open-meteo.com/")
                    } catch (_: Exception) {
                    }
                }
            } else {
                Modifier
            }
        )
        Text(
            "预警与预报仅供参考，请以中国气象局及当地气象台发布为准",
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun WeatherCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                subtitle,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun tempInt(value: Double?): String = value?.let { Math.round(it).toString() } ?: "--"

private fun trimNumber(value: Double): String {
    return if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.CHINA, "%.1f", value)
}

private fun formatCo(value: Double): String {
    return if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.CHINA, "%.1f", value)
}

private fun weekdayCn(day: DayOfWeek): String = when (day) {
    DayOfWeek.MONDAY -> "周一"
    DayOfWeek.TUESDAY -> "周二"
    DayOfWeek.WEDNESDAY -> "周三"
    DayOfWeek.THURSDAY -> "周四"
    DayOfWeek.FRIDAY -> "周五"
    DayOfWeek.SATURDAY -> "周六"
    DayOfWeek.SUNDAY -> "周日"
}

private fun isNightNow(): Boolean {
    val h = LocalTime.now().hour
    return h >= 19 || h < 6
}

private fun isNightOf(pubTime: String?): Boolean {
    if (pubTime.isNullOrBlank()) return isNightNow()
    return try {
        val h = OffsetDateTime.parse(pubTime).hour
        h >= 19 || h < 6
    } catch (_: Exception) {
        isNightNow()
    }
}

private fun isNightAtHour(hourLabel: String): Boolean {
    val h = hourLabel.removeSuffix("时").toIntOrNull() ?: return false
    return h >= 19 || h < 6
}