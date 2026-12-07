package naarad.client.tabhost

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import naarad.client.tabhost.ui.PlotViewModel
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLabelComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisGuidelineComponent
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.core.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.core.common.data.ExtraStore
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.cartesian.VicoZoomState
import com.patrykandpatrick.vico.core.cartesian.Zoom
import com.patrykandpatrick.vico.core.cartesian.Scroll
import com.patrykandpatrick.vico.core.cartesian.AutoScrollCondition
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.lineSeries
import com.patrykandpatrick.vico.core.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.common.fill
import com.sanbee.anaarad.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.HashMap
import java.util.Locale
import kotlin.math.roundToLong

import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter

import android.view.Gravity

class NaaradPlotFragment : NaaradAbstractFragment() {
    private var apiLevel = 0
    var myApp: NaaradApp? = null

    private lateinit var plotViewModel: PlotViewModel
    private var nConnected = false
    var mMainActivityCallback: nPlotDataArrivalListener? = null

    data class TelemetryDataPoint(val x: Double, val y: Double)

    private val nodeSeriesData = arrayOf(
        Collections.synchronizedList(ArrayList<TelemetryDataPoint>()),
        Collections.synchronizedList(ArrayList<TelemetryDataPoint>())
    )

    private val modelProducer = CartesianChartModelProducer()
    private val baseTimestampState = mutableStateOf(System.currentTimeMillis().toDouble())

    companion object {
        private var mRootView: View? = null
        var activeInstance: NaaradPlotFragment? = null
        
        fun newInstanceNPF(sampleText: String?): NaaradPlotFragment {
            val f = NaaradPlotFragment()
            val b = Bundle()
            b.putString("bString", sampleText)
            f.arguments = b
            return f
        }
    }

    interface nPlotDataArrivalListener {
        fun onDataArrival(json: String?)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        activeInstance = this
        apiLevel = Build.VERSION.SDK_INT

        @Suppress("DEPRECATION")
        setHasOptionsMenu(true)
        @Suppress("DEPRECATION")
        setRetainInstance(true)

        val app = requireActivity().application as NaaradApp
        myApp = app

        plotViewModel = ViewModelProvider(
            this,
            app.viewModelFactory
        )[PlotViewModel::class.java]

        val rootView = if (!recreateView(mRootView)) {
            inflater.inflate(R.layout.activity_naarad_plot, container, false).also { mRootView = it }
        } else {
            mRootView ?: inflater.inflate(R.layout.activity_naarad_plot, container, false).also { mRootView = it }
        }

        try {
            mMainActivityCallback = activity as? nPlotDataArrivalListener
        } catch (e: ClassCastException) {
            throw ClassCastException("${activity} must implement mMainActivityCallback")
        }

        baseTimestampState.value = System.currentTimeMillis().toDouble()

        rootView.findViewById<ComposeView>(R.id.composeView).setContent {
            NaaradChartScreen()
        }

        plotViewModel.getLastPlotTimeMs = { nodeId ->
            val seriesIndex = NaaradUtils.nodeID2NdxMap[nodeId]
            if (seriesIndex != null && seriesIndex in nodeSeriesData.indices) {
                val series = nodeSeriesData[seriesIndex]
                synchronized(series) {
                    series.lastOrNull()?.let { lastPoint ->
                        (lastPoint.x + baseTimestampState.value).toLong()
                    } ?: 0L
                }
            } else {
                0L
            }
        }

        lifecycleScope.launch {
            plotViewModel.latestTelemetryFlow.collect { message ->
                activity?.runOnUiThread {
                    publishJSON(message, force = false)
                }
            }
        }

        lifecycleScope.launch {
            plotViewModel.historyDataFlow.collect { jsonList ->
                if (jsonList.isNotEmpty()) {
                    activity?.runOnUiThread {
                        publishJSON(ArrayList(jsonList), startIndex = 0)
                    }
                }
            }
        }

        nConnected = true
        plotViewModel.startEngine()

        return rootView
    }

    @Composable
    fun NaaradChartScreen() {
        val uiState by plotViewModel.uiState.collectAsStateWithLifecycle()
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val isNightMode = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val isDark = when (uiState.themeMode) {
            1 -> false
            2 -> true
            else -> isNightMode
        }

        val bgColor = if (isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC)
        val textColor = if (isDark) Color.White else Color.Black
        val gridColor = if (isDark) Color.DarkGray else Color.LightGray
        
        val unit = uiState.plotUnit

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = bgColor
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                // Legend
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(8.dp).background(Color(0xFF4CAF50)))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Node 1", color = textColor, fontSize = 8.sp, fontWeight = FontWeight.SemiBold)
                    
                    Spacer(modifier = Modifier.width(24.dp))
                    
                    Box(modifier = Modifier.size(8.dp).background(Color(0xFF2196F3)))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Node 3", color = textColor, fontSize = 8.sp, fontWeight = FontWeight.SemiBold)
                }

                val bottomAxisValueFormatter = CartesianValueFormatter { _, x, _ ->
                    val timestampMs = baseTimestampState.value + x
                    val date = Date(timestampMs.toLong())
                    val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                    val dateFormat = SimpleDateFormat("dd/MM", Locale.getDefault())
                    timeFormat.format(date) + "\n" + dateFormat.format(date)
                }
                
                val bottomAxis = HorizontalAxis.rememberBottom(
                    label = rememberAxisLabelComponent(
                        color = textColor,
                        lineCount = 2,
                        textSize = 8.sp
                    ),
                    valueFormatter = bottomAxisValueFormatter,
                    itemPlacer = HorizontalAxis.ItemPlacer.aligned(
                        spacing = { 3 },
                        shiftExtremeLines = false
                    ),
                    guideline = rememberAxisGuidelineComponent(fill = fill(gridColor))
                )
                
                val startAxisValueFormatter = CartesianValueFormatter { _, y, _ ->
                    String.format(Locale.getDefault(), "%.0f", y)
                }

                val startAxis = VerticalAxis.rememberStart(
                    label = rememberAxisLabelComponent(
                        color = textColor,
                        textSize = 8.sp
                    ),
                    valueFormatter = startAxisValueFormatter,
                    guideline = rememberAxisGuidelineComponent(fill = fill(gridColor))
                )

                val customRangeProvider = remember {
                    object : CartesianLayerRangeProvider {
                        override fun getMinX(minX: Double, maxX: Double, extraStore: ExtraStore) = minX
                        override fun getMaxX(minX: Double, maxX: Double, extraStore: ExtraStore) = maxX
                        override fun getMinY(minY: Double, maxY: Double, extraStore: ExtraStore): Double {
                            val padding = if (maxY == minY) 1.0 else (maxY - minY) * 0.05
                            return minY - padding
                        }
                        override fun getMaxY(minY: Double, maxY: Double, extraStore: ExtraStore): Double {
                            val padding = if (maxY == minY) 1.0 else (maxY - minY) * 0.05
                            return maxY + padding
                        }
                    }
                }

                val lineLayer = rememberLineCartesianLayer(
                    lineProvider = LineCartesianLayer.LineProvider.series(
                        LineCartesianLayer.rememberLine(LineCartesianLayer.LineFill.single(fill(Color(0xFF4CAF50)))),
                        LineCartesianLayer.rememberLine(LineCartesianLayer.LineFill.single(fill(Color(0xFF2196F3))))
                    ),
                    rangeProvider = customRangeProvider
                )

                val chart = rememberCartesianChart(
                    lineLayer,
                    startAxis = startAxis,
                    bottomAxis = bottomAxis
                )

                Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    // Clickable Y-axis label vertically on the immediate left
                    Box(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                layout(placeable.height, placeable.width) {
                                    placeable.place(
                                        x = -(placeable.width / 2 - placeable.height / 2),
                                        y = -(placeable.height / 2 - placeable.width / 2)
                                    )
                                }
                            }
                            .rotate(-90f)
                            .background(Color(0xFFD6D7D7), shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                            .clickable {
                                plotViewModel.togglePlotUnit()
                                updateVicoChart()
                            }
                            .padding(horizontal = 5.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "Temperature ($unit)",
                            color = Color.Black,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    CartesianChartHost(
                        chart = chart,
                        animationSpec = null,
                        modelProducer = modelProducer,
                        modifier = Modifier.fillMaxSize().weight(1f),
                        scrollState = rememberVicoScrollState(
                            scrollEnabled = true,
                            initialScroll = Scroll.Absolute.End,
                            autoScrollCondition = AutoScrollCondition { _, _ -> true }
                        ),
                        zoomState = rememberVicoZoomState(zoomEnabled = true, initialZoom = remember { Zoom.Content })
                    )
                }
            }
        }
    }

    //
    // ORIGINAL CODE -- NON-OPTIMIZED
    //
    // private fun updateVicoChart() {
    //     val series0 = synchronized(nodeSeriesData[0]) { nodeSeriesData[0].toList() }
    //     val series1 = synchronized(nodeSeriesData[1]) { nodeSeriesData[1].toList() }

    //     if (series0.isEmpty() && series1.isEmpty()) return

    //     val unit = plotUnitState.value
    //     val convertY: (Double) -> Double = { y ->
    //         if (unit == "F") y * 9.0 / 5.0 + 32.0 else y
    //     }

    //     lifecycleScope.launch(Dispatchers.Default) {
    //         modelProducer.runTransaction {
    //             lineSeries {
    //                 if (series0.isNotEmpty()) {
    //                     series(
    //                         x = series0.map { it.x },
    //                         y = series0.map { convertY(it.y) }
    //                     )
    //                 }
    //                 if (series1.isNotEmpty()) {
    //                     series(
    //                         x = series1.map { it.x },
    //                         y = series1.map { convertY(it.y) }
    //                     )
    //                 }
    //             }
    //         }
    //     }
    // }


    // // //
    // // // Optimized method so it allocates half as many temporary lists
    // // // during chart updates:
    // // //
    // // // It may be possible to eliminate the temp copies (series0 and
    // // // series1) after full migration.  At that time, this should also
    // // // be generalized to loop over the number of arrays in
    // // // nodeSeriesData (instead of hard-coded for 2 arrays, as now).
    // // //
    // // private fun updateVicoChart() {
    // // 	val unit = plotUnitState.value
    // // 	val isFahrenheit = (unit == "F")

    // // 	lifecycleScope.launch(Dispatchers.Default) {
    // //         // 1. Take thread-safe snapshots on the background worker thread
    // //         val series0 = synchronized(nodeSeriesData[0]) { nodeSeriesData[0].toList() }
    // //         val series1 = synchronized(nodeSeriesData[1]) { nodeSeriesData[1].toList() }

    // //         if (series0.isEmpty() && series1.isEmpty()) return@launch

    // //         // 2. Extract X and Y arrays in a single pass (avoids double iteration)
    // //         val (x0, y0) = extractCoordinates(series0, isFahrenheit)
    // //         val (x1, y1) = extractCoordinates(series1, isFahrenheit)

    // //         // 3. Hand pre-built coordinate lists to Vico
    // //         modelProducer.runTransaction {
    // // 		lineSeries {
    // //                 if (x0.isNotEmpty()) series(x = x0, y = y0)
    // //                 if (x1.isNotEmpty()) series(x = x1, y = y1)
    // // 		}
    // //         }
    // // 	}
    // // }

    // // private fun extractCoordinates(
    // // 	points: List<TelemetryDataPoint>,
    // // 	isFahrenheit: Boolean
    // // ): Pair<List<Double>, List<Double>> {
    // // 	if (points.isEmpty()) return emptyList<Double>() to emptyList()
    // // 	val xs = ArrayList<Double>(points.size)
    // // 	val ys = ArrayList<Double>(points.size)
    // // 	for (p in points) {
    // //         xs.add(p.x)
    // //         ys.add(if (isFahrenheit) p.y * 9.0 / 5.0 + 32.0 else p.y)
    // // 	}
    // // 	return xs to ys
    // // }


    //
    // Eliminates Intermediate .toList() Copies Completely. Because
    // extractSeriesCoordinates reads p.x and p.y directly inside
    // synchronized(rawSeries), it never creates a temporary
    // List<TelemetryDataPoint> snapshot at all -- goes straight from
    // nodeSeriesData[i] to the xs and ys lists that Vico requires.
    //
    // One Series in Memory at a Time.
    //
    //   Processing index 0 first and index 1 second means you never
    //   allocate snapshots for every sensor node simultaneously.
    //
    // Scales Cleanly to More Nodes.
    //
    //   Using a for (i in nodeSeriesData.indices) loop automatically
    //   supports adding a 3rd or 4th sensor series later without
    //   duplicating code or multiplying peak memory usage.
    //
    // Atomic Chart Render.
    //
    //   Because all series(...) calls still happen inside a single
    //   lineSeries { ... } block within one runTransaction, Vico
    //   renders all lines together smoothly in one frame without
    //   flickering.
    //
    private fun updateVicoChart() {
	val isFahrenheit = (plotViewModel.uiState.value.plotUnit == "F")

	lifecycleScope.launch(Dispatchers.Default) {
            // Quick thread-safe check to avoid launching an empty transaction
            val hasData = nodeSeriesData.any { series ->
		synchronized(series) { series.isNotEmpty() }
            }
            if (!hasData) return@launch

            modelProducer.runTransaction {
		lineSeries {
                    for (i in nodeSeriesData.indices) {
			// 1. Extract coordinates for ONLY series[i] inside a tight scope.
			// No full TelemetryDataPoint snapshot list is needed at all.
			val coords = extractSeriesCoordinates(nodeSeriesData[i], isFahrenheit)

			// 2. Hand series[i] to Vico immediately.
			// Once this loop iteration finishes, 'coords' is eligible for GC
			// before series[i + 1] is ever allocated.
			if (coords != null) {
                            series(x = coords.first, y = coords.second)
			}
                    }
		}
            }
	}
    }

    // private fun extractSeriesCoordinates(
    // 	rawSeries: MutableList<TelemetryDataPoint>,
    // 	isFahrenheit: Boolean
    // ): Pair<List<Double>, List<Double>>? {
    // 	synchronized(rawSeries) {
    //         if (rawSeries.isEmpty()) return null

    //         val xs = ArrayList<Double>(rawSeries.size)
    //         val ys = ArrayList<Double>(rawSeries.size)

    //         for (p in rawSeries) {
    // 		xs.add(p.x)
    // 		ys.add(if (isFahrenheit) p.y * 9.0 / 5.0 + 32.0 else p.y)
    //         }
    //         return xs to ys
    // 	}
    // }

    //
    // Memory optimized extracSeriesCoordinates()
    // wrap primitive DoubleArray arrays (which store raw 64-bit IEEE doubles with zero object-wrapper overhead) using .asList():
    //
    private fun extractSeriesCoordinates(
	rawSeries: MutableList<TelemetryDataPoint>,
	isFahrenheit: Boolean
    ): Pair<List<Double>, List<Double>>? {
	synchronized(rawSeries) {
            val count = rawSeries.size
            if (count == 0) return null

            // Contiguous primitive arrays (zero ArrayList resizing or node overhead)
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


    // private fun pruneOldData(seriesList: MutableList<TelemetryDataPoint>) {
    //     if (seriesList.isEmpty()) return
    //     val currentMaxX = seriesList.last().x
    //     val timeRangeSec = NaaradUtils.livePlotTimerange
    //     val minX = currentMaxX - (timeRangeSec * 1000.0)
        
    //     synchronized(seriesList) {
    //         val idx = seriesList.indexOfFirst { it.x >= minX }
    //         if (idx > 0) {
    //             seriesList.subList(0, idx).clear()
    //         }
    //         if (seriesList.isNotEmpty()) {
    //             val spanHours = (seriesList.last().x - seriesList.first().x) / 3600000.0
    //             //Log.d("pruneOldData", "timerangeSetting=${timeRangeSec}s (${timeRangeSec/3600.0}h), pointsRemaining=${seriesList.size}, spanHours=${"%.2f".format(spanHours)}h")
    //         }
    //     }
    // }

    private fun getGlobalMaxX(): Double? {
        var globalMaxX = Double.NEGATIVE_INFINITY
        var foundAny = false
        for (series in nodeSeriesData) {
            synchronized(series) {
                if (series.isNotEmpty()) {
                    val lastX = series.last().x
                    if (lastX > globalMaxX) {
                        globalMaxX = lastX
                        foundAny = true
                    }
                }
            }
        }
        return if (foundAny) globalMaxX else null
    }

    private fun pruneOldData(seriesList: MutableList<TelemetryDataPoint>, minX: Double) {
	synchronized(seriesList) {
            if (seriesList.isEmpty()) return

            val timerangeSec = NaaradUtils.livePlotTimerange
            var prunedCount = 0
            while (seriesList.isNotEmpty() && seriesList.first().x < minX) {
		seriesList.removeAt(0)
		prunedCount++
            }

            if (prunedCount > 0) {
		val spanHours = if (seriesList.isNotEmpty()) (seriesList.last().x - seriesList.first().x) / 3600000.0 else 0.0
		Log.d("pruneOldData",
		      "Pruned $prunedCount points, livePlotTimerange=${timerangeSec}s"+
			  " (${timerangeSec/3600.0}h), pointsRemaining=${seriesList.size},"+
			  " spanHours=${"%.2f".format(spanHours)}h")
            }
	}
    }

    fun pruneAndRefreshChart() {
        val globalMaxX = getGlobalMaxX()
        if (globalMaxX != null) {
            val minX = globalMaxX - (NaaradUtils.livePlotTimerange * 1000.0)
            for (series in nodeSeriesData) {
                pruneOldData(series, minX)
            }
        }
        updateVicoChart()
    }
    
    fun stopDataSource() {
        plotViewModel.finish()
    }


    override fun onResume() {
        super.onResume()
        activeInstance = this
    }

    override fun onDestroyView() {

        super.onDestroyView()
        activeInstance = null
    }

    //
    // Make a wakeup receiver.  Upon wake up reset the ISleep so that
    // the loop in doInBackground() exectures syncData().
    //
    private val screenWakeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action
            if (
		action == Intent.ACTION_SCREEN_ON || action == Intent.ACTION_USER_PRESENT 
                //|| action == Intent.ACTION_TIME_CHANGED || action == Intent.ACTION_TIMEZONE_CHANGED
	    )
	    {
		val msg="Device woke up or time changed ($action) - unblocking sleeper"
                Log.d("NaaradPlotFragment", msg)
                NaaradUtils.toast(msg, Gravity.BOTTOM)
                plotViewModel.onScreenWake()
            }
        }
    }

    // Register the wakeup receiver
    override fun onStart() {
        super.onStart()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requireContext().registerReceiver(screenWakeReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            requireContext().registerReceiver(screenWakeReceiver, filter)
        }
    }

    // Un-register the wakeup receiver
    override fun onStop() {
        super.onStop()
        try {
            requireContext().unregisterReceiver(screenWakeReceiver)
        } catch (ignored: Exception) {}
    }

    fun parseReading(json: JSONObject): Triple<Double, Double, Int>? {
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

    // private fun publishJSON(jsonList: ArrayList<String>, startIndex: Int) {
    //     val map = NaaradUtils.nodeID2NdxMap
    // 	val mapCount = map?.size ?: 0
    //     var updated = false
    // 	var lastY=-1.0
	
    //     for (i in startIndex until jsonList.size) {
    //         val message = jsonList[i]
    //         if (!message.contains("{")) continue
    //         val jsonStart = message.indexOf('{')
    //         val jsonEnd = message.lastIndexOf('}')
    //         if (jsonStart < 0 || jsonEnd <= jsonStart) continue

    //         try {
    //             val json = JSONObject(message.substring(jsonStart, jsonEnd + 1))
    // 		var (timestamp, temp, nodeid) = parseReading(json) ?: continue

    // 		if (temp !=  lastY) {
    //                 val sIndex = map[nodeid]
    // 		    lastY=temp
    //                 if (sIndex != null && sIndex in 0..mapCount) {
    // 			val relativeX = timestamp - baseTimestampState.value
    // 			// Vico throws 'The x values are too precise' if they exceed 4 decimal places of precision.
    // 			// By forcing relativeX to a whole number, we guarantee no decimal issues during GCD.
    // 			val roundedRelativeX = kotlin.math.round(relativeX)
    // 			val point = TelemetryDataPoint(roundedRelativeX, temp)
    // 			synchronized(nodeSeriesData[sIndex]) {
    //                         nodeSeriesData[sIndex].add(point)
    // 			}
    // 			updated = true
    // 		    }
    //             }
    //         } catch (e: Exception) {
    //             Log.d("NaaradPlotFragment", "Error parsing JSON: ${e.message}")
    //         }
    //     }

    //     if (updated) {
    //         val globalMaxX = getGlobalMaxX()
    //         if (globalMaxX != null) {
    //             val minX = globalMaxX - (NaaradUtils.livePlotTimerange * 1000.0)
    //             for (series in nodeSeriesData) {
    //                 pruneOldData(series, minX)
    //             }
    //         }
    //     }
    // }

    // Track the last retained (timestampMs, tempC) per series index
    private val lastRetainedBySeries = arrayOfNulls<TelemetryDataPoint>(2)

    // Ignore tiny 1-LSB sensor jitter smaller than 0.1 degC unless resync timer expires
    private val MIN_TEMP_DELTA = 0.1

    private fun publishJSON(jsonList: ArrayList<String>, startIndex: Int) {
        val map = NaaradUtils.nodeID2NdxMap
        val resyncIntervalMs = NaaradUtils.livePlotReSyncTimescale * 1000.0
        var updated = false

        for (i in startIndex until jsonList.size) {
            val message = jsonList[i]
	    var jsonStr = NaaradUtils.getJSONStr(message) ?: run {
		Log.d("publishJSON", "$message is not a JSON string")
		break;
	    }
            // if (!message.contains("{")) continue
            // val jsonStart = message.indexOf('{')
            // val jsonEnd = message.lastIndexOf('}')
            // if (jsonStart < 0 || jsonEnd <= jsonStart) continue

            try {
                //val json = JSONObject(message.substring(jsonStart, jsonEnd + 1))
		val json = JSONObject(jsonStr)
                val (timestamp, temp, nodeid) = parseReading(json) ?: continue

                val sIndex = map?.get(nodeid) ?: continue
                if (sIndex !in nodeSeriesData.indices) continue

                val prev = lastRetainedBySeries[sIndex]
                val tempChanged = (prev == null || kotlin.math.abs(temp - prev.y) >= MIN_TEMP_DELTA)
                val resyncExpired = (prev != null && (timestamp - prev.x) >= resyncIntervalMs)

                if (tempChanged || resyncExpired) {
                    lastRetainedBySeries[sIndex] = TelemetryDataPoint(timestamp, temp)

                    val relativeX = timestamp - baseTimestampState.value
                    val roundedRelativeX = kotlin.math.round(relativeX)
                    val point = TelemetryDataPoint(roundedRelativeX, temp)

                    synchronized(nodeSeriesData[sIndex]) {
                        nodeSeriesData[sIndex].add(point)
                    }
                    updated = true
                }
            } catch (e: Exception) {
                Log.d("NaaradPlotFragment", "Error parsing JSON: ${e.message}")
            }
        }

        if (updated) {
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
    }


    // private fun publishJSON(jsonList: ArrayList<String>, startIndex: Int) {
    //     val map = NaaradUtils.nodeID2NdxMap
    //     val mapCount = map?.size ?: 0
    //     val resyncIntervalMs = NaaradUtils.livePlotReSyncTimescale * 1000.0
    //     var updated = false

    //     for (i in startIndex until jsonList.size) {
    //         val message = jsonList[i]
    //         if (!message.contains("{")) continue
    //         val jsonStart = message.indexOf('{')
    //         val jsonEnd = message.lastIndexOf('}')
    //         if (jsonStart < 0 || jsonEnd <= jsonStart) continue

    //         try {
    //             val json = JSONObject(message.substring(jsonStart, jsonEnd + 1))
    //             val (timestamp, temp, nodeid) = parseReading(json) ?: continue

    //             val sIndex = map?.get(nodeid) ?: continue
    //             if (sIndex !in nodeSeriesData.indices) continue

    //             val prev = lastRetainedBySeries[sIndex]
    //             val tempChanged = (prev == null || temp != prev.y)
    //             val resyncExpired = (prev != null && (timestamp - prev.x) >= resyncIntervalMs)

    //             if (tempChanged || resyncExpired) {
    //                 lastRetainedBySeries[sIndex] = TelemetryDataPoint(timestamp, temp)

    //                 val relativeX = timestamp - baseTimestampState.value
    //                 val roundedRelativeX = kotlin.math.round(relativeX)
    //                 val point = TelemetryDataPoint(roundedRelativeX, temp)

    //                 synchronized(nodeSeriesData[sIndex]) {
    //                     nodeSeriesData[sIndex].add(point)
    //                 }
    //                 updated = true
    //             }
    //         } catch (e: Exception) {
    //             Log.d("NaaradPlotFragment", "Error parsing JSON: ${e.message}")
    //         }
    //     }

    //     if (updated) {
    //         val timerangeMs = NaaradUtils.livePlotTimerange * 1000.0
    //         var latestX = Double.NEGATIVE_INFINITY
    //         for (series in nodeSeriesData) {
    //             synchronized(series) {
    //                 if (series.isNotEmpty() && series.last().x > latestX) {
    //                     latestX = series.last().x
    //                 }
    //             }
    //         }
    //         if (latestX > Double.NEGATIVE_INFINITY) {
    //             val minX = latestX - timerangeMs
    //             for (series in nodeSeriesData) {
    //                 pruneOldData(series, minX)
    //             }
    //         }
    //     }
    // }


    private fun publishJSON(message: String, force: Boolean = false) {
        publishJSON(arrayListOf(message), 0)
        // val jsonStart = message.indexOf('{')
        // val jsonEnd = message.lastIndexOf('}')
        // if (jsonStart >= 0 && jsonEnd > jsonStart) {
        //     val jsonStr = message.substring(jsonStart, jsonEnd + 1)
	NaaradUtils.getJSONStr(message)?.let { jsonStr ->
            try {
                // Pre-validate that it parses correctly before broadcasting to MainActivity
                org.json.JSONObject(jsonStr)
                mMainActivityCallback?.onDataArrival(jsonStr)
            } catch (e: Exception) {
                android.util.Log.e("NaaradPlotFragment", "Failed to parse JSON for callback: $jsonStr")
            }
	}
	// updateVicoChart()
    }
}
    

