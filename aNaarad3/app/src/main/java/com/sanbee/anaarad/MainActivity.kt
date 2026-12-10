/*
 * Copyright (C) 2026 Sanjay Bhatnagar
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should obtain a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package com.sanbee.anaarad

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import com.sanbee.anaarad.control.ControlViewModel
import com.sanbee.anaarad.sensors.SensorsViewModel
import com.sanbee.anaarad.settings.SettingsViewModel
import com.sanbee.anaarad.ui.MainScreen
import com.sanbee.anaarad.ui.MainViewModel

class MainActivity : ComponentActivity() {
    companion object {
        var activeInstance: MainActivity? = null
    }

    override fun onStart() {
        super.onStart()
        Log.d("MainActivity", "onStart() -> startEngine()")
        (application as NaaradApp).socketRepository.startEngine()
    }

    override fun onStop() {
        super.onStop()
        Log.d("MainActivity", "onStop() -> stopEngine()")
        (application as NaaradApp).socketRepository.stopEngine()
    }

    fun applyAppTheme() {
        val prefs = getSharedPreferences("nSettings", MODE_PRIVATE)
        val themeMode = prefs.getInt("themeMode", 0)
        val isNightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val isDark = when (themeMode) {
            1 -> false
            2 -> true
            else -> isNightMode
        }

        val bgColor = if (isDark) Color.parseColor("#0F172A") else Color.parseColor("#F8FAFC")

        window?.statusBarColor = bgColor
        window?.navigationBarColor = bgColor
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
    }

    override fun onResume() {
        super.onResume()
        applyAppTheme()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        activeInstance = this
        super.onCreate(savedInstanceState)

        val app = application as NaaradApp

        val mainViewModel = ViewModelProvider(this, app.viewModelFactory)[MainViewModel::class.java]
        val controlViewModel = ViewModelProvider(this, app.viewModelFactory)[ControlViewModel::class.java]
        val sensorsViewModel = ViewModelProvider(this, app.viewModelFactory)[SensorsViewModel::class.java]
        val settingsViewModel = ViewModelProvider(this, app.viewModelFactory)[SettingsViewModel::class.java]

        applyAppTheme()

        setContent {
            MainScreen(
                mainViewModel = mainViewModel,
                controlViewModel = controlViewModel,
                sensorsViewModel = sensorsViewModel,
                settingsViewModel = settingsViewModel
            )
        }
    }
}
