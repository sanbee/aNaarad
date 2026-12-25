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

package naarad.client.tabhost.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import naarad.client.tabhost.NaaradUtils

class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("nSettings", Context.MODE_PRIVATE)

    private val _serverNameFlow = MutableStateFlow(prefs.getString("serverName", NaaradUtils.DEFAULT_SERVER) ?: NaaradUtils.DEFAULT_SERVER)
    val serverNameFlow: StateFlow<String> = _serverNameFlow.asStateFlow()

    private val _serverPortFlow = MutableStateFlow(prefs.getInt("serverPort", NaaradUtils.DEFAULT_PORT))
    val serverPortFlow: StateFlow<Int> = _serverPortFlow.asStateFlow()

    private val _pingTimeoutFlow = MutableStateFlow(prefs.getString("pingTimeout", NaaradUtils.DEFAULT_PINGTIMEOUT) ?: NaaradUtils.DEFAULT_PINGTIMEOUT)
    val pingTimeoutFlow: StateFlow<String> = _pingTimeoutFlow.asStateFlow()

    private val _plotTimerangeFlow = MutableStateFlow(prefs.getString("plotTimerange", NaaradUtils.DEFAULT_PLOTTIMERANGE) ?: NaaradUtils.DEFAULT_PLOTTIMERANGE)
    val plotTimerangeFlow: StateFlow<String> = _plotTimerangeFlow.asStateFlow()

    private val _reSyncTimescaleFlow = MutableStateFlow(prefs.getString("reSyncTimescale", NaaradUtils.DEFAULT_RESYNCTIMESCALE) ?: NaaradUtils.DEFAULT_RESYNCTIMESCALE)
    val reSyncTimescaleFlow: StateFlow<String> = _reSyncTimescaleFlow.asStateFlow()

    private val _offlineThresholdFlow = MutableStateFlow(prefs.getString("offlineThreshold", NaaradUtils.DEFAULT_OFFLINETHRESHOLD) ?: NaaradUtils.DEFAULT_OFFLINETHRESHOLD)
    val offlineThresholdFlow: StateFlow<String> = _offlineThresholdFlow.asStateFlow()

    private val _wakeupGracePeriodFlow = MutableStateFlow(prefs.getString("wakeupGracePeriod", NaaradUtils.DEFAULT_WAKEUPGRACEPERIOD) ?: NaaradUtils.DEFAULT_WAKEUPGRACEPERIOD)
    val wakeupGracePeriodFlow: StateFlow<String> = _wakeupGracePeriodFlow.asStateFlow()

    private val _wifiControlFlow = MutableStateFlow(prefs.getInt("wifiControl", 0) == 1)
    val wifiControlFlow: StateFlow<Boolean> = _wifiControlFlow.asStateFlow()

    private val _wakeControlFlow = MutableStateFlow(prefs.getInt("wakeControl", 0) == 1)
    val wakeControlFlow: StateFlow<Boolean> = _wakeControlFlow.asStateFlow()

    private val _themeModeFlow = MutableStateFlow(prefs.getInt("themeMode", 0))
    val themeModeFlow: StateFlow<Int> = _themeModeFlow.asStateFlow()

    private val _dynamicColorFlow = MutableStateFlow(prefs.getBoolean("dynamicColorEnabled", true))
    val dynamicColorFlow: StateFlow<Boolean> = _dynamicColorFlow.asStateFlow()

    private val _orientationModeFlow = MutableStateFlow(prefs.getInt("orientationMode", 0))
    val orientationModeFlow: StateFlow<Int> = _orientationModeFlow.asStateFlow()

    fun updateServerName(value: String) {
        val trimmed = value.trim()
        if (trimmed.isNotEmpty()) {
            prefs.edit().putString("serverName", trimmed).apply()
            NaaradUtils.serverName = trimmed
            _serverNameFlow.value = trimmed
        }
    }

    fun updateServerPort(port: Int) {
        if (port > 0) {
            prefs.edit().putInt("serverPort", port).apply()
            NaaradUtils.serverPort = port
            _serverPortFlow.value = port
        }
    }

    fun updatePingTimeout(value: String) {
        val sec = NaaradUtils.parseHmsToSeconds(value)
        if (sec > 0.0) {
            prefs.edit().putString("pingTimeout", value).apply()
            NaaradUtils.currentPingTimeoutStr = value
            _pingTimeoutFlow.value = value
        }
    }

    fun updatePlotTimerange(value: String) {
        val sec = NaaradUtils.parseHmsToSeconds(value)
        if (sec > 0.0) {
            prefs.edit().putString("plotTimerange", value).apply()
            NaaradUtils.currentPlotTimerangeStr = value
            _plotTimerangeFlow.value = value
        }
    }

    fun updateReSyncTimescale(value: String) {
        val sec = NaaradUtils.parseHmsToSeconds(value)
        if (sec > 0.0) {
            prefs.edit().putString("reSyncTimescale", value).apply()
            NaaradUtils.currentPlotReSyncTimescaleStr = value
            _reSyncTimescaleFlow.value = value
        }
    }

    fun updateOfflineThreshold(value: String) {
        val sec = NaaradUtils.parseHmsToSeconds(value)
        if (sec > 0.0) {
            prefs.edit().putString("offlineThreshold", value).apply()
            NaaradUtils.currentOfflineThresholdStr = value
            _offlineThresholdFlow.value = value
        }
    }

    fun updateWakeupGracePeriod(value: String) {
        val sec = NaaradUtils.parseHmsToSeconds(value)
        if (sec > 0.0) {
            prefs.edit().putString("wakeupGracePeriod", value).apply()
            NaaradUtils.currentWakeupGracePeriodStr = value
            _wakeupGracePeriodFlow.value = value
        }
    }

    fun updateWifiControl(enabled: Boolean) {
        val value = if (enabled) 1 else 0
        prefs.edit().putInt("wifiControl", value).apply()
        _wifiControlFlow.value = enabled
    }

    fun updateWakeControl(enabled: Boolean) {
        val value = if (enabled) 1 else 0
        prefs.edit().putInt("wakeControl", value).apply()
        _wakeControlFlow.value = enabled
    }

    fun updateThemeMode(mode: Int) {
        prefs.edit().putInt("themeMode", mode).apply()
        _themeModeFlow.value = mode
        naarad.client.tabhost.MainActivity.activeInstance?.runOnUiThread {
            naarad.client.tabhost.MainActivity.activeInstance?.applyAppTheme()
        }
    }

    fun updateDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean("dynamicColorEnabled", enabled).apply()
        _dynamicColorFlow.value = enabled
    }

    fun updateOrientationMode(mode: Int) {
        prefs.edit().putInt("orientationMode", mode).apply()
        _orientationModeFlow.value = mode
    }

    fun getPreference(key: String, defaultValue: String): String =
        prefs.getString(key, defaultValue) ?: defaultValue

    fun getPreference(key: String, defaultValue: Int): Int =
        prefs.getInt(key, defaultValue)

    fun setPreference(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    fun setPreference(key: String, value: Int) {
        prefs.edit().putInt(key, value).apply()
    }
}
