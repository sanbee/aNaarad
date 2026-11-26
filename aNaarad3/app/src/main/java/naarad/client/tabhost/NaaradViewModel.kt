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
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.Socket
import kotlin.math.roundToLong

class NaaradViewModel(application: Application) : AndroidViewModel(application) {
    var onDataArrivalCallback: ((String) -> Unit)? = null

    private var allDone = false
    private var sensorJob: Job? = null
    private var activeSocket: Socket? = null
    private var forceWakeup = false

    fun onScreenWake() {
        forceWakeup = true
    }

    fun finish() {
        allDone = true
        sensorJob?.cancel()
        closeNaaradSocket()
    }

    fun startEngine() {
        allDone = false
        sensorJob?.cancel()
        sensorJob = viewModelScope.launch(Dispatchers.IO) {
            doInBackground()
        }
    }

    private fun openNaaradSocket(host: String, port: Int, client: String=""): Socket? {
        val socket = activeSocket ?: NaaradUtils.naaradSocket(host, port)?.also { activeSocket = it } ?: run {
            Log.d(client, "Error in openNaaradSocket (${NaaradUtils.serverName}, ${NaaradUtils.serverPort})")
            return null
        }
        return socket
    }

    private fun finishNaaradProtocol(mySocWriter: PrintWriter) {
        NaaradUtils.naaradWriter(mySocWriter, "done")
    }

    private fun closeNaaradSocket() {
        try {
            activeSocket?.close()
        } catch (ignored: Exception) {}
        activeSocket = null
    }

    private fun naaradGetDataHistoryEngine(keys: IntArray, mySoc: Socket, publish: Boolean = true): ArrayList<ArrayList<String>>? {
        val messagesArray = ArrayList<ArrayList<String>>()
        for (k in keys) messagesArray.add(ArrayList())

        try {
            val mySocWriter = PrintWriter(mySoc.getOutputStream(), true)
            val mySocReader = BufferedReader(InputStreamReader(mySoc.getInputStream()), 1000)
            activeSocket = mySoc

            NaaradUtils.naaradWriter(mySocWriter, message = "NaaradApp_GetDataHistoryEngine")

            for (i in keys.indices) {
                if (allDone || sensorJob?.isActive == false) break
                val nodeid = keys[i]
                NaaradUtils.naaradWriter(mySocWriter, "gethpkt $nodeid")

                var message = ""
                while (message.isNotEmpty() || !message.contains("PHINISHED")) {
                    if (allDone || sensorJob?.isActive == false) break
                    message = NaaradUtils.naaradReader(mySocReader, tag = "gethpkt")
                    if (message.contains("PHINISHED")) break

                    if (message.contains("{")) {
                        messagesArray[i].add(message)
                    }
                }

                if (publish && messagesArray[i].isNotEmpty()) {
                    val lastValidMsg = messagesArray[i].lastOrNull { it.contains("{") }
                    if (lastValidMsg != null) {
                        try {
                            val jsonStart = lastValidMsg.indexOf('{')
                            val jsonEnd = lastValidMsg.lastIndexOf('}')
                            if (jsonStart >= 0 && jsonEnd > jsonStart) {
                                val jsonStr = lastValidMsg.substring(jsonStart, jsonEnd + 1)
                                val json = JSONObject(jsonStr)
                                val temp = json.optDouble("degc", Double.NaN)
                                val nodeId = json.optInt("node_id", -1)
                                onDataArrivalCallback?.invoke(jsonStr)
                                if (nodeId >= 0 && !temp.isNaN()) {
                                    // Let callback handle it entirely
                                }
                            }
                        } catch (e: Exception) {
                            Log.d("NaaradViewModel", "Error parsing JSON: ${e.message}")
                        }
                    }
                }
            }

            finishNaaradProtocol(mySocWriter)
            closeNaaradSocket()
        } catch(e: Exception) {
            Log.d("NaaradViewModel", "Error in history: ${e.message}")
        }
        return messagesArray
    }

    private fun naaradGetCurrentDataEngine(keys: IntArray, mySoc: Socket, publish: Boolean = true): ArrayList<String> {
        val messagesList = ArrayList<String>()
        try {
            val mySocWriter = PrintWriter(mySoc.getOutputStream(), true)
            val mySocReader = BufferedReader(InputStreamReader(mySoc.getInputStream()), 1000)
            activeSocket = mySoc

            NaaradUtils.naaradWriter(mySocWriter, message = "NaaradApp_GetCurrentDataEngine")

            for (i in keys.indices) {
                if (allDone || sensorJob?.isActive == false) break
                NaaradUtils.naaradWriter(mySocWriter, "getcpkt ${keys[i]}")
                val message = NaaradUtils.naaradReader(mySocReader, tag = "getcpkt")

                if (message.isNotEmpty()) {
                    if (message.contains("{") && publish) {
                        try {
                            val jsonStart = message.indexOf('{')
                            val jsonEnd = message.lastIndexOf('}')
                            if (jsonStart >= 0 && jsonEnd > jsonStart) {
                                val jsonStr = message.substring(jsonStart, jsonEnd + 1)
                                val json = JSONObject(jsonStr)
                                val temp = json.optDouble("degc", Double.NaN)
                                val nodeId = json.optInt("node_id", -1)
                                onDataArrivalCallback?.invoke(jsonStr)
                                if (nodeId >= 0 && !temp.isNaN()) {
                                    // Processed
                                }
                            }
                        } catch (e: Exception) {
                            Log.d("NaaradViewModel", "Error parsing JSON: ${e.message}")
                        }
                    }
                    messagesList.add(message)
                }
            }

            finishNaaradProtocol(mySocWriter)
            closeNaaradSocket()
        } catch(e: Exception) {
            Log.d("NaaradViewModel", "Error in current data: ${e.message}")
        }
        return messagesList
    }

    private fun naaradGetData(keys: IntArray, getHistory: Boolean) {
        val host = NaaradUtils.serverName
        val port = NaaradUtils.serverPort
        val socket = openNaaradSocket(host, port, "naaradGetData") ?: return

        try {
            if (getHistory) {
                naaradGetDataHistoryEngine(keys, socket)
            } else {
                naaradGetCurrentDataEngine(keys, socket)
            }
        } catch (e: Exception) {
            Log.d("NaaradViewModel", "Error: " + e.message)
        } finally {
            closeNaaradSocket()
        }
    }

    private fun syncData(keys: IntArray) {
        if (keys.isEmpty() || allDone || sensorJob?.isActive == false) return
        val host = NaaradUtils.serverName
        val port = NaaradUtils.serverPort

        try {
            val socket = openNaaradSocket(host, port, "syncData") ?: return
            activeSocket = socket
            val messages = naaradGetCurrentDataEngine(keys, socket, publish = false)
            val firstMsg = messages.getOrNull(0) ?: ""

            if (firstMsg.contains("{")) {
                for (m in messages) {
                    if (allDone || sensorJob?.isActive == false) break
                    if (m.contains("{")) {
                        try {
                            val jsonStart = m.indexOf('{')
                            val jsonEnd = m.lastIndexOf('}')
                            if (jsonStart >= 0 && jsonEnd > jsonStart) {
                                val jsonStr = m.substring(jsonStart, jsonEnd + 1)
                                val json = JSONObject(jsonStr)
                                val temp = json.optDouble("degc", Double.NaN)
                                val nodeId = json.optInt("node_id", -1)
                                onDataArrivalCallback?.invoke(jsonStr)
                                if (nodeId >= 0 && !temp.isNaN()) {
                                    // Let fragment append to history via callback
                                }
                            }
                        } catch(e: Exception) {
                            Log.d("NaaradViewModel", "Error parsing JSON: ${e.message}")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.d("NaaradViewModel", "Error in syncData: ${e.message}")
        } finally {
            try {
                activeSocket?.getOutputStream()?.let {
                    val writer = PrintWriter(it, true)
                    finishNaaradProtocol(writer)
                }
            } catch (ignored: Exception) {}
            closeNaaradSocket()
        }
    }

    private suspend fun doInBackground() {
        allDone = false
        val keys = NaaradUtils.getKeysAsArray(NaaradUtils.nodeID2NdxMap)

        naaradGetData(keys, getHistory = true)

        while (!allDone && sensorJob?.isActive == true) {
            val pingTO: Long = ((NaaradUtils.livePingTimeout) * 1000).roundToLong()

            // Sleep mechanism using delay, interrupted by forceWakeup
            var waited = 0L
            val step = 100L
            while (waited < pingTO && !forceWakeup && !allDone && sensorJob?.isActive == true) {
                delay(step)
                waited += step
            }
            forceWakeup = false

            if (allDone || sensorJob?.isActive == false) break
            syncData(keys)
        }
    }
}
