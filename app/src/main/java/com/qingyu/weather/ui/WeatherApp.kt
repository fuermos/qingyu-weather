package com.qingyu.weather.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingyu.weather.i18n.LocalAppLanguage
import com.qingyu.weather.notify.NotificationHelper
import com.qingyu.weather.ui.theme.SkinBackdrop
import kotlinx.coroutines.flow.collect

enum class AppScreen { Home, Cities, Settings, Widgets }

@Composable
fun WeatherApp(vm: WeatherViewModel) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf(AppScreen.Home) }
    var widgetsReturn by remember { mutableStateOf(AppScreen.Home) }

    val onboarding = state.cities.isEmpty() || state.activeCity == null
    val isHome = !onboarding && screen == AppScreen.Home
    val context = LocalContext.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.onNotificationPermissionGranted()
    }
    LaunchedEffect(onboarding, state.activeCity?.id) {
        if (!onboarding &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            NotificationHelper.shouldAskPermission(context)
        ) {
            NotificationHelper.markPermissionAsked(context)
            try {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(Unit) {
        // 从桌面组件进入 App（携带城市）时，无论当前停留在哪个子页面都回到首页对应城市。
        vm.openHomeEvents.collect {
            widgetsReturn = AppScreen.Home
            screen = AppScreen.Home
        }
    }

    BackHandler(enabled = !onboarding && screen != AppScreen.Home) {
        screen = if (screen == AppScreen.Widgets) widgetsReturn else AppScreen.Home
    }

    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val view = LocalView.current
    SideEffect {
        val activity = view.context.findActivity() ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(activity.window, view)
        controller.isAppearanceLightStatusBars = !isHome && !darkTheme
        controller.isAppearanceLightNavigationBars = !darkTheme
    }

    CompositionLocalProvider(LocalAppLanguage provides state.language) {
        SkinBackdrop {
            when {
                onboarding -> CitiesScreen(
                state = state,
                vm = vm,
                onboarding = true,
                onBack = null,
                onCityChosen = { screen = AppScreen.Home }
            )
            screen == AppScreen.Home -> HomeScreen(
                state = state,
                vm = vm,
                onOpenCities = { screen = AppScreen.Cities },
                onOpenSettings = { screen = AppScreen.Settings },
                onOpenWidgets = {
                    widgetsReturn = AppScreen.Home
                    screen = AppScreen.Widgets
                }
            )
            screen == AppScreen.Cities -> CitiesScreen(
                state = state,
                vm = vm,
                onboarding = false,
                onBack = { screen = AppScreen.Home },
                onCityChosen = { screen = AppScreen.Home }
            )
            screen == AppScreen.Settings -> SettingsScreen(
                state = state,
                vm = vm,
                onBack = { screen = AppScreen.Home },
                onOpenWidgets = {
                    widgetsReturn = AppScreen.Settings
                    screen = AppScreen.Widgets
                }
            )
            else -> WidgetsScreen(
                onBack = { screen = widgetsReturn },
                widgetFontSizeId = state.widgetFontSize,
                onWidgetFontSizeChange = vm::setWidgetFontSize,
                widgetOpacityId = state.widgetOpacity,
                onWidgetOpacityChange = vm::setWidgetOpacity
            )
            }
        }
    }
}

fun Context.findActivity(): Activity? {
    var ctx: Context = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}