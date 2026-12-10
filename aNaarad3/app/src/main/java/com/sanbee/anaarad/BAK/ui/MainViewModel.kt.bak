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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import naarad.client.tabhost.data.NaaradSocketRepository
import naarad.client.tabhost.data.SettingsRepository

data class MainUiState(
    val selectedTabIndex: Int = 0,
    val isSensorsBlinking: Boolean = false,
    val isSwipeEnabled: Boolean = true,
    val themeMode: Int = 0,
    val dynamicColor: Boolean = true
)

class MainViewModel(
    private val settingsRepository: SettingsRepository,
    private val socketRepository: NaaradSocketRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        val initialTheme = settingsRepository.themeModeFlow.value
        val initialDynamic = settingsRepository.dynamicColorFlow.value

        _uiState.update {
            it.copy(
                themeMode = initialTheme,
                dynamicColor = initialDynamic
            )
        }

        viewModelScope.launch {
            settingsRepository.themeModeFlow.collect { mode ->
                _uiState.update { it.copy(themeMode = mode) }
            }
        }

        viewModelScope.launch {
            settingsRepository.dynamicColorFlow.collect { enabled ->
                _uiState.update { it.copy(dynamicColor = enabled) }
            }
        }

        viewModelScope.launch {
            socketRepository.latestTelemetryFlow.collect {
                triggerSensorsBlink()
            }
        }
    }

    private fun triggerSensorsBlink() {
        if (_uiState.value.isSensorsBlinking) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSensorsBlinking = true) }
            delay(300L)
            _uiState.update { it.copy(isSensorsBlinking = false) }
        }
    }

    fun selectTab(index: Int) {
        if (index in 0..2) {
            _uiState.update { it.copy(selectedTabIndex = index) }
        }
    }

    fun setSwipeEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isSwipeEnabled = enabled) }
    }

    fun startEngine() {
        socketRepository.startEngine()
    }

    fun stopEngine() {
        socketRepository.stopEngine()
    }
}
