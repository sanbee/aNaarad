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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import naarad.client.tabhost.data.NaaradSocketRepository
import naarad.client.tabhost.data.SettingsRepository

data class PlotUiState(
    val plotUnit: String = "C",
    val themeMode: Int = 0,
    val dynamicColor: Boolean = true
)

class PlotViewModel(
    private val settingsRepository: SettingsRepository,
    private val socketRepository: NaaradSocketRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlotUiState())
    val uiState: StateFlow<PlotUiState> = _uiState.asStateFlow()

    init {
        val initialUnit = settingsRepository.getPreference("plotUnit", "C")
        val initialTheme = settingsRepository.themeModeFlow.value
        val initialDynamic = settingsRepository.dynamicColorFlow.value

        _uiState.update {
            it.copy(
                plotUnit = initialUnit,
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
    }

    var getLastPlotTimeMs: ((Int) -> Long)? = null
        set(value) {
            field = value
            socketRepository.getLastPlotTimeMs = value
        }

    val latestTelemetryFlow = socketRepository.latestTelemetryFlow
    val historyDataFlow = socketRepository.historyDataFlow

    fun togglePlotUnit(): String {
        val newUnit = if (_uiState.value.plotUnit == "C") "F" else "C"
        settingsRepository.setPreference("plotUnit", newUnit)
        _uiState.update { it.copy(plotUnit = newUnit) }
        return newUnit
    }

    fun abortSleeper() {
        socketRepository.abortSleeper()
    }

    fun onScreenWake() {
        socketRepository.onScreenWake()
    }

    fun startEngine() {
        socketRepository.startEngine()
    }

    fun finish() {
        socketRepository.stopEngine()
    }

    fun stopEngine() {
        socketRepository.stopEngine()
    }
}
