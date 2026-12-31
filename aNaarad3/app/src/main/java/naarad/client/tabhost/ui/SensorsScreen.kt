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

import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.key
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisGuidelineComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLabelComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.VicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.core.cartesian.AutoScrollCondition
import com.patrykandpatrick.vico.core.cartesian.Scroll
import com.patrykandpatrick.vico.core.cartesian.Zoom
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.core.common.data.ExtraStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SensorsScreen(
    plotViewModel: PlotViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by plotViewModel.uiState.collectAsStateWithLifecycle()
    val systemDark = isSystemInDarkTheme()
    val isDark = when (uiState.themeMode) {
        1 -> false
        2 -> true
        else -> systemDark
    }

    val bgColor = if (isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC)
    val textColor = if (isDark) Color.White else Color.Black
    val gridColor = if (isDark) Color.DarkGray else Color.LightGray

    val unit = uiState.plotUnit

    Surface(
        modifier = modifier.fillMaxSize(),
        color = bgColor
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            val node1Online = uiState.nodeOnlineStates[1] ?: true
            val node3Online = uiState.nodeOnlineStates[3] ?: true

            val node1Color = if (node1Online) textColor else Color.Red
            val node3Color = if (node3Online) textColor else Color.Red

            // Legend
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(8.dp).background(Color(0xFF4CAF50)))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "Node 1", color = node1Color, fontSize = 8.sp, fontWeight = FontWeight.SemiBold)

                Spacer(modifier = Modifier.width(24.dp))

                Box(modifier = Modifier.size(8.dp).background(Color(0xFF2196F3)))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "Node 3", color = node3Color, fontSize = 8.sp, fontWeight = FontWeight.SemiBold)
            }

            val timeFormat = remember {SimpleDateFormat("HH:mm:ss", Locale.getDefault())}
            val dateFormat = remember {SimpleDateFormat("dd/MM", Locale.getDefault())}
            val bottomAxisValueFormatter = CartesianValueFormatter { _, x, _ ->
                val timestampMs = plotViewModel.baseTimestamp + x
                val date = Date(timestampMs.toLong())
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
                // Material-3 compact clickable Y-axis label button vertically on the immediate left
                Button(
                    onClick = { plotViewModel.togglePlotUnit() },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    shape = RoundedCornerShape(4.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .defaultMinSize(minWidth = 1.dp, minHeight = 1.dp)
                        .height(22.dp)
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
                ) {
                    Text(
                        text = "Temperature ($unit)",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 10.sp
                    )
                }

                // Keying (zoomState, scrollState) with uiState.plotTimerange guarantees two rules:
                // 1. While plotTimerange is constant (e.g. "2d"), key("2d") preserves the exact same zoomState and scrollState objects.
                //    Any manual pinch-zoom level or scroll offset set by the user is 100% maintained across live telemetry pings.
                // 2. When plotTimerange is modified in Settings (e.g. "2d" -> "1d"), key("1d") detects the change,
                //    discards old manual zoom/scroll states, and instantiates fresh VicoZoomState (Zoom.Content)
                //    and VicoScrollState (Scroll.Absolute.End). This displays 100% of all data for the new range on screen.

		// 1. Before Live Pings: scrollState is initialized during screen setup.
		// 2. When Live Pings Arrive: The autoScrollCondition lambda
		// executes. Since initialization has finished, scrollState is
		// non-null:
		//    scrollState.value >= scrollState.maxValue checks if you are at
		//    the right edge.
		//
		//    Returns true if you are at the right edge -> Live ping
		//    auto-scrolls forward.
		//
		//    Returns false if you scrolled left -> Live ping does NOT jump
		//    your view.

		var scrollState: VicoScrollState? = null

		val (zoomState, newScrollState) = key(uiState.plotTimerange) {
		    rememberVicoZoomState(
			zoomEnabled = true,
			initialZoom = Zoom.Content
		    ) to rememberVicoScrollState(
			scrollEnabled = true,
			initialScroll = Scroll.Absolute.End,
			// Smart scroll: Scroll when pings arrive if
			// the right edge is exposed.  Otherwise do
			// not scroll if the user is viewing older
			// data on the left.
			autoScrollCondition = AutoScrollCondition { _, _ ->
                            scrollState?.let { it.value >= it.maxValue } ?: true
                        }
		    )
		}
		scrollState = newScrollState


                // val (zoomState, scrollState) = key(uiState.plotTimerange) {
                //     rememberVicoZoomState(
                //         zoomEnabled = true,
                //         initialZoom = Zoom.Content
                //     ) to rememberVicoScrollState(
                //         scrollEnabled = true,
                //         initialScroll = Scroll.Absolute.End,
		// 	autoScrollCondition = AutoScrollCondition { _, _ -> scrollState.value == scrollState.maxValue }
                //         //autoScrollCondition = AutoScrollCondition { _, _ -> true } // Scroll to the lastest data when it arrives
                //     )
                // }


                CartesianChartHost(
                    chart = chart,
                    animationSpec = null,
                    modelProducer = plotViewModel.modelProducer,
                    modifier = Modifier.fillMaxSize().weight(1f).testTag("CartesianChartHost"),
                    scrollState = scrollState,
                    zoomState = zoomState
                )
            }
        }
    }
}
