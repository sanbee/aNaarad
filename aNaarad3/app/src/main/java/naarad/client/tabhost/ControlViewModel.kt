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

package naarad.client.tabhost

import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import naarad.client.tabhost.data.NaaradSocketRepository
import naarad.client.tabhost.data.SettingsRepository
import org.json.JSONObject
import java.io.PrintWriter

data class ControlUiState(
    val lampStates: List<Boolean> = listOf(false, false, false),
    val bulbPositions: List<Offset> = listOf(
        Offset(395f, 105f),
        Offset(330f, 140f),
        Offset(165f, 50f)
    ),
    val bubblePositions: List<Offset> = listOf(
        Offset(285f, 120f),
        Offset(275f, 35f)
    ),
    val sensorValues: Map<Int, Pair<Float, String>> = emptyMap(),
    val nodeOnlineStates: Map<Int, Boolean> = NaaradUtils.defaultNodeOnlineMap,
    val themeMode: Int = 0,
    val dynamicColor: Boolean = true,
    val errorMessage: String? = null
)

class ControlViewModel(
    private val settingsRepository: SettingsRepository,
    private val socketRepository: NaaradSocketRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ControlUiState())
    val uiState: StateFlow<ControlUiState> = _uiState.asStateFlow()

    var lastJsonData: String? = null

    init {
        loadSavedPositions()
        viewModelScope.launch {
            socketRepository.latestTelemetryFlow.collect { jsonStr ->
                setSensorValues(jsonStr)
            }
        }
        viewModelScope.launch {
            socketRepository.historyDataFlow.collect { historyList ->
                for (jsonStr in historyList) {
                    setSensorValues(jsonStr)
                }
            }
        }
        viewModelScope.launch {
            socketRepository.nodeOnlineStateFlow.collect { onlineMap ->
                _uiState.update { it.copy(nodeOnlineStates = onlineMap) }
            }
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

    fun loadSavedPositions() {
        val defaultBulbs = listOf(
            Offset(395f, 105f),
            Offset(330f, 140f),
            Offset(165f, 50f)
        )
        val loadedBulbs = (0 until 3).map { i ->
            val def = defaultBulbs[i]
            val x = settingsRepository.getPreference("bulbX$i", def.x.toInt())
            val y = settingsRepository.getPreference("bulbY$i", def.y.toInt())
            Offset(x.toFloat(), y.toFloat())
        }

        val defaultBubbles = listOf(
            Offset(285f, 120f),
            Offset(275f, 35f)
        )
        val loadedBubbles = (0 until 2).map { i ->
            val def = defaultBubbles[i]
            val x = settingsRepository.getPreference("bubbleX$i", def.x.toInt())
            val y = settingsRepository.getPreference("bubbleY$i", def.y.toInt())
            Offset(x.toFloat(), y.toFloat())
        }

        val initialTheme = settingsRepository.themeModeFlow.value
        val initialDynamic = settingsRepository.dynamicColorFlow.value

        _uiState.update {
            it.copy(
                bulbPositions = loadedBulbs,
                bubblePositions = loadedBubbles,
                themeMode = initialTheme,
                dynamicColor = initialDynamic
            )
        }
    }

    fun setSensorValues(jsonStr: String) {
        lastJsonData = jsonStr
        try {
            NaaradUtils.getJSONStr(jsonStr)?.let { cleanJson ->
                val json = JSONObject(cleanJson)
                val temp = json.getDouble("degc").toFloat()
                val nodeId = json.getInt("node_id")
                val unit = settingsRepository.getPreference("bubbleUnit$nodeId", "C")
                _uiState.update { current ->
                    val newMap = current.sensorValues.toMutableMap()
                    newMap[nodeId] = Pair(temp, unit)
                    current.copy(sensorValues = newMap)
                }
            }
        } catch (e: Exception) {
            Log.d("ControlViewModel", "setSensorValues error: " + e.message)
        }
    }

    fun toggleLamp(index: Int) {
        if (index !in 0 until 3) return
        val currentStates = _uiState.value.lampStates.toMutableList()
        val newOn = !currentStates[index]
        currentStates[index] = newOn

        _uiState.update { it.copy(lampStates = currentStates) }

        val cmd = "tell $index ${if (newOn) "1" else "0"}"
        sendMessageAsync(cmd)
    }

    fun toggleBubbleUnit(nodeId: Int) {
        val currentPair = _uiState.value.sensorValues[nodeId] ?: Pair(20.0f, "C")
        val newUnit = if (currentPair.second == "C") "F" else "C"

        settingsRepository.setPreference("bubbleUnit$nodeId", newUnit)

        _uiState.update { current ->
            val newMap = current.sensorValues.toMutableMap()
            newMap[nodeId] = Pair(currentPair.first, newUnit)
            current.copy(sensorValues = newMap)
        }
    }

    fun updateBulbPosition(index: Int, newPos: Offset) {
        if (index !in 0 until 3) return
        val currentBulbs = _uiState.value.bulbPositions.toMutableList()
        currentBulbs[index] = newPos
        _uiState.update { it.copy(bulbPositions = currentBulbs) }

        settingsRepository.setPreference("bulbX$index", newPos.x.toInt())
        settingsRepository.setPreference("bulbY$index", newPos.y.toInt())
    }

    fun updateBubblePosition(index: Int, newPos: Offset) {
        if (index !in 0 until 2) return
        val currentBubbles = _uiState.value.bubblePositions.toMutableList()
        currentBubbles[index] = newPos
        _uiState.update { it.copy(bubblePositions = currentBubbles) }

        settingsRepository.setPreference("bubbleX$index", newPos.x.toInt())
        settingsRepository.setPreference("bubbleY$index", newPos.y.toInt())
    }

    private fun sendMessageAsync(cmd: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = sendCommand(cmd)
            if (result != "All well") {
                _uiState.update { it.copy(errorMessage = result) }
            }
        }
    }

    private fun sendCommand(cmd: String): String? {
        try {
            if (cmd.isEmpty()) return null

            val host = NaaradUtils.serverName
            val port = NaaradUtils.serverPort

            val soc = NaaradUtils.naaradSocket(host, port) ?: return "Error connecting to $host:$port"
            val pw = PrintWriter(soc.getOutputStream(), true)

            NaaradUtils.naaradWriter(pw, "open")
            Thread.sleep(500)

            NaaradUtils.naaradWriter(pw, cmd)
            Thread.sleep(500)

            NaaradUtils.naaradWriter(pw, "done")

            pw.close()
            soc.close()
        } catch (e: Exception) {
            return "Error connecting to ${NaaradUtils.serverName}:${NaaradUtils.serverPort}\nCheck settings"
        }
        return "All well"
    }
}
