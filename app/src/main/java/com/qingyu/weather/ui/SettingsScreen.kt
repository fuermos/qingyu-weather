package com.qingyu.weather.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import com.qingyu.weather.i18n.AppText as Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.qingyu.weather.BuildConfig
import com.qingyu.weather.data.TimeZoneMode
import com.qingyu.weather.data.WeatherBackupCodec
import com.qingyu.weather.data.WeatherBackupData
import com.qingyu.weather.data.WeatherRepository
import com.qingyu.weather.i18n.AppLanguage
import com.qingyu.weather.i18n.localizedToast
import com.qingyu.weather.data.WeatherSource
import com.qingyu.weather.notify.NotificationHelper
import com.qingyu.weather.sync.StepCounter
import com.qingyu.weather.sync.StepSyncClient
import kotlinx.coroutines.launch
import com.qingyu.weather.ui.theme.AppFontSize
import com.qingyu.weather.ui.theme.AppSkin
import com.qingyu.weather.ui.theme.SkinPatternCanvas
import com.qingyu.weather.update.ApkInstaller
import com.qingyu.weather.update.UpdateChecker
import com.qingyu.weather.widget.WidgetFontSize
import com.qingyu.weather.widget.WidgetOpacity
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SettingsScreen(
    state: WeatherUiState,
    vm: WeatherViewModel,
    onBack: () -> Unit,
    onOpenWidgets: () -> Unit
) {
    val context = LocalContext.current
    var hasNotificationPermission by remember {
        mutableStateOf(NotificationHelper.hasPermission(context))
    }
    var canInstallPackages by remember { mutableStateOf(ApkInstaller.canInstall(context)) }
    val stepRepo = remember { WeatherRepository(context) }
    var hasStepPermission by remember { mutableStateOf(StepCounter.hasPermission(context)) }
    var stepSyncEnabled by remember { mutableStateOf(stepRepo.getStepSyncEnabled()) }
    var stepHost by remember { mutableStateOf(stepRepo.getStepSyncHost()) }
    var stepStatus by remember { mutableStateOf(stepRepo.getStepSyncStatus()) }
    var stepBusy by remember { mutableStateOf(false) }
    var pendingBackup by remember { mutableStateOf<WeatherBackupData?>(null) }
    val stepScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = NotificationHelper.hasPermission(context)
                canInstallPackages = ApkInstaller.canInstall(context)
                hasStepPermission = StepCounter.hasPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) {
        // 每次进入设置页都重新检查，避免沿用启动时缓存的旧版本信息（连续发版时会提示升级两次）。
        if (!state.updateChecking && !state.updateDownloading) {
            vm.checkForUpdates(silent = true)
        }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = NotificationHelper.hasPermission(context)
        if (granted) vm.onNotificationPermissionGranted()
    }
    val stepPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasStepPermission = StepCounter.hasPermission(context)
        if (granted && stepSyncEnabled && !stepBusy) {
            stepScope.launch {
                stepBusy = true
                val result = StepSyncClient.pushTodaySteps(context)
                stepStatus = result.message
                stepBusy = false
            }
        } else if (!granted) {
            stepStatus = "未授予「身体活动」权限，无法读取步数"
            stepRepo.setStepSyncStatus(stepStatus)
        }
    }
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val json = vm.exportBackupJson()
                val stream = context.contentResolver.openOutputStream(uri)
                    ?: throw IOException("无法打开输出文件")
                stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                localizedToast(context, "备份已导出", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                localizedToast(context, "导出备份失败：${e.message ?: "未知错误"}", Toast.LENGTH_LONG).show()
            }
        }
    }
    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > WeatherBackupCodec.MAX_FILE_BYTES) {
                            throw IllegalArgumentException("备份文件过大，请选择 512KB 以内的文件")
                        }
                        out.write(buffer, 0, read)
                    }
                    out.toByteArray()
                } ?: throw IOException("无法打开输入文件")
                pendingBackup = WeatherBackupCodec.parse(bytes.toString(Charsets.UTF_8))
            } catch (e: IllegalArgumentException) {
                localizedToast(context, e.message ?: "备份文件无效", Toast.LENGTH_LONG).show()
            } catch (e: IOException) {
                localizedToast(context, e.message ?: "读取备份文件失败", Toast.LENGTH_LONG).show()
            } catch (_: Exception) {
                localizedToast(context, "读取备份文件失败", Toast.LENGTH_LONG).show()
            }
        }
    }
    val launchInstall = {
        val path = state.updateApkPath
        if (path == null) {
            com.qingyu.weather.i18n.localizedToast(context, "还没有下载安装包", Toast.LENGTH_SHORT).show()
        } else if (!ApkInstaller.canInstall(context)) {
            canInstallPackages = false
            com.qingyu.weather.i18n.localizedToast(context, "请先允许「安装未知应用」，返回后再点立即安装", Toast.LENGTH_LONG).show()
            ApkInstaller.openInstallPermissionSettings(context)
        } else {
            val ok = ApkInstaller.install(context, File(path))
            if (!ok) {
                com.qingyu.weather.i18n.localizedToast(context, "无法启动系统安装器，请到 GitHub Release 手动下载", Toast.LENGTH_LONG).show()
            }
        }
    }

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
                "设置",
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Spacer(Modifier.height(10.dp))

        SectionLabel("语言 / Language")
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(vertical = 6.dp)) {
                AppLanguage.entries.forEach { language ->
                    ChoiceRow(
                        label = language.nativeName,
                        selected = state.language == language.id,
                        onClick = { if (state.language != language.id) vm.setLanguage(language.id) }
                    )
                }
            }
        }
        Text(
            "默认简体中文；切换后立即生效，并同步桌面小组件与提醒文案。",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
        )

        Spacer(Modifier.height(18.dp))
        SectionLabel("应用更新")
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "当前版本 v${BuildConfig.VERSION_NAME}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            when {
                                state.updateChecking -> "正在检查 GitHub Release…"
                                state.updateInfo != null -> "发现新版本 v${state.updateInfo.version}"
                                state.updateChecked && state.updateError.isNullOrBlank() -> "已是最新版本"
                                else -> "通过 GitHub Releases 检查更新"
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    if (state.updateChecking) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else {
                        TextButton(
                            onClick = { vm.checkForUpdates(false) },
                            enabled = !state.updateDownloading
                        ) { Text("检查更新") }
                    }
                }

                state.updateInfo?.let { info ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "新版本 v${info.version}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (info.notes.isNotBlank()) {
                        Text(
                            info.notes.trim().take(400),
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    when {
                        state.updateDownloading -> {
                            LinearProgressIndicator(
                                progress = { state.updateProgress / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "正在下载安装包 ${state.updateProgress}%",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        state.updateApkPath != null -> {
                            if (!canInstallPackages) {
                                Text(
                                    "需要允许「安装未知应用」才能完成升级。",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!canInstallPackages) {
                                    OutlinedButton(
                                        onClick = {
                                            canInstallPackages = ApkInstaller.canInstall(context)
                                            ApkInstaller.openInstallPermissionSettings(context)
                                        },
                                        shape = RoundedCornerShape(14.dp)
                                    ) { Text("去允许") }
                                }
                                Button(
                                    onClick = launchInstall,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp)
                                ) { Text("立即安装 v${info.version}") }
                            }
                        }
                        info.apkUrl != null -> {
                            Button(
                                onClick = vm::downloadUpdate,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) { Text("一键升级到 v${info.version}") }
                        }
                        else -> {
                            Button(
                                onClick = {
                                    try {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(info.pageUrl))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    } catch (_: Exception) {
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) { Text("打开发布页下载") }
                        }
                    }
                }

                state.updateError?.let { err ->
                    Text(
                        err,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "更新来源：GitHub Release（${UpdateChecker.GITHUB_OWNER}/${UpdateChecker.GITHUB_REPO}）。无法访问 GitHub 时可稍后重试或到仓库手动下载。",
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("数据备份与恢复")
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "将城市列表、提醒阈值、闹钟、语言、皮肤、组件偏好与计步同步设置导出为本地 JSON 文件；不包含天气缓存，不使用账号或存储权限。",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { exportBackupLauncher.launch(defaultBackupFileName()) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    ) { Text("导出备份") }
                    OutlinedButton(
                        onClick = {
                            importBackupLauncher.launch(
                                arrayOf("application/json", "text/plain", "*/*")
                            )
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    ) { Text("导入恢复") }
                }
                Text(
                    "导入会先校验文件并再次确认覆盖；恢复后天气缓存会重新获取。",
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 9.dp)
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("天气数据源")
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                WeatherSource.entries.forEach { source ->
                    val selected = state.dataSource == source
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.setDataSource(source) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { vm.setDataSource(source) }
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 4.dp)
                        ) {
                            Text(
                                source.label,
                                fontSize = 15.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                source.description,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                    if (source != WeatherSource.entries.last()) {
                        Spacer(Modifier.height(4.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "切换后当前城市、后台任务与桌面组件会改用新数据源。Open-Meteo 不提供国内气象预警与分钟级降水，预警和降雨提醒仅在小米天气数据源下生效。",
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (state.dataSource == WeatherSource.OPEN_METEO) {
                    TextButton(
                        onClick = {
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://open-meteo.com/"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } catch (_: Exception) {
                            }
                        }
                    ) { Text("访问 Open-Meteo 官网（数据署名）") }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("应用皮肤")
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    "11 套原创皮肤 + 跟随系统。切换后首页主视觉、页面背景、卡片与按钮配色立即生效；纹理均为程序绘制，不使用第三方 IP 素材。",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                val fontScale = LocalDensity.current.fontScale
                // 系统字体放大或 App 特大字号叠加后，双列卡片宽度会挤到换行/截断，改用单列。
                val skinColumns = if (fontScale >= 1.6f) 1 else 2
                val skinRows = AppSkin.entries.chunked(skinColumns)
                skinRows.forEachIndexed { index, rowSkins ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowSkins.forEach { skin ->
                            SkinOptionCard(
                                skin = skin,
                                selected = state.appSkin == skin.id,
                                onClick = { vm.setAppSkin(skin.id) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                        if (skinColumns == 2 && rowSkins.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                    if (index < skinRows.lastIndex) {
                        Spacer(Modifier.height(10.dp))
                    }
                }
                Text(
                    "「跟随系统」会随系统深色模式在「深色玻璃 / 浅色卡片」间自动切换；选择具体皮肤后保持固定风格。",
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("时间显示")
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(vertical = 6.dp)) {
                TimeZoneMode.entries.forEach { mode ->
                    ChoiceRow(
                        label = mode.label,
                        selected = state.timeZoneMode == mode,
                        onClick = { vm.setTimeZoneMode(mode) }
                    )
                }
            }
        }
        Text(
            "默认使用北京时间，国内用户无需修改。添加海外城市时可选「跟随城市」，Open-Meteo 数据会按当地时区显示逐小时预报、日出日落与散步建议；小米天气源始终按北京时间显示。",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
        )

        Spacer(Modifier.height(18.dp))
        SectionLabel("字体大小")
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "应用字体",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        AppFontSize.fromId(state.appFontSize).percentText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    "调整首页、城市、设置等应用内文字大小，立即生效；会与系统字体大小叠加。",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Spacer(Modifier.height(9.dp))
                FontSizeSelector(
                    options = AppFontSize.entries.map { it.id to it.label },
                    selectedId = state.appFontSize,
                    onSelect = vm::setAppFontSize
                )

                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "桌面小组件字号",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        WidgetFontSize.fromId(state.widgetFontSize).percentText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    "同时调整所有桌面组件里的城市、温度、逐小时与预报文字；修改后立即刷新桌面组件。5 档最高 200%；超大档面向老人/大字号需求，主要文字最高放大到 180%–200%，并自动收起逐小时、AQI、降雨提示等次要行；2×1 受宽度限制温度最高 155%。如需更换字体样式（思源黑体/霞鹜文楷等），在「桌面小组件」面板选择新组件默认字体，或点桌面组件上的 Aa 切换。",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Spacer(Modifier.height(9.dp))
                FontSizeSelector(
                    options = WidgetFontSize.entries.map { it.id to it.label },
                    selectedId = state.widgetFontSize,
                    onSelect = vm::setWidgetFontSize
                )
                Text(
                    "也可以进入「桌面小组件」面板边看预览边调字号，或在添加组件时选择。",
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 9.dp)
                )

                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "桌面小组件透明度",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        WidgetOpacity.fromId(state.widgetOpacity).percentText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    "只调整组件背景透明度，文字保持不透明，方便透出桌面壁纸；修改后立即刷新所有桌面组件。",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Spacer(Modifier.height(9.dp))
                FontSizeSelector(
                    options = WidgetOpacity.entries.map { it.id to it.label },
                    selectedId = state.widgetOpacity,
                    onSelect = vm::setWidgetOpacity
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("自动更新")
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(vertical = 6.dp)) {
                listOf(
                    30 to "每 30 分钟",
                    60 to "每 1 小时",
                    120 to "每 2 小时",
                    0 to "仅手动更新"
                ).forEach { (value, label) ->
                    ChoiceRow(
                        label = label,
                        selected = state.refreshMinutes == value,
                        onClick = { vm.setRefreshMinutes(value) }
                    )
                }
            }
        }
        Text(
            "后台更新由系统统一调度，部分国产系统需要在电池设置中将晴屿天气设为「无限制」并允许自启动，桌面小组件才能按时刷新。",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
        )

        Spacer(Modifier.height(18.dp))
        SectionLabel("桌面计步同步")
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                NotificationSwitchRow(
                    title = "开启桌面计步同步",
                    subtitle = "读取手机系统计步传感器，推送到同一 Wi-Fi 下的 Windows 桌面组件；天气后台刷新时也会顺带同步。",
                    checked = stepSyncEnabled,
                    onCheckedChange = { checked ->
                        stepSyncEnabled = checked
                        stepRepo.setStepSyncEnabled(checked)
                        if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !StepCounter.hasPermission(context)) {
                            try {
                                stepPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                            } catch (_: Exception) {
                            }
                        }
                    }
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = stepHost,
                    onValueChange = { stepHost = it },
                    label = { Text("桌面地址（电脑 IP:端口，默认 8765）") },
                    placeholder = { Text("例如 192.168.0.14:8765") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    enabled = !stepBusy,
                    onClick = {
                        val normalized = StepSyncClient.normalizeHost(stepHost)
                        if (normalized == null) {
                            stepStatus = "请先填写桌面地址，例如 192.168.0.14:8765"
                            stepRepo.setStepSyncStatus(stepStatus)
                        } else {
                            stepHost = normalized
                            stepRepo.setStepSyncHost(normalized)
                            if (!stepSyncEnabled) {
                                stepSyncEnabled = true
                                stepRepo.setStepSyncEnabled(true)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !StepCounter.hasPermission(context)) {
                                try {
                                    stepPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                                } catch (_: Exception) {
                                }
                            } else if (!StepCounter.hasSensor(context)) {
                                stepStatus = "本机没有计步传感器，可改用支持局域网推送的手表或桥接工具"
                                stepRepo.setStepSyncStatus(stepStatus)
                            } else if (!stepBusy) {
                                stepScope.launch {
                                    stepBusy = true
                                    val result = StepSyncClient.pushTodaySteps(context)
                                    stepStatus = result.message
                                    stepBusy = false
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(if (stepBusy) "正在同步…" else "读取今日步数并同步")
                }
                if (stepStatus.isNotBlank()) {
                    Text(
                        stepStatus,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                Text(
                    "电脑端需运行晴屿天气桌面组件并处于同一局域网；组件右键菜单「计步同步」可查看并复制推送地址。桌面接口同时接受 POST /steps 的 JSON 数据，方便后续接入支持局域网推送的手表或桥接工具。",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        val requestNotificationPermissionIfNeeded = {
            if (!hasNotificationPermission &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            ) {
                try {
                    notificationPermissionLauncher.launch(
                        Manifest.permission.POST_NOTIFICATIONS
                    )
                } catch (_: Exception) {
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        ReminderSettingsSection(
            state = state,
            vm = vm,
            hasNotificationPermission = hasNotificationPermission,
            requestNotificationPermissionIfNeeded = requestNotificationPermissionIfNeeded
        )

        Spacer(Modifier.height(18.dp))
        SectionLabel("桌面小组件")
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "长按桌面空白处 → 小组件 → 晴屿天气",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(6.dp))
                listOf(
                    "2×1 迷你条：图标、温度、城市，带换肤与刷新",
                    "4×1 紧凑条：城市、温度、明天天气、AQI，带换肤 / 字体 / 刷新",
                    "2×2 当前天气：当前天气 + 未来 2 天与 AQI",
                    "4×2 综合天气：实况 + 逐小时 + 未来 3 天",
                    "4×3 多日预报：实况 + 逐小时 + 未来 5 天",
                    "4×4 大号多日：实况 + 逐小时 + 短临降水 + 未来 6 天"
                ).forEach { line ->
                    Text(
                        "•  $line",
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "每个组件可单独选择城市、5 套配色 + 跟随系统（桌面点 ◐ 切换）与 4 款开源字体（桌面点 Aa 切换）；字号在上方「字体大小」统一调整。点城市名（带 ›）或任意天气内容可进入 App；点 ↻ 只在原地刷新天气，不会打开应用，断网或刷新失败时按钮会变成「重试 / !」并保留上次数据。内置字体均为 SIL OFL 1.1 开源授权，可按许可免费使用与再分发。",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onOpenWidgets,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("一键添加桌面小组件")
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("数据与说明")
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "天气数据来源",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    when (state.dataSource) {
                        WeatherSource.OPEN_METEO ->
                            "Open-Meteo 开放天气接口（api.open-meteo.com / air-quality-api.open-meteo.com），天气数据来自 ECMWF、GFS、ICON 等数值预报模式，空气质量为 US AQI 参考值。非商业使用免费、无需 API Key，按 CC BY 4.0 许可需保留 Open-Meteo 署名；商业使用需另行取得授权。城市搜索优先使用 Photon（photon.komoot.io，数据 © OpenStreetMap contributors，ODbL 许可），支持全国城市、县级市与区县，Open-Meteo Geocoding 仅作兜底。本应用与上述服务无关联。"
                        WeatherSource.XIAOMI ->
                            "小米天气接口（weatherapi.market.xiaomi.com），聚合北京市气象局、彩云天气与中国环境监测总站数据。实况、15 日预报、逐小时预报、空气质量、分钟级降水与气象预警均来自该源。本应用与上述机构无关联，接口并非官方开放 API，仅供个人学习与自用，请勿用于商业用途。"
                    },
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "数据说明",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    when (state.dataSource) {
                        WeatherSource.OPEN_METEO ->
                            "Open-Meteo 不提供中国气象预警与分钟级降水：预警卡片为空、不推送气象预警；降雨提醒改用逐小时降水概率（未来 3 小时 ≥60%，设备时间 22:00–08:00 静音）。逐小时预报与日期默认按北京时间显示，可在「时间显示」切换为跟随城市时区（小米源始终按北京时间）。如需国内气象预警可切换到小米天气源并自行确认使用边界。"
                        WeatherSource.XIAOMI ->
                            "该接口包含气象预警与分钟级降水，但接口并非官方开放 API；请遵守数据提供方条款，不要高频抓取或用于商业用途。"
                    },
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "生活指数",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "穿衣、洗车、运动、晾晒、感冒等指数由本应用根据实况与预报数据本地计算，仅供参考。",
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "离线语音",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "内置精修音色由 mili-tts v0.3.1 提供（共享双语 trunk、九个 FiLM 音色适配器（3 个官方音色 + 6 个自定义音色）与 mili-yomi-zh 多音字模型），代码、模型与音色按 Apache-2.0 许可分发；完整 LICENSE 与 NOTICE 文本随应用附带于 assets/licenses/。",
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "预警信息请以中国气象局及当地气象台官方发布为准。",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "晴屿天气 v${BuildConfig.VERSION_NAME} · 自用开源项目",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    pendingBackup?.let { backup ->
        AlertDialog(
            onDismissRequest = { pendingBackup = null },
            title = { Text("恢复备份") },
            text = {
                Column {
                    Text("将覆盖当前城市与设置，天气缓存会清空后重新获取。")
                    Spacer(Modifier.height(8.dp))
                    Text("备份版本：v${backup.appVersion}")
                    Spacer(Modifier.height(4.dp))
                    Text("包含城市：${backup.cities.size} 个")
                    Spacer(Modifier.height(4.dp))
                    Text("导出时间：${formatBackupTime(backup.exportedAt)}")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingBackup = null
                    vm.restoreBackup(backup)
                    stepSyncEnabled = stepRepo.getStepSyncEnabled()
                    stepHost = stepRepo.getStepSyncHost()
                    stepStatus = stepRepo.getStepSyncStatus()
                    localizedToast(context, "备份已恢复", Toast.LENGTH_SHORT).show()
                }) { Text("覆盖并恢复", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingBackup = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SkinOptionCard(
    skin: AppSkin,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    val previewSkin = if (skin == AppSkin.SYSTEM) null else skin
    val swatchBrush = if (previewSkin != null) {
        Brush.linearGradient(previewSkin.heroGradient(false))
    } else {
        Brush.linearGradient(
            listOf(
                AppSkin.DARK_GLASS.heroColors.first(),
                AppSkin.DARK_GLASS.heroColors.last(),
                AppSkin.LIGHT_CARD.heroColors.first(),
                AppSkin.LIGHT_CARD.heroColors.last()
            )
        )
    }
    val titleColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val descColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
        },
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            }
        ),
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(swatchBrush)
            ) {
                if (previewSkin != null) {
                    SkinPatternCanvas(
                        pattern = previewSkin.pattern,
                        color = previewSkin.patternColor,
                        modifier = Modifier.matchParentSize()
                    )
                } else {
                    Row(Modifier.matchParentSize()) {
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(AppSkin.DARK_GLASS.scheme.background)
                        )
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(AppSkin.LIGHT_CARD.scheme.background)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    skin.label,
                    fontSize = 13.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (selected) {
                    Text(
                        "✓",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                skin.description,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                color = descColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
private fun NotificationSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                subtitle,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

@Composable
private fun FontSizeSelector(
    options: List<Pair<String, String>>,
    selectedId: String,
    onSelect: (String) -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // 常规字号最多一行四档；5 档字号折成两行（3+2）；系统字体与 App 特大字号叠加、
        // 或窄屏时拆成 2 列，避免等宽选项互相挤压、文字换行或高度参差。
        val columns = when {
            options.size <= 2 -> options.size
            fontScale >= 1.45f || maxWidth < 300.dp -> 2
            options.size > 4 -> 3
            else -> options.size
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.chunked(columns).forEach { rowOptions ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowOptions.forEach { (id, label) ->
                        val selected = id == selectedId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelect(id) }
                        ) {
                            Text(
                                label,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 8.dp)
                            )
                        }
                    }
                    // 末行不足一列时补占位，保持与上一行等宽对齐。
                    repeat(columns - rowOptions.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(
            label,
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 4.dp)
        )
    }
}

private fun defaultBackupFileName(): String {
    val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))
    return "qingyu-weather-backup-$stamp.json"
}

private fun formatBackupTime(ms: Long): String {
    if (ms <= 0L) return "—"
    return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(ms))
}