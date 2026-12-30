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

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.lineSeries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import naarad.client.tabhost.NaaradUtils
import naarad.client.tabhost.data.NaaradSocketRepository
import naarad.client.tabhost.data.SettingsRepository
import org.json.JSONObject
import java.util.Collections

data class TelemetryDataPoint(val x: Double, val y: Double)

private val MIN_TEMP_DELTA = doubleArrayOf(0.3,0.1)

data class PlotUiState(
    val plotUnit: String = "C",
    /** Active plot timerange setting (e.g., "2d", "1d") observed by SensorsScreen for reactive zoom resets. */
    val plotTimerange: String = NaaradUtils.DEFAULT_PLOTTIMERANGE,
    val nodeOnlineStates: Map<Int, Boolean> = NaaradUtils.defaultNodeOnlineMap,
    val themeMode: Int = 0,
    val dynamicColor: Boolean = true
)

class PlotViewModel(
    private val settingsRepository: SettingsRepository,
    private val socketRepository: NaaradSocketRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlotUiState())
    val uiState: StateFlow<PlotUiState> = _uiState.asStateFlow()

    val modelProducer = CartesianChartModelProducer()
    val baseTimestamp = System.currentTimeMillis().toDouble()

    val nodeSeriesData = arrayOf(
        Collections.synchronizedList(ArrayList<TelemetryDataPoint>()),
        Collections.synchronizedList(ArrayList<TelemetryDataPoint>())
    )

    private val lastRetainedBySeries = arrayOfNulls<TelemetryDataPoint>(2)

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

        socketRepository.getLastPlotTimeMs = { nodeId ->
            val seriesIndex = NaaradUtils.nodeID2NdxMap[nodeId]
            if (seriesIndex != null && seriesIndex in nodeSeriesData.indices) {
                val series = nodeSeriesData[seriesIndex]
                synchronized(series) {
                    series.lastOrNull()?.let { lastPoint ->
                        (lastPoint.x + baseTimestamp).toLong()
                    } ?: 0L
                }
            } else {
                0L
            }
        }

        socketRepository.getFirstPlotTimeMs = { nodeId ->
            val seriesIndex = NaaradUtils.nodeID2NdxMap[nodeId]
            if (seriesIndex != null && seriesIndex in nodeSeriesData.indices) {
                val series = nodeSeriesData[seriesIndex]
                synchronized(series) {
                    series.firstOrNull()?.let { firstPoint ->
                        (firstPoint.x + baseTimestamp).toLong()
                    } ?: 0L
                }
            } else {
                0L
            }
        }

        viewModelScope.launch {
            settingsRepository.themeModeFlow.collect { mode ->
                _uiState.update { it.copy(themeMode = mode) }
            }
        }
        viewModelScope.launch {
            socketRepository.nodeOnlineStateFlow.collect { onlineMap ->
                _uiState.update { it.copy(nodeOnlineStates = onlineMap) }
            }
        }
        viewModelScope.launch {
            settingsRepository.dynamicColorFlow.collect { enabled ->
                _uiState.update { it.copy(dynamicColor = enabled) }
            }
        }
        // Updates plotTimerange in PlotUiState to trigger reactive UI zoom resets in SensorsScreen,
        // and immediately prunes in-memory series data down to the new plotTimerange setting.
        viewModelScope.launch {
            settingsRepository.plotTimerangeFlow.collect { range ->
                _uiState.update { it.copy(plotTimerange = range) }
                pruneAllSeries()
            }
        }

        viewModelScope.launch {
            socketRepository.latestTelemetryFlow.collect { message ->
                publishJSON(message)
            }
        }

        viewModelScope.launch {
            socketRepository.historyDataFlow.collect { jsonList ->
                if (jsonList.isNotEmpty()) {
                    publishJSON(ArrayList(jsonList), startIndex = 0)
                }
            }
        }

        viewModelScope.launch {
            socketRepository.oldHistoryDataFlow.collect { jsonList ->
                if (jsonList.isNotEmpty()) {
                    publishOldHistoryJSON(jsonList)
                }
            }
        }
    }

    private fun parseReading(json: JSONObject): Triple<Double, Double, Int>? {
        var timestamp = json.optDouble("time", -1.0)
        if (timestamp < 0) return null
        if (timestamp > 0 && timestamp < 10_000_000_000.0) {
            timestamp *= 1000.0
        }

        val nodeId = json.optInt("node_id", -1)
        if (nodeId < 0) return null

        val temp = json.optDouble("degc", Double.NaN)
        if (temp.isNaN()) return null

        return Triple(timestamp, temp, nodeId)
    }

    private fun processJsonMessage(
        message: String,
        retainedTracker: Array<TelemetryDataPoint?>
    ): Pair<Int, TelemetryDataPoint>? {
        val jsonStr = NaaradUtils.getJSONStr(message) ?: return null
        return try {
            val json = JSONObject(jsonStr)
            val (timestamp, temp, nodeid) = parseReading(json) ?: return null
            val map = NaaradUtils.nodeID2NdxMap
            val sIndex = map[nodeid] ?: return null
            if (sIndex !in nodeSeriesData.indices) return null

            val resyncIntervalMs = NaaradUtils.livePlotReSyncTimescale * 1000.0
            val prev = retainedTracker[sIndex]
            val tempChanged = (prev == null || kotlin.math.abs(temp - prev.y) >= MIN_TEMP_DELTA[sIndex])
            val resyncExpired = (prev != null && kotlin.math.abs(timestamp - prev.x) >= resyncIntervalMs)

            if (tempChanged || resyncExpired) {
                retainedTracker[sIndex] = TelemetryDataPoint(timestamp, temp)
                val relativeX = timestamp - baseTimestamp
                val roundedRelativeX = kotlin.math.round(relativeX)
                Pair(sIndex, TelemetryDataPoint(roundedRelativeX, temp))
            } else {
                null
            }
        } catch (e: Exception) {
            Log.d("PlotViewModel", "Error parsing JSON: ${e.message}")
            null
        }
    }

    fun publishJSON(jsonList: List<String>, startIndex: Int = 0) {
        var updated = false

        for (i in startIndex until jsonList.size) {
            val result = processJsonMessage(jsonList[i], lastRetainedBySeries) ?: continue
            val (sIndex, point) = result
            synchronized(nodeSeriesData[sIndex]) {
                nodeSeriesData[sIndex].add(point)
            }
            updated = true
        }

        if (updated) {
            pruneAllSeries()
        }
    }

    fun pruneAllSeries() {
        val timerangeMs = NaaradUtils.livePlotTimerange * 1000.0
        var latestX = Double.NEGATIVE_INFINITY
        for (series in nodeSeriesData) {
            synchronized(series) {
                if (series.isNotEmpty() && series.last().x > latestX) {
                    latestX = series.last().x
                }
            }
        }
        if (latestX > Double.NEGATIVE_INFINITY) {
            val minX = latestX - timerangeMs
            for (series in nodeSeriesData) {
                pruneOldData(series, minX)
            }
            updateVicoChart()
        }
    }

    fun publishJSON(message: String) {
        publishJSON(listOf(message), 0)
    }

    fun publishOldHistoryJSON(jsonList: List<String>) {
        val oldRetainedTracker = arrayOfNulls<TelemetryDataPoint>(2)
        val hCount = IntArray(nodeSeriesData.size)

        // Process from newest-older packet down to oldest, prepending directly to index 0
        for (i in jsonList.indices.reversed()) {
            val result = processJsonMessage(jsonList[i], oldRetainedTracker) ?: continue
            val (sIndex, point) = result
            synchronized(nodeSeriesData[sIndex]) {
                nodeSeriesData[sIndex].add(0, point)
                hCount[sIndex]++
            }
        }

        if (hCount.any { it > 0 }) {
            for (i in nodeSeriesData.indices) {
                if (hCount[i] > 0) {
                    val series = nodeSeriesData[i]
                    synchronized(series) {
                        val spanTimeMs = if (series.isNotEmpty()) (series.last().x - series.first().x) else 0.0
                        Log.d("attachedOldData", "Attached ${hCount[i]} points, "
                            + NaaradUtils.parseMillisToTime(NaaradUtils.livePlotTimerange.toLong() * 1000)
                            + " currentPoints=${series.size},"
                            + " spanTime=" + NaaradUtils.parseMillisToTime(spanTimeMs.toLong()))
                    }
                }
            }
            pruneAllSeries()
        }
    }

    private fun pruneOldData(seriesList: MutableList<TelemetryDataPoint>,
			     minX: Double) {
        synchronized(seriesList) {
            if (seriesList.isEmpty()) return

            var prunedCount = 0
            while (seriesList.isNotEmpty() && seriesList.first().x < minX) {
                seriesList.removeAt(0)
                prunedCount++
            }

            if (prunedCount > 0) {
                val spanTimeMs = if (seriesList.isNotEmpty())
		    (seriesList.last().x - seriesList.first().x) else 0.0
                Log.d("pruneOldData", "Pruned $prunedCount points, "
		      +NaaradUtils.parseMillisToTime(NaaradUtils.livePlotTimerange.toLong()*1000)
		      +" pointsRemaining=${seriesList.size},"
		      +" spanTime="+NaaradUtils.parseMillisToTime(spanTimeMs.toLong()))
            }
        }
    }

    fun updateVicoChart() {
        val isFahrenheit = (_uiState.value.plotUnit == "F")

        viewModelScope.launch(Dispatchers.Default) {
            val hasData = nodeSeriesData.any { series ->
                synchronized(series) { series.isNotEmpty() }
            }
            if (!hasData) return@launch

            modelProducer.runTransaction {
                lineSeries {
                    for (i in nodeSeriesData.indices) {
                        val coords = extractSeriesCoordinates(nodeSeriesData[i], isFahrenheit)
                        if (coords != null && coords.first.isNotEmpty()) {
                            series(x = coords.first, y = coords.second)
                        }
                    }
                }
            }
        }
    }

    private fun extractSeriesCoordinates(
        rawSeries: MutableList<TelemetryDataPoint>,
        isFahrenheit: Boolean
    ): Pair<List<Double>, List<Double>>? {
        synchronized(rawSeries) {
            val count = rawSeries.size
            if (count == 0) return null

            val xs = DoubleArray(count)
            val ys = DoubleArray(count)

            for (index in 0 until count) {
                val p = rawSeries[index]
                xs[index] = p.x
                ys[index] = if (isFahrenheit) p.y * 9.0 / 5.0 + 32.0 else p.y
            }
            return xs.asList() to ys.asList()
        }
    }

    fun togglePlotUnit(): String {
        val newUnit = if (_uiState.value.plotUnit == "C") "F" else "C"
        settingsRepository.setPreference("plotUnit", newUnit)
        _uiState.update { it.copy(plotUnit = newUnit) }
        updateVicoChart()
        return newUnit
    }

    fun abortSleeper() {
        socketRepository.abortSleeper()
    }

    fun onScreenWake() {
        socketRepository.onScreenWake()
    }

    fun finish() {
        socketRepository.stopEngine()
    }

    fun startEngine() {
        socketRepository.startEngine()
    }

    fun stopEngine() {
        socketRepository.stopEngine()
    }
}
