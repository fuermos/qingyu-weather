package com.qingyu.weather

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingyu.weather.ui.WeatherApp
import com.qingyu.weather.ui.WeatherViewModel
import com.qingyu.weather.ui.theme.QingyuTheme

class MainActivity : ComponentActivity() {
    private val vm: WeatherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            val state by vm.uiState.collectAsStateWithLifecycle()
            QingyuTheme(
                themeMode = state.themeMode,
                appFontSizeId = state.appFontSize
            ) {
                WeatherApp(vm)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.onAppResume()
    }

    private fun handleIntent(intent: Intent?) {
        val cityId = intent?.getStringExtra(EXTRA_CITY_ID) ?: return
        if (cityId.isNotBlank()) {
            vm.selectCityByIdIfExists(cityId)
        }
    }

    companion object {
        const val EXTRA_CITY_ID = "extra_city_id"
    }
}