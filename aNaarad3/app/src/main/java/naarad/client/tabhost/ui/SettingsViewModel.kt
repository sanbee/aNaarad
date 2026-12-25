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

package naarad.client.tabhost.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import naarad.client.tabhost.data.SettingsRepository

data class SettingsUiState(
    val serverName: String = "",
    val serverPort: String = "",
    val pingTimeout: String = "",
    val plotTimerange: String = "",
    val reSyncTimescale: String = "",
    val offlineThreshold: String = "",
    val wakeupGracePeriod: String = "",
    val wifiControl: Boolean = false,
    val wakeControl: Boolean = false,
    val themeMode: Int = 0,
    val dynamicColor: Boolean = true,
    val orientationMode: Int = 0
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private data class NetworkSettings(
        val name: String,
        val port: Int,
        val ping: String,
        val range: String,
        val resync: String,
        val offline: String,
        val grace: String
    )

    private data class PreferenceSettings(
        val wifi: Boolean,
        val wake: Boolean,
        val theme: Int,
        val dynamic: Boolean,
        val orientation: Int
    )

    val uiState: StateFlow<SettingsUiState> = combine(
        combine(
            settingsRepository.serverNameFlow,
            settingsRepository.serverPortFlow,
            settingsRepository.pingTimeoutFlow,
            settingsRepository.plotTimerangeFlow,
            settingsRepository.reSyncTimescaleFlow,
            settingsRepository.offlineThresholdFlow,
            settingsRepository.wakeupGracePeriodFlow
        ) { values ->
            NetworkSettings(
                values[0] as String,
                values[1] as Int,
                values[2] as String,
                values[3] as String,
                values[4] as String,
                values[5] as String,
                values[6] as String
            )
        },
        combine(
            settingsRepository.wifiControlFlow,
            settingsRepository.wakeControlFlow,
            settingsRepository.themeModeFlow,
            settingsRepository.dynamicColorFlow,
            settingsRepository.orientationModeFlow
        ) { wifi, wake, theme, dynamic, orientation ->
            PreferenceSettings(wifi, wake, theme, dynamic, orientation)
        }
    ) { net, pref ->
        SettingsUiState(
            serverName = net.name,
            serverPort = net.port.toString(),
            pingTimeout = net.ping,
            plotTimerange = net.range,
            reSyncTimescale = net.resync,
            offlineThreshold = net.offline,
            wakeupGracePeriod = net.grace,
            wifiControl = pref.wifi,
            wakeControl = pref.wake,
            themeMode = pref.theme,
            dynamicColor = pref.dynamic,
            orientationMode = pref.orientation
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    fun updateServerName(name: String) = settingsRepository.updateServerName(name)
    fun updateServerPort(portStr: String) {
        val port = portStr.trim().toIntOrNull() ?: return
        settingsRepository.updateServerPort(port)
    }
    fun updatePingTimeout(value: String) = settingsRepository.updatePingTimeout(value)
    fun updatePlotTimerange(value: String) = settingsRepository.updatePlotTimerange(value)
    fun updateReSyncTimescale(value: String) = settingsRepository.updateReSyncTimescale(value)
    fun updateOfflineThreshold(value: String) = settingsRepository.updateOfflineThreshold(value)
    fun updateWakeupGracePeriod(value: String) = settingsRepository.updateWakeupGracePeriod(value)
    fun updateWifiControl(enabled: Boolean) = settingsRepository.updateWifiControl(enabled)
    fun updateWakeControl(enabled: Boolean) = settingsRepository.updateWakeControl(enabled)
    fun updateThemeMode(mode: Int) = settingsRepository.updateThemeMode(mode)
    fun updateDynamicColor(enabled: Boolean) = settingsRepository.updateDynamicColor(enabled)
    fun updateOrientationMode(mode: Int) = settingsRepository.updateOrientationMode(mode)

    fun saveSettings(
        name: String,
        portStr: String,
        pingTO: String,
        plotRange: String,
        reSyncScale: String,
        wifiOn: Boolean,
        wakeOn: Boolean
    ) {
        updateServerName(name)
        updateServerPort(portStr)
        updatePingTimeout(pingTO)
        updatePlotTimerange(plotRange)
        updateReSyncTimescale(reSyncScale)
        updateWifiControl(wifiOn)
        updateWakeControl(wakeOn)
    }
}
