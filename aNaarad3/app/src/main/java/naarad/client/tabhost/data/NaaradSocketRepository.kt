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

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import naarad.client.tabhost.NaaradUtils
import naarad.client.tabhost.iSleepCO_ThreadSafe
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.Socket
import kotlin.math.roundToLong
import android.view.Gravity
import kotlinx.coroutines.delay


class NaaradSocketRepository(
    private val settingsRepository: SettingsRepository,
    private val applicationScope: CoroutineScope
) {
    val sleeper = iSleepCO_ThreadSafe()
    var getLastPlotTimeMs: ((nodeId: Int) -> Long)? = null
    var getFirstPlotTimeMs: ((nodeId: Int) -> Long)? = null

    private val _latestTelemetryFlow = MutableSharedFlow<String>(replay = 1, extraBufferCapacity = 64)
    val latestTelemetryFlow: SharedFlow<String> = _latestTelemetryFlow.asSharedFlow()

    private val _historyDataFlow = MutableSharedFlow<List<String>>(replay = 1, extraBufferCapacity = 64)
    val historyDataFlow: SharedFlow<List<String>> = _historyDataFlow.asSharedFlow()

    private val _oldHistoryDataFlow = MutableSharedFlow<List<String>>(replay = 1, extraBufferCapacity = 64)
    val oldHistoryDataFlow: SharedFlow<List<String>> = _oldHistoryDataFlow.asSharedFlow()

    private val _nodeOnlineStateFlow = MutableStateFlow<Map<Int, Boolean>>(NaaradUtils.defaultNodeOnlineMap)
    val nodeOnlineStateFlow: StateFlow<Map<Int, Boolean>> = _nodeOnlineStateFlow.asStateFlow()

    private val nodeLastPacketTimeMs = java.util.concurrent.ConcurrentHashMap<Int, Long>()
    @Volatile
    private var isReconnecting = false
    private var graceJob: Job? = null

    fun recordNodeTimestamp(nodeId: Int, timestampMs: Long) {
        if (nodeId > 0 && timestampMs > 0L) {
            val existing = nodeLastPacketTimeMs[nodeId] ?: 0L
            if (timestampMs > existing) {
                nodeLastPacketTimeMs[nodeId] = timestampMs
            }
        }
        evaluateNodeStaleness()
    }

    fun evaluateNodeStaleness() {
        val now = System.currentTimeMillis()
        val thresholdMs = (NaaradUtils.liveOfflineThreshold * 1000.0).toLong().coerceAtLeast(5000L)
        val currentMap = _nodeOnlineStateFlow.value.toMutableMap()
        var changed = false

        val nodeIds = NaaradUtils.nodeID2NdxMap.keys.filterNotNull()
        for (nodeid in nodeIds) {
            val lastPktTime = nodeLastPacketTimeMs[nodeid] ?: 0L
            val isOnline = if (isReconnecting || lastPktTime <= 0L) {
                true
            } else {
                (now - lastPktTime) <= thresholdMs
            }
            if (currentMap[nodeid] != isOnline) {
                currentMap[nodeid] = isOnline
                changed = true
            }
        }
        if (changed) {
            _nodeOnlineStateFlow.value = currentMap
            Log.d("NaaradSocketRepository", "nodeOnlineStateFlow updated: $currentMap")
        }
    }

    fun triggerWakeupGracePeriod() {
        isReconnecting = true
        graceJob?.cancel()
        graceJob = applicationScope.launch {
            val graceMs = (NaaradUtils.liveWakeupGracePeriod * 1000.0).toLong().coerceAtLeast(1000L)
            delay(graceMs)
            isReconnecting = false
            evaluateNodeStaleness()
        }
    }

    private var allDone = false
    private var sensorJob: Job? = null
    private var activeSocket: Socket? = null
    private var wakeJob: Job? = null
    private var previousTimerangeSec: Double = NaaradUtils.livePlotTimerange
    private var historyFetchNeeded: Boolean = false
    
    fun abortSleeper() {
	sleeper.abort()
    }

    init {
	// Add observation for pingTimeoutFlow.
	// This coroutine will be triggered whenever pingTimeout value is changed.
	applicationScope.launch {
            settingsRepository.pingTimeoutFlow
		.drop(1) // Drop the first emitted value -- this could be the one when the app starts
		.collect { newTimeout ->
		    Log.d("NaaradSocketRepository", "pingTimeoutFlow updated to: $newTimeout - aborting sleeper")
		    abortSleeper()
		}
	}
	// Add observation for plotTimerangeFlow:
	// This coroutine will be triggered whenever plotTimerange value is changed.
	applicationScope.launch {
            settingsRepository.plotTimerangeFlow
		.drop(1) // Drop the first emitted value -- this could be the one when the app starts
		.collect { newRange ->
		    val newSec = NaaradUtils.parseHmsToSeconds(newRange)
		    if (newSec > previousTimerangeSec) {
		        Log.d("NaaradSocketRepository", "plotTimerange expanded from ${previousTimerangeSec}s to ${newSec}s - requesting history fetch")
		        historyFetchNeeded = true
		    }
		    previousTimerangeSec = newSec
		    Log.d("NaaradSocketRepository", "plotTimerangeFlow updated to: $newRange - aborting sleeper")
		    abortSleeper()
		}
	}
    }

    fun onScreenWake() {
        triggerWakeupGracePeriod()
        wakeJob?.cancel()
        wakeJob = applicationScope.launch {
            closeNaaradSocket() // Clears the stale pre-sleep activeSocket reference
            delay(1500L)
	    sleeper.reset()
            sleeper.abort()
        }
    }

    fun startEngine() {
        allDone = false
        triggerWakeupGracePeriod()
        sensorJob?.cancel()
        sensorJob = applicationScope.launch(Dispatchers.IO) {
            doInBackground()
        }
    }

    fun stopEngine() {
        allDone = true
        sleeper.abort()
        sensorJob?.cancel()
        closeNaaradSocket()
    }

    // private fun openNaaradSocket(host: String, port: Int, client: String = ""): Socket? {
    // 	activeSocket?.let { soc ->
    //         if (soc.isClosed || !soc.isConnected) closeNaaradSocket()
    // 	}
    // 	if (activeSocket != null) return activeSocket

    // 	var attempts = 0
    // 	while (attempts < 3) {
    //         val socket = NaaradUtils.naaradSocket(host, port) ?: return null
    // 	    if (socket.isConnected) {
    // 		activeSocket = socket
    // 		return socket
    // 	    }
    //         // if (socket != null && socket.isConnected) {
    // 	    // 	activeSocket = socket
    // 	    // 	return socket
    //         // }
    //         attempts++
    //         if (attempts < 3) Thread.sleep(1000L) // Brief delay for Wi-Fi reconnection
    // 	}
    // 	NaaradUtils.toast("Failed to connect($attempts): (${host}, ${port}", Gravity.BOTTOM);
    // 	return null
    // }

    private  fun openNaaradSocket(host: String, port: Int, client: String = ""): Socket? {
	var attempts = 0
	val nAttempts = 3
	while (attempts < nAttempts && (allDone == false && sensorJob?.isActive == true)) {
            if (NaaradUtils.isWifiConnected) {
		try {
                    val soc = NaaradUtils.naaradSocket(host, port)
                    if (soc.isConnected) {
			activeSocket = soc
			return soc
		    }
		} catch (e: Exception) {
		    val msg = "Socket connect attempt ${attempts + 1} failed: ${e.message}"
                    Log.d(client, msg)
		    NaaradUtils.uiToast(msg, Gravity.BOTTOM)
		}
            }
            attempts++
            if (attempts < nAttempts) {
		Thread.sleep(1500L) // Wait 1.5s for Wi-Fi radio to finish re-associating
            }
	}
//	NaaradUtils.uiToast("Socket connectiong failed after ${nAttempts} attempts",Gravity.BOTTOM)
	return null
    }

    // private fun openNaaradSocket(host: String, port: Int, client: String = ""): Socket? {
    //     val socket = activeSocket ?: NaaradUtils.naaradSocket(host, port)?.also { activeSocket = it } ?: run {
    // 	    val msg="Error in openNaaradSocket (${NaaradUtils.serverName}, ${NaaradUtils.serverPort})"
    //         Log.d(client, msg)
    // 	    NaaradUtils.toast(msg, Gravity.BOTTOM);
    //         return null
    //     }
    //     return socket
    // }

    private fun finishNaaradProtocol(mySocWriter: PrintWriter) {
        NaaradUtils.naaradWriter(mySocWriter, "done")
    }

    private fun closeNaaradSocket() {
        try {
            activeSocket?.close()
        } catch (ignored: Exception) {}
        activeSocket = null
    }

    // A faster drop-in replacement that does not parses the entire
    // string to construct JSONObject just to extract the "time" field
    // (no expensive heap allocations that triggeres GC).  This does
    // have a little parser for parsing "time" value...could be a
    // problem for some unknown edge-cases.  If that happens, use the
    // commented version below.
    private fun parseTimestampFromMessage(message: String): Long {
	val open = message.indexOf('{')
	if (open >= 0) {
            val keyIdx = message.indexOf("\"time\"", open + 1)
            if (keyIdx >= 0) {
		var p = keyIdx + 6
		val len = message.length
		while (p < len && message[p] == ' ') p++
		if (p < len && message[p] == ':') {
                    p++
                    while (p < len && message[p] == ' ') p++
                    if (p < len && message[p] in '0'..'9') {
			var intPart = 0L
			var digits = 0
			while (p < len) {
                            val c = message[p]
                            if (c in '0'..'9') {
				intPart = intPart * 10L + (c - '0')
				digits++
				p++
                            } else {
				break
                            }
			}
			val next = if (p < len) message[p] else '}'
			// Fast path: 11..15 digit millisecond value (with or without decimal fraction, no exponent)
			if (digits in 11..15 && (next == '.' || next == ',' || next == '}' || next == ' ')) {
                            return intPart
			}
                    }
                    // Fallback for seconds (< 10_000_000_000), scientific notation, negative, or quoted values
                    return try {
			val nowMs = System.currentTimeMillis()
			NaaradUtils.getJSONStr(message)?.let { jsonStr ->
                            var ts = JSONObject(jsonStr).optDouble("time", nowMs.toDouble())
                            if (ts > 0.0 && ts < 10_000_000_000.0) ts *= 1000.0
                            ts.toLong()
			} ?: nowMs
                    } catch (e: Exception) {
			System.currentTimeMillis()
                    }
		}
            }
	}
	return System.currentTimeMillis()
    }
    // private fun parseTimestampFromMessage(message: String): Long {
    // 	val nowMilliS = System.currentTimeMillis()
    //     return try {
    //         // val jsonStart = message.indexOf('{')
    //         // val jsonEnd = message.lastIndexOf('}')
    //         // if (jsonStart >= 0 && jsonEnd > jsonStart) {
    //         //     val json = JSONObject(message.substring(jsonStart, jsonEnd + 1))
    // 	    NaaradUtils.getJSONStr(message)?.let { jsonStr ->
    // 		val json = JSONObject(jsonStr)
    //             var timestamp = json.optDouble("time", System.currentTimeMillis().toDouble())
    //             if (timestamp > 0 && timestamp < 10_000_000_000.0) {
    //                 timestamp *= 1000.0
    //             }
    //             timestamp.toLong()
    //         } ?: nowMilliS
    // 	    //else {
    //     } catch (e: Exception) {
    // 	    nowMilliS
    //     }
    // }

    // @OptIn(ExperimentalTime::class)
    // private fun parseTimestampFromMessage(message: String): Long {
    // 	val nowMillis = Clock.System.now().toEpochMilliseconds()

    // 	return try {
    //         getJSONStr(message)?.let { jsonStr ->
    // 		val jsonObj = Json.parseToJsonElement(jsonStr).jsonObject
    // 		var timestamp = jsonObj["time"]?.jsonPrimitive?.doubleOrNull ?: nowMillis.toDouble()

    // 		if (timestamp > 0 && timestamp < 10_000_000_000.0) {
    //                 timestamp *= 1000.0
    // 		}
    // 		timestamp.toLong()
    //         } ?: nowMillis
    // 	} catch (e: Exception) {
    //         nowMillis
    // 	}
    // }

    private fun extractOldHistoricalData(
        nodeHistMessages: List<String>,
        firstPlotTimeMs: Long,
        minTargetTimeMs: Long = 0L): List<String> {
        if (nodeHistMessages.isEmpty()) return emptyList()

        if (firstPlotTimeMs <= 0L) return nodeHistMessages

        return nodeHistMessages.filter { msg ->
            val t = parseTimestampFromMessage(msg)
            t < firstPlotTimeMs && (minTargetTimeMs <= 0L || t >= minTargetTimeMs)
        }
    }

    private fun extractNewHistoricalData(
        nodeHistMessages: List<String>,
        lastPlotTimeMs: Long): List<String> {
        if (nodeHistMessages.isEmpty()) return emptyList()

        if (lastPlotTimeMs <= 0L) return nodeHistMessages

        val nh = nodeHistMessages.indexOfFirst { msg ->
            parseTimestampFromMessage(msg) >= lastPlotTimeMs
        }

        return if (nh != -1) {
            nodeHistMessages.subList(nh, nodeHistMessages.size)
        } else {
            emptyList()
        }
    }

    private fun naaradGetDataHistoryEngine(keys: IntArray, mySoc: Socket, publish: Boolean = true): ArrayList<ArrayList<String>>? {
        var messagesArray = ArrayList<ArrayList<String>>()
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
                    if (NaaradUtils.hasValidJSON(message)) {
                        messagesArray[i].add(message)
			//Log.d("hmessages","$i: ${NaaradUtils.parseMillisToTime(parseTimestampFromMessage(message))}")
                    }
                }

		//messagesArray = filterMessages(messagesArray)

                if (publish && messagesArray[i].isNotEmpty()) {
                    val lastT = getLastPlotTimeMs?.invoke(nodeid) ?: 0L
                    val newHistory = extractNewHistoricalData(messagesArray[i], lastT)
                    if (newHistory.isNotEmpty()) {
			Log.d("naaradGetDataHistoryEngine", "Append ${newHistory.size} historical data for node ${nodeid}")
                        _historyDataFlow.tryEmit(ArrayList(newHistory))

			// for (m in newHistory)
			// {
			// 	val json = JSONObject(m)
			// 	// var timestamp = json.optDouble("time", System.currentTimeMillis().toDouble())
			// 	// var degc = json.optDouble("degc",0.0)
			// 	// Log.d("historyData:","${nodeid} ${degc} ${NaaradUtils.parseMillisToTime(timestamp.toLong())}")
			// 	Log.d("historyData:",m)
			// }
                    }
		    val messages = messagesArray[i]
                    for (idx in messages.lastIndex downTo 0) {
                        val lastValidMsg = messages[idx]
                        if (!NaaradUtils.hasValidJSON(lastValidMsg)) continue
                        try {
                            NaaradUtils.getJSONStr(lastValidMsg)?.let { jsonStr ->
                                val json = JSONObject(jsonStr)
                                val nodeId = json.optInt("node_id", -1)
                                val pktTime = parseTimestampFromMessage(lastValidMsg)
                                if (nodeId > 0 && pktTime > 0L) {
                                    recordNodeTimestamp(nodeId, pktTime)
                                }
                                _latestTelemetryFlow.tryEmit(jsonStr)
                            }
                        } catch (e: Exception) {
                            Log.d("NaaradSocketRepository", "Error parsing JSON: ${e.message}")
                        }
                        break
                    }

                    //val lastValidMsg = messagesArray[i].lastOrNull { it.contains("{") }
                    // val lastValidMsg = messagesArray[i].lastOrNull { NaaradUtils.hasValidJSON(it) }
                    // if (lastValidMsg != null) {
                    //     try {
                    //         NaaradUtils.getJSONStr(lastValidMsg)?.let { jsonStr ->
                    //             val json = JSONObject(jsonStr)
                    //             val nodeId = json.optInt("node_id", -1)
                    //             val pktTime = parseTimestampFromMessage(lastValidMsg)
                    //             if (nodeId > 0 && pktTime > 0L) {
                    //                 recordNodeTimestamp(nodeId, pktTime)
                    //             }
                    //             _latestTelemetryFlow.tryEmit(jsonStr)
                    //         }
                    //     } catch (e: Exception) {
                    //         Log.d("NaaradSocketRepository", "Error parsing JSON: ${e.message}")
                    //     }
                    // }
                }
            }

            finishNaaradProtocol(mySocWriter)
            closeNaaradSocket()
        } catch (e: Exception) {
            Log.d("NaaradSocketRepository", "Error in history: ${e.message}")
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

	    // This loop may be optimized (gets called every
	    // pingTimeout...or whenever the abortSleeper() is called)
            for (i in keys.indices) {
                if (allDone || sensorJob?.isActive == false) break
                NaaradUtils.naaradWriter(mySocWriter, "getcpkt ${keys[i]}")
                val message = NaaradUtils.naaradReader(mySocReader, tag = "getcpkt")

                if (message.isNotEmpty()) {
                    //if (NaaradUtils.hasValidJSON(message) && publish) {
		    if (publish) {
                        try {
                            // val jsonStart = message.indexOf('{')
                            // val jsonEnd = message.lastIndexOf('}')
                            // if (jsonStart >= 0 && jsonEnd > jsonStart) {
                            //     val jsonStr = message.substring(jsonStart, jsonEnd + 1)
			    NaaradUtils.getJSONStr(message)?.let { jsonStr ->
                                _latestTelemetryFlow.tryEmit(jsonStr)
                            }
                        } catch (e: Exception) {
			    val msg="Error parsing JSON: ${e.message}"
                            Log.d("NaaradSocketRepository:", msg)
			    NaaradUtils.toast(msg, Gravity.BOTTOM)
                        }
                    }
                    messagesList.add(message)
                }
            }

            finishNaaradProtocol(mySocWriter)
            closeNaaradSocket()
        } catch (e: Exception) {
            Log.d("NaaradSocketRepository", "Error in current data: ${e.message}")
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
            Log.d("NaaradSocketRepository", "Error: " + e.message)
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

            if (NaaradUtils.hasValidJSON(firstMsg)) {
                val latestTimeMs = parseTimestampFromMessage(firstMsg)
                val firstNode = keys[0]

                val lastPlotTimeMs = getLastPlotTimeMs?.invoke(firstNode) ?: 0L
                val firstPlotTimeMs = getFirstPlotTimeMs?.invoke(firstNode) ?: 0L

                val timeDiffMs = latestTimeMs - lastPlotTimeMs
                val currentSpanMs = if (firstPlotTimeMs > 0L) (latestTimeMs - firstPlotTimeMs) else 0L
                val targetTimerangeMs = (NaaradUtils.livePlotTimerange * 1000.0).toLong()

                val resyncNeeded = (lastPlotTimeMs > 0L && timeDiffMs > NaaradUtils.livePlotReSyncTimescale * 1000L)
                val oldHistoryNeeded = historyFetchNeeded && (firstPlotTimeMs > 0L && currentSpanMs < targetTimerangeMs)

                if (resyncNeeded || oldHistoryNeeded) {
                    historyFetchNeeded = false
                    if (resyncNeeded) {
                        Log.d("syncData", "Gap of ${NaaradUtils.parseMillisToTime(timeDiffMs)} > "
                              + "${NaaradUtils.parseMillisToTime(NaaradUtils.livePlotReSyncTimescale.toLong() * 1000)} "
                              + "for node $firstNode. Fetching history...")
                    } else {
                        Log.d("syncData", "Plot range expanded. Current span ${NaaradUtils.parseMillisToTime(currentSpanMs)} < "
                              + "target plotTimerange ${NaaradUtils.parseMillisToTime(targetTimerangeMs)} "
                              + "for node $firstNode. Fetching older history...")
                    }

                    closeNaaradSocket()
                    val histSocket = openNaaradSocket(host, port, "syncData") ?: return
                    activeSocket = histSocket

                    if (resyncNeeded) {
                        naaradGetDataHistoryEngine(keys, histSocket, publish = true)
                    } else if (oldHistoryNeeded) {
                        val hmessages = naaradGetDataHistoryEngine(keys, histSocket, publish = false)
                        if (hmessages != null) {
                            for (nodeid in keys) {
                                val nodeHistMessages = hmessages.getOrNull(NaaradUtils.nodeID2NdxMap[nodeid] ?: 0) ?: ArrayList()
                                val firstT = getFirstPlotTimeMs?.invoke(nodeid) ?: 0L

                                if (nodeHistMessages.isNotEmpty()) {
                                    val minTargetTimeMs = latestTimeMs - targetTimerangeMs
                                    val oldHistory = extractOldHistoricalData(nodeHistMessages, firstT, minTargetTimeMs)
                                    if (oldHistory.isNotEmpty()) {
                                        Log.d("syncData", "Prepend ${oldHistory.size} older historical data points")
                                        _oldHistoryDataFlow.tryEmit(ArrayList(oldHistory))
                                    }
                                }
                            }
                        }
                    }
                }

                for (m in messages) {
                    if (allDone || sensorJob?.isActive == false) break
                    NaaradUtils.getJSONStr(m)?.let { jsonStr ->
                        try {
                            val json = JSONObject(jsonStr)
                            val nodeId = json.optInt("node_id", -1)
                            val pktTime = parseTimestampFromMessage(m)
                            if (nodeId > 0 && pktTime > 0L) {
                                recordNodeTimestamp(nodeId, pktTime)
                            }
                        } catch (ignored: Exception) {}
                        _latestTelemetryFlow.tryEmit(jsonStr)
                    }
                }
            }
        } catch (e: Exception) {
            Log.d("NaaradSocketRepository", "Error in syncData: ${e.message}")
        } finally {
            try {
                activeSocket?.getOutputStream()?.let { outStream ->
                    val writer = PrintWriter(outStream, true)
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

        sleeper.reset()

        while (!allDone && sensorJob?.isActive == true) {
            val pingTO: Long = ((NaaradUtils.livePingTimeout) * 1000).roundToLong()
            sleeper.sleep(pingTO)
            sleeper.reset()

            if (allDone || sensorJob?.isActive == false) break
            syncData(keys)
            evaluateNodeStaleness()
        }
    }
}
