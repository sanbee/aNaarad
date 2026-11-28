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

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

class NaaradViewModel(application: Application) : AndroidViewModel(application) {
    companion object {
        var activeInstance: NaaradViewModel? = null
    }

    private val socketRepository = (application as NaaradApp).socketRepository

    init {
        activeInstance = this
        viewModelScope.launch {
            socketRepository.latestTelemetryFlow.collect { jsonStr ->
                onDataArrivalCallback?.invoke(jsonStr)
                publishJSONCallback?.invoke(jsonStr, false)
                updateChartCallback?.invoke()
            }
        }
        viewModelScope.launch {
            socketRepository.historyDataFlow.collect { historyList ->
                if (historyList.isNotEmpty()) {
                    publishJSONHistoryCallback?.invoke(ArrayList(historyList), 0)
                    updateChartCallback?.invoke()
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (activeInstance == this) {
            activeInstance = null
        }
    }

    var onDataArrivalCallback: ((String) -> Unit)? = null
    var getLastPlotTimeMs: ((Int) -> Long)? = null
        set(value) {
            field = value
            socketRepository.getLastPlotTimeMs = value
        }
    var publishJSONCallback: ((String, Boolean) -> Unit)? = null
    var publishJSONHistoryCallback: ((ArrayList<String>, Int) -> Unit)? = null
    var updateChartCallback: (() -> Unit)? = null

    val sleeper get() = socketRepository.sleeper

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
}
