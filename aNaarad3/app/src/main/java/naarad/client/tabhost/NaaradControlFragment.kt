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

import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sanbee.anaarad.R
import naarad.client.tabhost.theme.NaaradTheme
import kotlin.math.roundToInt

const val SENSOR_VALUE_COLOR = "black"
const val SENSOR_VALUE_FONT_SIZE = 11f

class NaaradControlFragment : NaaradAbstractFragment() {
    private lateinit var controlViewModel: ControlViewModel
    var myApp: NaaradApp? = null

    fun setSensorValues(jsonStr: String): TextView? {
        if (::controlViewModel.isInitialized) {
            controlViewModel.setSensorValues(jsonStr)
        }
        return null
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val app = requireActivity().application as NaaradApp
        myApp = app

        controlViewModel = ViewModelProvider(
            this,
            app.viewModelFactory
        )[ControlViewModel::class.java]

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val uiState by controlViewModel.uiState.collectAsStateWithLifecycle()

                val systemDark = isSystemInDarkTheme()
                val isDark = when (uiState.themeMode) {
                    1 -> false
                    2 -> true
                    else -> systemDark
                }

                NaaradTheme(
                    darkTheme = isDark,
                    dynamicColor = uiState.dynamicColor
                ) {
                    ControlScreen(
                        uiState = uiState,
                        onLampToggle = { index -> controlViewModel.toggleLamp(index) },
                        onBubbleUnitToggle = { nodeid -> controlViewModel.toggleBubbleUnit(nodeid) },
                        onBulbPositionChanged = { index, newPos -> controlViewModel.updateBulbPosition(index, newPos) },
                        onBubblePositionChanged = { index, newPos -> controlViewModel.updateBubblePosition(index, newPos) },
                        onDragStart = { myApp?.swipeState = false },
                        onDragEnd = { myApp?.swipeState = true },
                        onLongPress = { toast("DnD activated", Gravity.TOP or Gravity.RIGHT) }
                    )
                }
            }
        }
    }

    fun resetBulbHighlight(tag: Int) {}
    fun moveIconAndTextTogether(v: View, x: Int, y: Int, w: Int, h: Int) {}
    fun saveSingleViewPosition(v: View, rawX: Int, rawY: Int) {}

    override fun onResume() {
        super.onResume()
        controlViewModel.lastJsonData?.let { json -> setSensorValues(json) }
        Log.d("NCF::onResume", "From NCF::onResume")
    }

    companion object {
        fun newInstance(sampleText: String?): NaaradControlFragment {
            val f = NaaradControlFragment()
            val b = Bundle()
            b.putString("bString", sampleText)
            f.arguments = b
            return f
        }
    }
}

@Composable
fun ControlScreen(
    uiState: ControlUiState,
    onLampToggle: (Int) -> Unit,
    onBubbleUnitToggle: (Int) -> Unit,
    onBulbPositionChanged: (Int, Offset) -> Unit,
    onBubblePositionChanged: (Int, Offset) -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onLongPress: () -> Unit
) {
    var highlightedBulbIndex by remember { mutableStateOf<Int?>(null) }
    var highlightedBubbleIndex by remember { mutableStateOf<Int?>(null) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .paint(
                    painter = painterResource(id = R.drawable.ourhouse2),
                    contentScale = ContentScale.FillBounds,
                    alpha = 0.7f
                )
        ) {
            // Render 3 Lamp Icons + Number Badges
            for (i in 0 until 3) {
                val isLampOn = uiState.lampStates.getOrNull(i) == true
                val isHighlighted = highlightedBulbIndex == i
                val pos = uiState.bulbPositions.getOrNull(i) ?: Offset.Zero
                val currentBulbPos by rememberUpdatedState(pos)
                val drawableRes = if (isLampOn) R.drawable.lamp_on else R.drawable.lamp_off

                Box(
                    modifier = Modifier
                        .offset { IntOffset(pos.x.roundToInt(), pos.y.roundToInt()) }
                        .size(width = 25.dp, height = 25.dp)
                        .background(
                            color = if (isHighlighted) ComposeColor(0xFF22C55E).copy(alpha = 0.6f) else ComposeColor.Transparent,
                            shape = RoundedCornerShape(4.dp)
                        )
                        .pointerInput(i) {
                            detectTapGestures(
                                onTap = { onLampToggle(i) }
                            )
                        }
                        .pointerInput(i) {
                            var currentX = 0f
                            var currentY = 0f
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    currentX = currentBulbPos.x
                                    currentY = currentBulbPos.y
                                    highlightedBulbIndex = i
                                    onLongPress()
                                    onDragStart()
                                },
                                onDragEnd = {
                                    highlightedBulbIndex = null
                                    onDragEnd()
                                },
                                onDragCancel = {
                                    highlightedBulbIndex = null
                                    onDragEnd()
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    currentX += dragAmount.x
                                    currentY += dragAmount.y
                                    onBulbPositionChanged(i, Offset(currentX, currentY))
                                }
                            )
                        }
                ) {
                    Image(
                        painter = painterResource(id = drawableRes),
                        contentDescription = "Lamp ${i + 1}",
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${i + 1}",
                        style = TextStyle(
                            color = ComposeColor(0xFF795548),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            shadow = Shadow(color = ComposeColor.White, offset = Offset(1f, 1f), blurRadius = 1f)
                        ),
                        modifier = Modifier.offset(x = 12.dp, y = 12.dp)
                    )
                }
            }

            // Render Telemetry Sensor Speak-Bubbles for nodes 1 and 3
            val nodes = listOf(1, 3)
            for ((idx, nodeid) in nodes.withIndex()) {
                val sensorData = uiState.sensorValues[nodeid]
                val tempVal = sensorData?.first ?: 20.0f
                val unit = sensorData?.second ?: "C"
                val displayTemp = if (unit == "F") tempVal * 9.0f / 5.0f + 32.0f else tempVal
                val textStr = "%.2f%s".format(displayTemp, unit)

                val isHighlighted = highlightedBubbleIndex == idx
                val pos = uiState.bubblePositions.getOrNull(idx) ?: Offset.Zero
                val currentBubblePos by rememberUpdatedState(pos)

                Box(
                    modifier = Modifier
                        .offset { IntOffset(pos.x.roundToInt(), pos.y.roundToInt()) }
                        .size(width = 48.dp, height = 26.dp)
                        .background(
                            color = if (isHighlighted) ComposeColor(0xFF22C55E).copy(alpha = 0.6f) else ComposeColor.Transparent,
                            shape = RoundedCornerShape(4.dp)
                        )
                        .paint(
                            painter = painterResource(id = R.drawable.speech_bubble_l_orange),
                            contentScale = ContentScale.FillBounds
                        )
                        .pointerInput(nodeid) {
                            detectTapGestures(
                                onTap = { onBubbleUnitToggle(nodeid) }
                            )
                        }
                        .pointerInput(nodeid) {
                            var currentX = 0f
                            var currentY = 0f
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    currentX = currentBubblePos.x
                                    currentY = currentBubblePos.y
                                    highlightedBubbleIndex = idx
                                    onLongPress()
                                    onDragStart()
                                },
                                onDragEnd = {
                                    highlightedBubbleIndex = null
                                    onDragEnd()
                                },
                                onDragCancel = {
                                    highlightedBubbleIndex = null
                                    onDragEnd()
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    currentX += dragAmount.x
                                    currentY += dragAmount.y
                                    onBubblePositionChanged(idx, Offset(currentX, currentY))
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = textStr,
                        style = TextStyle(
                            color = ComposeColor.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }

            // Right-Hand Lamp Toggle Buttons
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (i in 0 until 3) {
                    val isLampOn = uiState.lampStates.getOrNull(i) == true
                    Button(
                        onClick = { onLampToggle(i) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isLampOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = if (isLampOn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    ) {
                        Text(
                            text = "Lamp ${i + 1}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}
