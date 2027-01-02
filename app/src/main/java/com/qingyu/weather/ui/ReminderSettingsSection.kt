package com.qingyu.weather.ui

import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import com.qingyu.weather.i18n.AppText as Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.qingyu.weather.alarm.WeatherAlarmScheduler
import com.qingyu.weather.data.AlertPolicy
import com.qingyu.weather.data.WeatherChangeAdvisor
import com.qingyu.weather.tts.EdgeTtsOptions
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderSettingsSection(
    state: WeatherUiState,
    vm: WeatherViewModel,
    hasNotificationPermission: Boolean,
    requestNotificationPermissionIfNeeded: () -> Unit
) {
    val context = LocalContext.current
    var canExactAlarm by remember { mutableStateOf(WeatherAlarmScheduler.canScheduleExact(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canExactAlarm = WeatherAlarmScheduler.canScheduleExact(context)
                vm.onAlarmPermissionMaybeChanged()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val anyNotifyEnabled = state.notifyAlertsEnabled || state.notifyRainEnabled ||
        state.notifyChangeEnabled || state.alarmEnabled || state.earthquakeEnabled

    SectionLabel("通知提醒（三档独立开关）")
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            // 1) 极端天气
            ReminderSwitchRow(
                title = "极端天气预警",
                subtitle = "按预警等级与类型筛选；小米源用官方等级，Open-Meteo 源用数值兜底（标明参考）",
                checked = state.notifyAlertsEnabled,
                onCheckedChange = { checked ->
                    vm.setNotifyAlertsEnabled(checked)
                    if (checked) requestNotificationPermissionIfNeeded()
                }
            )
            if (state.notifyAlertsEnabled) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "最低预警等级",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AlertPolicy.LEVELS.forEach { (id, label) ->
                        ChoiceChip(
                            text = label,
                            selected = state.alertMinLevel == id,
                            onClick = { vm.setAlertMinLevel(id) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "提醒类型（全选 = 全部类型）",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                val allTypes = state.alertTypes.isEmpty()
                val selectedSet = if (allTypes) AlertPolicy.ALERT_TYPES.toSet() else state.alertTypes
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AlertPolicy.ALERT_TYPES.forEach { type ->
                        ChoiceChip(
                            text = type,
                            selected = type in selectedSet,
                            onClick = {
                                val next = if (type in selectedSet) selectedSet - type else selectedSet + type
                                vm.setAlertTypes(
                                    if (next.isEmpty() || next.size >= AlertPolicy.ALERT_TYPES.size) {
                                        emptySet()
                                    } else {
                                        next
                                    }
                                )
                            }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                HintText("默认橙色及以上；极端预警与地震速报不受 22:00–08:00 夜间静音限制。")
            }

            SoftDivider()
            // 2) 雨雪
            ReminderSwitchRow(
                title = "降雨 / 降雪提醒",
                subtitle = "Open-Meteo 按未来 3 小时降水概率阈值；小米源按分钟级降水；22:00–08:00 静音",
                checked = state.notifyRainEnabled,
                onCheckedChange = { checked ->
                    vm.setNotifyRainEnabled(checked)
                    if (checked) requestNotificationPermissionIfNeeded()
                }
            )
            if (state.notifyRainEnabled) {
                Spacer(Modifier.height(8.dp))
                StepperRow(
                    label = "未来 3 小时降水概率阈值",
                    valueText = "≥ ${state.rainProbThreshold}%",
                    canMinus = state.rainProbThreshold > 40,
                    canPlus = state.rainProbThreshold < 90,
                    onMinus = { vm.setRainProbThreshold(state.rainProbThreshold - 10) },
                    onPlus = { vm.setRainProbThreshold(state.rainProbThreshold + 10) }
                )
                HintText("40%–90%，每档 10%；仅影响 Open-Meteo 概率型提醒，小米源使用分钟级降水描述。")
            }

            SoftDivider()
            // 3) 天气突变
            ReminderSwitchRow(
                title = "一天中天气突变提醒",
                subtitle = "未来 3 小时气温骤变或降水概率跃升；22:00–08:00 静音",
                checked = state.notifyChangeEnabled,
                onCheckedChange = { checked ->
                    vm.setNotifyChangeEnabled(checked)
                    if (checked) requestNotificationPermissionIfNeeded()
                }
            )
            if (state.notifyChangeEnabled) {
                Spacer(Modifier.height(8.dp))
                val tempOptions = WeatherChangeAdvisor.TEMP_OPTIONS
                StepperRow(
                    label = "气温骤变阈值",
                    valueText = "${state.changeTempThreshold}°C / 3 小时",
                    canMinus = state.changeTempThreshold > tempOptions.first(),
                    canPlus = state.changeTempThreshold < tempOptions.last(),
                    onMinus = { vm.setChangeTempThreshold((state.changeTempThreshold - 2).coerceAtLeast(4)) },
                    onPlus = { vm.setChangeTempThreshold((state.changeTempThreshold + 2).coerceAtMost(10)) }
                )
                StepperRow(
                    label = "降水概率跃升阈值",
                    valueText = "+${state.changePrecipThreshold}% / 3 小时",
                    canMinus = state.changePrecipThreshold > 30,
                    canPlus = state.changePrecipThreshold < 60,
                    onMinus = { vm.setChangePrecipThreshold(state.changePrecipThreshold - 10) },
                    onPlus = { vm.setChangePrecipThreshold(state.changePrecipThreshold + 10) }
                )
                HintText("当前已在降水时不会重复用降水概率跃升提醒；温差按当前气温与未来 3 小时最大偏差计算。")
            }

            SoftDivider()
            ReminderSwitchRow(
                title = "语音播报极端预警与地震速报",
                subtitle = "使用闹钟音量；天气闹钟始终会语音播报",
                checked = state.voiceAlertsEnabled,
                onCheckedChange = { vm.setVoiceAlertsEnabled(it) }
            )

            if (anyNotifyEnabled && !hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "通知权限尚未开启，系统不会展示提醒。",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { requestNotificationPermissionIfNeeded() },
                    shape = RoundedCornerShape(14.dp)
                ) { Text("授予通知权限") }
            }
            if (anyNotifyEnabled) {
                HintText("三类提醒互相独立；降雨/降雪概率型与天气突变提醒按设备本地时间 22:00–08:00 静音；后台刷新间隔会影响提醒及时性。")
            }
        }
    }

    Spacer(Modifier.height(18.dp))
    SectionLabel("语音播报与天气闹钟")
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                "语音引擎",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChoiceChip(
                    text = "系统语音（离线）",
                    selected = state.ttsEngine == EdgeTtsOptions.ENGINE_SYSTEM,
                    onClick = { vm.setTtsEngine(EdgeTtsOptions.ENGINE_SYSTEM) }
                )
                ChoiceChip(
                    text = "内置精修（离线）",
                    selected = state.ttsEngine == EdgeTtsOptions.ENGINE_MILI,
                    onClick = { vm.setTtsEngine(EdgeTtsOptions.ENGINE_MILI) }
                )
                ChoiceChip(
                    text = "Edge 在线音色",
                    selected = state.ttsEngine == EdgeTtsOptions.ENGINE_EDGE,
                    onClick = { vm.setTtsEngine(EdgeTtsOptions.ENGINE_EDGE) }
                )
            }
            when (state.ttsEngine) {
                EdgeTtsOptions.ENGINE_MILI -> {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "精修音色",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    val selectedMiliId = EdgeTtsOptions.normalizeMiliVoice(state.ttsMiliVoice)
                    val selectedMili = EdgeTtsOptions.miliVoices.firstOrNull { it.id == selectedMiliId }
                        ?: EdgeTtsOptions.miliVoices.first()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EdgeTtsOptions.miliVoices.forEach { voice ->
                            ChoiceChip(
                                text = voice.label,
                                selected = selectedMiliId == voice.id,
                                onClick = { vm.setTtsMiliVoice(voice.id) }
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        selectedMili.description,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        selectedMili.recommendedFor,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HintText("内置 mili-tts v0.3.1 离线神经语音（Apache-2.0），含 9 个音色（3 个官方音色与 6 个自定义音色），支持中英文，无需联网。模型约 9.2 MB 随安装包附带，首次使用自动校验并解压；合成失败时回退系统语音。")
                }
                EdgeTtsOptions.ENGINE_EDGE -> {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Edge 音色",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EdgeTtsOptions.voices.forEach { voice ->
                            ChoiceChip(
                                text = voice.label,
                                selected = EdgeTtsOptions.normalizeVoice(state.ttsVoice) == voice.id,
                                onClick = { vm.setTtsVoice(voice.id) }
                            )
                        }
                    }
                    HintText("Edge TTS 为非官方在线接口，需要联网，可能限流或变更；失败时自动回退系统语音。播报文本会发送到微软服务，短句音频缓存在应用缓存目录。")
                }
                else -> {
                    HintText("系统 TTS 离线可用，音色随系统「文字转语音」设置；建议在系统设置中安装中文语音包。")
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = { vm.previewVoice() },
                    shape = RoundedCornerShape(14.dp)
                ) { Text("试听当前语音") }
                Spacer(Modifier.width(10.dp))
                Text(
                    "播放一句示例",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SoftDivider()
            ReminderSwitchRow(
                title = "天气闹钟",
                subtitle = "到点先刷新当前城市天气（最多等 12 秒），再语音播报天气与降水/预警",
                checked = state.alarmEnabled,
                onCheckedChange = { checked ->
                    vm.setAlarmEnabled(checked)
                    if (checked) requestNotificationPermissionIfNeeded()
                }
            )
            if (state.alarmEnabled) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "闹钟时间",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "点击时间修改（24 小时制）",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable {
                            TimePickerDialog(
                                context,
                                { _, hour, minute -> vm.setAlarmTime(hour, minute) },
                                state.alarmHour,
                                state.alarmMinute,
                                true
                            ).show()
                        }
                    ) {
                        Text(
                            String.format(Locale.CHINA, "%02d:%02d", state.alarmHour, state.alarmMinute),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "重复",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        WeatherAlarmScheduler.REPEAT_DAILY to "每天",
                        WeatherAlarmScheduler.REPEAT_WEEKDAYS to "工作日",
                        WeatherAlarmScheduler.REPEAT_WEEKEND to "周末"
                    ).forEach { (id, label) ->
                        ChoiceChip(
                            text = label,
                            selected = state.alarmRepeat == id,
                            onClick = { vm.setAlarmRepeat(id) }
                        )
                    }
                }
                if (!canExactAlarm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "尚未授予「闹钟和提醒」权限：系统可能延迟几分钟触发，且深度休眠时可能不稳定。",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            try {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                )
                            } catch (_: Exception) {
                                com.qingyu.weather.i18n.localizedToast(context, "无法打开权限页面，请到系统设置手动授权", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("去授予精确闹钟权限") }
                    HintText("未授权时会自动退化为近似触发；授权后返回本页会自动重新调度。")
                } else {
                    HintText("Android 12+ 已具备精确闹钟权限；播报使用闹钟音量与独立通知渠道。")
                }
            }
        }
    }

    Spacer(Modifier.height(18.dp))
    SectionLabel("地震速报（信息参考）")
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            ReminderSwitchRow(
                title = "开启地震速报",
                subtitle = "默认关闭；每 15 分钟检查 USGS 公开目录，不是官方地震预警，不提供提前倒计时",
                checked = state.earthquakeEnabled,
                onCheckedChange = { checked ->
                    vm.setEarthquakeEnabled(checked)
                    if (checked) requestNotificationPermissionIfNeeded()
                }
            )
            if (state.earthquakeEnabled) {
                Spacer(Modifier.height(8.dp))
                StepperRow(
                    label = "最低震级",
                    valueText = String.format(Locale.CHINA, "M%.1f", state.earthquakeMinMag),
                    canMinus = state.earthquakeMinMag > 4.0f,
                    canPlus = state.earthquakeMinMag < 7.0f,
                    onMinus = { vm.setEarthquakeMinMagnitude(state.earthquakeMinMag - 0.5f) },
                    onPlus = { vm.setEarthquakeMinMagnitude(state.earthquakeMinMag + 0.5f) }
                )
                StepperRow(
                    label = "最大距离",
                    valueText = "${state.earthquakeMaxDistanceKm} km",
                    canMinus = state.earthquakeMaxDistanceKm > 100,
                    canPlus = state.earthquakeMaxDistanceKm < 1000,
                    onMinus = { vm.setEarthquakeMaxDistanceKm(state.earthquakeMaxDistanceKm - 100) },
                    onPlus = { vm.setEarthquakeMaxDistanceKm(state.earthquakeMaxDistanceKm + 100) }
                )
                HintText("仅对当前城市生效，按城市坐标计算震中距离，同一事件不重复提醒。数据来自美国地质调查局 USGS 公开 GeoJSON，国内小震可能漏报；信息仅供参考，请以中国地震台网等官方发布为准。")
            } else {
                HintText("开启后可调整最低震级（4.0–7.0，步进 0.5）与最大距离（100–1000 km）；默认 5.0 级 / 500 km。")
            }
        }
    }
}

@Composable
private fun ReminderSwitchRow(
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
private fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun StepperRow(
    label: String,
    valueText: String,
    canMinus: Boolean,
    canPlus: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            fontSize = 13.5.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onMinus, enabled = canMinus) {
            Text("−", fontSize = 18.sp)
        }
        Text(
            valueText,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(104.dp)
        )
        TextButton(onClick = onPlus, enabled = canPlus) {
            Text("+", fontSize = 18.sp)
        }
    }
}

@Composable
private fun HintText(text: String) {
    Text(
        text,
        fontSize = 11.5.sp,
        lineHeight = 17.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp)
    )
}

@Composable
private fun SoftDivider() {
    Spacer(Modifier.height(12.dp))
    Surface(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
    ) {}
    Spacer(Modifier.height(12.dp))
}