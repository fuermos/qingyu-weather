package com.qingyu.weather.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import com.qingyu.weather.i18n.AppText as Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.qingyu.weather.data.City
import com.qingyu.weather.data.CityDisplayName
import com.qingyu.weather.data.CityNameError
import com.qingyu.weather.data.LocationCandidate
import com.qingyu.weather.data.LocationSelector
import com.qingyu.weather.data.WeatherCodes
import com.qingyu.weather.data.WeatherData
import com.qingyu.weather.ui.theme.LocalAppSkin
import com.qingyu.weather.ui.theme.WeatherPalette
import java.text.SimpleDateFormat
import java.time.OffsetDateTime
import java.util.Date
import java.util.Locale

@Composable
fun CitiesScreen(
    state: WeatherUiState,
    vm: WeatherViewModel,
    onboarding: Boolean,
    onBack: (() -> Unit)?,
    onCityChosen: () -> Unit
) {
    val context = LocalContext.current
    var localError by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<City?>(null) }
    var pendingRename by remember { mutableStateOf<City?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var renameSaveError by remember { mutableStateOf<String?>(null) }

    fun startSearch(query: String) {
        localError = null
        vm.search(query)
    }

    // 进入城市管理时顺手补刷新缺失/过期的城市天气，让卡片上的温度和实况保持新鲜。
    LaunchedEffect(onboarding, state.cities.size) {
        if (!onboarding && state.cities.isNotEmpty()) {
            vm.refreshAllCities(onlyStale = true)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            localError = null
            fetchLocation(context, onResult = vm::addCurrentLocation) { msg -> localError = msg }
        } else {
            localError = "没有定位权限，可以在系统设置中开启，或直接搜索城市"
        }
    }

    fun requestLocation() {
        vm.clearSearchError()
        localError = null
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED) {
            fetchLocation(context, onResult = vm::addCurrentLocation) { msg -> localError = msg }
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 10.dp, bottom = 28.dp)
        ) {
            if (onboarding) {
                Spacer(Modifier.height(22.dp))
                Text("🌤️", fontSize = 46.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "晴屿天气",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "无广告 · 国内气象数据 · 开源可改\n先添加一个城市，或用当前位置开始",
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp, bottom = 20.dp)
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onBack?.invoke() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "城市管理",
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (state.cities.size > 1) {
                                "${state.cities.size} 个城市 · 首页左右滑动切换"
                            } else {
                                "已保存 ${state.cities.size} 个城市"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (state.cities.isNotEmpty()) {
                        TextButton(
                            onClick = { vm.refreshAllCities(onlyStale = false) },
                            enabled = !state.refreshingAll
                        ) {
                            if (state.refreshingAll) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("刷新中", fontSize = 12.sp)
                            } else {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(2.dp))
                                Text("刷新", fontSize = 12.sp)
                            }
                        }
                        TextButton(onClick = { editing = !editing }) {
                            Text(
                                text = if (editing) "完成" else "编辑",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { startSearch(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("搜索城市，例如：长沙、北京") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.searchQuery.isNotBlank()) {
                        IconButton(onClick = { startSearch("") }) {
                            Icon(Icons.Default.Close, contentDescription = "清空")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.Transparent
                )
            )

            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { requestLocation() },
                enabled = !state.locating,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (state.locating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("正在定位…")
                } else {
                    Icon(
                        Icons.Default.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("使用当前位置")
                }
            }

            val errorText = localError ?: state.searchError ?: state.error
            if (!errorText.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            errorText,
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 13.sp
                        )
                        TextButton(onClick = {
                            localError = null
                            vm.clearSearchError()
                            vm.clearError()
                        }) { Text("知道了") }
                    }
                }
            }

            if (state.searchQuery.isBlank()) {
                if (state.cities.isEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    Text(
                        "热门城市",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("北京", "上海", "广州", "深圳", "长沙", "成都", "杭州", "武汉").forEach { name ->
                            SuggestionChip(
                                onClick = { startSearch(name) },
                                label = { Text(name) }
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "我的城市 · ${state.cities.size}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        if (!editing) {
                            Text(
                                "长按卡片编辑",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (editing) {
                        Text(
                            "编辑模式：用「上移 / 下移」调整首页左右滑动顺序；「重命名」可改显示名称，删除前会再次确认。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        state.cities.forEachIndexed { index, city ->
                            SavedCityCard(
                                city = city,
                                weather = state.weatherByCity[city.id],
                                active = city.id == state.activeCity?.id,
                                editing = editing,
                                canMoveUp = index > 0,
                                canMoveDown = index < state.cities.lastIndex,
                                onSelect = {
                                    if (city.id != state.activeCity?.id) {
                                        vm.selectCity(city)
                                    }
                                    onCityChosen()
                                },
                                onLongPress = { editing = true },
                                onRename = {
                                    pendingRename = city
                                    renameInput = city.name
                                    renameSaveError = null
                                },
                                onMoveUp = { vm.moveCity(city.id, -1) },
                                onMoveDown = { vm.moveCity(city.id, 1) },
                                onDelete = { pendingDelete = city }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "首页左右滑动或点顶部圆点即可切换城市；每个桌面小组件也可以在组件设置里单独指定城市。",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                }
            } else {
                Spacer(Modifier.height(18.dp))
                when {
                    state.searching -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                        }
                    }
                    state.searchError != null -> Unit
                    state.searchResults.isEmpty() -> {
                        Text(
                            "没有找到匹配城市，试试输入城市全名，如「长沙市」",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp)
                        )
                    }
                    else -> {
                        Text(
                            "搜索结果 · ${state.searchResults.size}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            state.searchResults.forEach { city ->
                                SearchResultRow(city = city) {
                                    vm.selectCity(city)
                                    startSearch("")
                                    onCityChosen()
                                }
                            }
                        }
                    }
                }
            }
        }

        pendingDelete?.let { target ->
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text("删除城市") },
                text = {
                    Text("确定删除「${target.name}」吗？该城市的本地天气缓存会一并清除；如果桌面组件单独绑定了该城市，需要重新配置。")
                },
                confirmButton = {
                    TextButton(onClick = {
                        pendingDelete = null
                        vm.removeCity(target.id)
                    }) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDelete = null }) { Text("取消") }
                }
            )
        }

        pendingRename?.let { target ->
            val validation = CityDisplayName.validate(renameInput)
            val nameError = when (validation) {
                CityNameError.EMPTY -> "名称不能为空"
                CityNameError.TOO_LONG -> "最多 20 个字符"
                null -> renameSaveError
            }
            AlertDialog(
                onDismissRequest = { pendingRename = null },
                title = { Text("重命名城市") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = renameInput,
                            onValueChange = {
                                renameInput = it
                                renameSaveError = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("城市显示名称") },
                            singleLine = true,
                            isError = nameError != null,
                            supportingText = { Text(nameError ?: "最多 20 个字符") }
                        )
                        Text(
                            "仅修改首页、桌面组件和通知中的显示名称，不影响天气数据与定位。",
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = validation == null,
                        onClick = {
                            if (vm.renameCity(target.id, renameInput)) {
                                pendingRename = null
                                renameSaveError = null
                            } else {
                                renameSaveError = "保存失败，请重试"
                            }
                        }
                    ) { Text("保存") }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRename = null }) { Text("取消") }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun SavedCityCard(
    city: City,
    weather: WeatherData?,
    active: Boolean,
    editing: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onSelect: () -> Unit,
    onLongPress: () -> Unit,
    onRename: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    val primaryText = if (active) Color.White else MaterialTheme.colorScheme.onSurface
    val secondaryText = if (active) {
        Color.White.copy(alpha = 0.86f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val skin = LocalAppSkin.current
    val gradient = if (active) {
        skin.heroGradient(isNightOf(weather?.current?.pubTime))
    } else {
        listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surface)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(gradient), shape)
            .then(
                if (active) Modifier else Modifier.border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    shape
                )
            )
            .then(
                if (editing) {
                    Modifier
                } else {
                    Modifier.combinedClickable(onClick = onSelect, onLongClick = onLongPress)
                }
            )
            .padding(16.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            city.name,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (active) {
                            Spacer(Modifier.width(6.dp))
                            CityBadge("当前", active = true)
                        }
                        if (weather?.alerts?.isNotEmpty() == true) {
                            Spacer(Modifier.width(6.dp))
                            CityBadge(
                                "⚠️ ${weather.alerts.size} 条预警",
                                active = active,
                                warning = true
                            )
                        }
                    }
                    if (city.affiliation.isNotBlank()) {
                        Text(
                            city.affiliation,
                            fontSize = 11.5.sp,
                            color = secondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    if (weather != null) {
                        val current = weather.current
                        val today = weather.today
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                WeatherCodes.emoji(current.code, isNightOf(current.pubTime)),
                                fontSize = 20.sp
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                current.text,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = primaryText
                            )
                            if (today?.low != null && today.high != null) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "${today.low}°~${today.high}°",
                                    fontSize = 12.sp,
                                    color = secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.height(7.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            weather.aqi?.let { aqi ->
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (active) {
                                        Color.White.copy(alpha = 0.2f)
                                    } else {
                                        WeatherPalette.aqiColor(aqi.aqi).copy(alpha = 0.14f)
                                    },
                                    contentColor = if (active) Color.White else WeatherPalette.aqiColor(aqi.aqi)
                                ) {
                                    Text(
                                        "AQI ${aqi.aqi} ${aqi.category}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                "${formatUpdated(weather.updatedAt)} 更新",
                                fontSize = 10.5.sp,
                                color = secondaryText
                            )
                        }
                    } else {
                        Text(
                            "暂无天气数据，点按切换并加载",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        weather?.current?.temp?.let { "${Math.round(it)}°" } ?: "--°",
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Light,
                        color = primaryText,
                        lineHeight = 38.sp
                    )
                    weather?.current?.feelsLike?.let { feels ->
                        Text(
                            "体感 ${Math.round(feels)}°",
                            fontSize = 10.5.sp,
                            color = secondaryText
                        )
                    }
                }
            }

            if (editing) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EditActionChip("重命名", active = active, enabled = true, onClick = onRename)
                    EditActionChip("↑ 上移", active = active, enabled = canMoveUp, onClick = onMoveUp)
                    EditActionChip("↓ 下移", active = active, enabled = canMoveDown, onClick = onMoveDown)
                    EditActionChip(
                        "删除",
                        active = active,
                        destructive = true,
                        enabled = true,
                        onClick = onDelete
                    )
                }
            }
        }
    }
}

@Composable
private fun CityBadge(text: String, active: Boolean, warning: Boolean = false) {
    val container = when {
        warning && active -> Color.White.copy(alpha = 0.22f)
        warning -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
        active -> Color.White.copy(alpha = 0.22f)
        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    }
    val content = when {
        warning && active -> Color.White
        warning -> MaterialTheme.colorScheme.error
        active -> Color.White
        else -> MaterialTheme.colorScheme.primary
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = container,
        contentColor = content
    ) {
        Text(
            text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun EditActionChip(
    text: String,
    active: Boolean,
    destructive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val content = when {
        !enabled && active -> Color.White.copy(alpha = 0.4f)
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
        destructive && active -> Color.White
        destructive -> MaterialTheme.colorScheme.error
        active -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    val container = when {
        active -> Color.White.copy(alpha = 0.18f)
        destructive -> MaterialTheme.colorScheme.error.copy(alpha = 0.1f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = container,
        contentColor = content
    ) {
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun SearchResultRow(city: City, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    city.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (city.affiliation.isNotBlank()) {
                    Text(
                        city.affiliation,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            Icon(
                Icons.Default.Add,
                contentDescription = "添加",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

private fun formatUpdated(timestamp: Long): String =
    SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(timestamp))

private fun isNightOf(pubTime: String?): Boolean {
    if (pubTime.isNullOrBlank()) return false
    return try {
        val hour = OffsetDateTime.parse(pubTime).hour
        hour >= 19 || hour < 6
    } catch (_: Exception) {
        false
    }
}

private fun Location.toCandidate(): LocationCandidate {
    val acc = if (hasAccuracy() && accuracy.isFinite() && accuracy > 0f) {
        accuracy
    } else {
        LocationSelector.UNKNOWN_ACCURACY_METERS
    }
    return LocationCandidate(
        latitude = latitude,
        longitude = longitude,
        timeMs = time,
        accuracyMeters = acc,
        provider = provider.orEmpty()
    )
}

@SuppressLint("MissingPermission")
private fun fetchLocation(
    context: Context,
    onResult: (Double, Double) -> Unit,
    onError: (String) -> Unit
) {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    if (lm == null) {
        onError("此设备不支持定位，请手动搜索城市")
        return
    }

    val now = System.currentTimeMillis()
    val lastCandidates = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER
    ).mapNotNull { p ->
        try {
            lm.getLastKnownLocation(p)?.toCandidate()
        } catch (_: Exception) {
            null
        }
    }
    val bestLast = LocationSelector.pickBest(lastCandidates, now)
    if (bestLast != null && !LocationSelector.shouldRequestFresh(bestLast)) {
        onResult(bestLast.latitude, bestLast.longitude)
        return
    }
    val fallback = LocationSelector.pickFallback(lastCandidates, now)

    val gpsOn = try {
        lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
    } catch (_: Exception) {
        false
    }
    val networkOn = try {
        lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    } catch (_: Exception) {
        false
    }
    val providers = LocationSelector.providerOrder(gpsOn, networkOn)
    if (providers.isEmpty()) {
        if (fallback != null) {
            onResult(fallback.latitude, fallback.longitude)
        } else {
            onError("系统定位服务未开启，请开启定位或手动搜索城市")
        }
        return
    }

    var finished = false
    val handler = Handler(Looper.getMainLooper())
    val freshCandidates = ArrayList<LocationCandidate>()
    val pending = providers.toMutableSet()
    val listeners = ArrayList<Pair<String, LocationListener>>()

    fun cleanup() {
        handler.removeCallbacksAndMessages(null)
        listeners.forEach { (_, listener) ->
            try {
                lm.removeUpdates(listener)
            } catch (_: Exception) {
            }
        }
    }

    fun finishWith(candidate: LocationCandidate?) {
        if (finished) return
        finished = true
        cleanup()
        if (candidate != null) {
            onResult(candidate.latitude, candidate.longitude)
        } else {
            onError("定位超时，请到窗边重试或手动搜索城市")
        }
    }

    fun evaluate(force: Boolean) {
        if (finished) return
        val all = lastCandidates + freshCandidates
        val currentNow = System.currentTimeMillis()
        val best = LocationSelector.pickBest(all, currentNow)
        if (force) {
            finishWith(best ?: LocationSelector.pickFallback(all, currentNow) ?: fallback)
            return
        }
        if (best != null && !LocationSelector.shouldRequestFresh(best)) {
            val fromFresh = freshCandidates.any {
                it.latitude == best.latitude && it.longitude == best.longitude &&
                    it.timeMs == best.timeMs && it.accuracyMeters == best.accuracyMeters
            }
            // 新鲜的高精度定位立即返回；仅有高精度旧位置时也可以直接使用。
            if (fromFresh || best.accuracyMeters <= 200f) {
                finishWith(best)
            }
            return
        }
        if (pending.isEmpty()) {
            finishWith(best ?: LocationSelector.pickFallback(all, currentNow) ?: fallback)
        }
    }

    for (provider in providers) {
        val listener = object : LocationListener {
            override fun onLocationChanged(loc: Location) {
                if (finished) return
                val candidate = loc.toCandidate()
                freshCandidates.removeAll {
                    it.provider == candidate.provider && it.timeMs == candidate.timeMs
                }
                freshCandidates.add(candidate)
                pending.remove(provider)
                evaluate(false)
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {
            }

            override fun onProviderEnabled(provider: String) {}

            override fun onProviderDisabled(provider: String) {
                if (finished) return
                pending.remove(provider)
                evaluate(false)
            }
        }
        listeners.add(provider to listener)
        try {
            lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
        } catch (_: Exception) {
            pending.remove(provider)
        }
    }
    evaluate(false)
    if (finished) return
    if (pending.isEmpty()) {
        evaluate(true)
        return
    }
    handler.postDelayed({ evaluate(true) }, 8000)
}