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

package com.sanbee.anaarad.control

import com.sanbee.anaarad.NaaradUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanbee.anaarad.R
import kotlin.math.roundToInt

/** Green wash painted behind a bulb/bubble while it is being dragged. */
private val DragHighlightColor = ComposeColor(0xFF22C55E)

// ============================================================================
// Top-level screen
// ============================================================================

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
    val nLamps : Int = 3

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = floorplanBackgroundModifier()) {
            // Render 3 Lamp Icons + Number Badges
            for (i in 0 until nLamps) {
                DraggableLampBulb(
                    index = i,
                    isLampOn = uiState.lampStates.getOrNull(i) == true,
                    isHighlighted = highlightedBulbIndex == i,
                    position = uiState.bulbPositions.getOrNull(i) ?: Offset.Zero,
                    onToggle = { onLampToggle(i) },
                    onPositionChanged = { bulbPos -> onBulbPositionChanged(i, bulbPos) },
                    onHighlightChanged = { highlighted ->
                        highlightedBulbIndex = if (highlighted) i else null
                    },
                    onDragStart = onDragStart,
                    onDragEnd = onDragEnd,
                    onLongPress = onLongPress
                )
            }

            // Render Telemetry Sensor Speak-Bubbles dynamically from nodeID2NdxMap
            val nodeMap = NaaradUtils.nodeID2NdxMap ?: emptyMap()
            for ((nodeid, idx) in nodeMap) {
                if (nodeid == null || idx == null) continue
                val sensorData = uiState.sensorValues[nodeid]
                DraggableSpeakBubble(
                    nodeId = nodeid,
                    index = idx,
                    temperature = sensorData?.first ?: 20.0f,
                    unit = sensorData?.second ?: "C",
                    isHighlighted = highlightedBubbleIndex == idx,
                    position = uiState.bubblePositions.getOrNull(idx) ?: Offset.Zero,
                    onUnitToggle = { onBubbleUnitToggle(nodeid) },
                    onPositionChanged = { bubblePos -> onBubblePositionChanged(idx, bubblePos) },
                    onHighlightChanged = { highlighted ->
                        highlightedBubbleIndex = if (highlighted) idx else null
                    },
                    onDragStart = onDragStart,
                    onDragEnd = onDragEnd,
                    onLongPress = onLongPress
                )
            }

            // Right-Hand Lamp Toggle Buttons
            LampToggleColumn(
                count = nLamps,
                lampStates = uiState.lampStates,
                onLampToggle = onLampToggle
            )
        }
    }
}

// ============================================================================
// Floorplan overlay: draggable lamp bulbs
// ============================================================================

@Composable
private fun DraggableLampBulb(
    index: Int,
    isLampOn: Boolean,
    isHighlighted: Boolean,
    position: Offset,
    onToggle: () -> Unit,
    onPositionChanged: (Offset) -> Unit,
    onHighlightChanged: (Boolean) -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onLongPress: () -> Unit
) {
    val currentBulbPos by rememberUpdatedState(position)

    Box(
        modifier = Modifier
            .positionedIconModifier(
                position = position,
                width = 25.dp,
                height = 25.dp,
                isHighlighted = isHighlighted
            )
            .tapAndDragModifier(
                key = index,
                currentPos = { currentBulbPos },
                onTap = onToggle,
                onDragStart = {
                    onHighlightChanged(true)
                    onLongPress()
                    onDragStart()
                },
                onDragEnd = {
                    onHighlightChanged(false)
                    onDragEnd()
                },
                onMove = onPositionChanged
            )
    ) {
        LampBulbImage(index = index, isLampOn = isLampOn)
        BulbNumberBadge(index = index)
    }
}

@Composable
private fun LampBulbImage(index: Int, isLampOn: Boolean) {
    Image(
        painter = painterResource(id = if (isLampOn) R.drawable.lamp_on else R.drawable.lamp_off),
        contentDescription = "Lamp ${index + 1}",
        modifier = Modifier.size(18.dp)
    )
}

@Composable
private fun BulbNumberBadge(index: Int) {
    Text(
        text = "${index + 1}",
        style = bulbBadgeTextStyle(),
        modifier = Modifier.offset(x = 12.dp, y = 12.dp)
    )
}

private fun bulbBadgeTextStyle(): TextStyle = TextStyle(
    color = ComposeColor(0xFF795548),
    fontSize = 10.sp,
    fontWeight = FontWeight.Bold,
    shadow = Shadow(color = ComposeColor.White, offset = Offset(1f, 1f), blurRadius = 1f)
)

// ============================================================================
// Floorplan overlay: telemetry speak-bubbles
// ============================================================================

@Composable
private fun DraggableSpeakBubble(
    nodeId: Int,
    index: Int,
    temperature: Float,
    unit: String,
    isHighlighted: Boolean,
    position: Offset,
    onUnitToggle: () -> Unit,
    onPositionChanged: (Offset) -> Unit,
    onHighlightChanged: (Boolean) -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onLongPress: () -> Unit
) {
    val currentBubblePos by rememberUpdatedState(position)

    Box(
        modifier = Modifier
            .positionedIconModifier(
                position = position,
                width = 48.dp,
                height = 26.dp,
                isHighlighted = isHighlighted
            )
            .speakBubbleSkinModifier()
            .tapAndDragModifier(
                key = nodeId,
                currentPos = { currentBubblePos },
                onTap = onUnitToggle,
                onDragStart = {
                    onHighlightChanged(true)
                    onLongPress()
                    onDragStart()
                },
                onDragEnd = {
                    onHighlightChanged(false)
                    onDragEnd()
                },
                onMove = onPositionChanged
            ),
        contentAlignment = Alignment.Center
    ) {
        SpeakBubbleText(text = formatTemperature(temperature, unit))
    }
}

@Composable
private fun SpeakBubbleText(text: String) {
    Text(
        text = text,
        style = TextStyle(
            color = ComposeColor.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        ),
        modifier = Modifier.padding(bottom = 3.dp)
    )
}

/** Temperature value in the requested unit, rendered as e.g. `"25.50C"`. */
private fun formatTemperature(tempVal: Float, unit: String): String {
    val displayTemp = if (unit == "F") tempVal * 9.0f / 5.0f + 32.0f else tempVal
    return "%.2f%s".format(displayTemp, unit)
}

// ============================================================================
// Right-hand lamp toggle buttons
// ============================================================================

@Composable
private fun BoxScope.LampToggleColumn(
    count: Int,
    lampStates: List<Boolean>,
    onLampToggle: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .padding(end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (i in 0 until count) {
            LampToggleButton(
                index = i,
                isLampOn = lampStates.getOrNull(i) == true,
                onClick = { onLampToggle(i) }
            )
        }
    }
}

@Composable
private fun LampToggleButton(index: Int, isLampOn: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = lampButtonColors(isLampOn = isLampOn)
    ) {
        LampButtonText(index = index)
    }
}

@Composable
private fun lampButtonColors(isLampOn: Boolean) = ButtonDefaults.buttonColors(
    containerColor = if (isLampOn) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    },
    contentColor = if (isLampOn) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
)

@Composable
private fun LampButtonText(index: Int) {
    Text(
        text = "Lamp ${index + 1}",
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp
    )
}

// ============================================================================
// Modifier builders
// ============================================================================

/** Full-size backdrop: the house floorplan image painted at 70% alpha. */
@Composable
private fun floorplanBackgroundModifier(): Modifier = Modifier
    .fillMaxSize()
    .paint(
        painter = painterResource(id = R.drawable.ourhouse2),
        contentScale = ContentScale.FillBounds,
        alpha = 0.7f
    )

/** Places a floorplan icon at [position], sizes it, and paints the drag highlight. */
private fun Modifier.positionedIconModifier(
    position: Offset,
    width: Dp,
    height: Dp,
    isHighlighted: Boolean
): Modifier = this
    .offset { IntOffset(position.x.roundToInt(), position.y.roundToInt()) }
    .size(width = width, height = height)
    .background(
        color = if (isHighlighted) DragHighlightColor.copy(alpha = 0.6f) else ComposeColor.Transparent,
        shape = RoundedCornerShape(4.dp)
    )

/** Orange speech-bubble skin drawn under the temperature text. */
@Composable
private fun Modifier.speakBubbleSkinModifier(): Modifier = this.paint(
    painter = painterResource(id = R.drawable.speech_bubble_l_orange),
    contentScale = ContentScale.FillBounds
)

/** Shared gesture plumbing: tap to toggle, long-press-drag to reposition. */
private fun Modifier.tapAndDragModifier(
    key: Any,
    currentPos: () -> Offset,
    onTap: () -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onMove: (Offset) -> Unit
): Modifier = this
    .pointerInput(key) {
        detectTapGestures(
            onTap = { onTap() }
        )
    }
    .pointerInput(key) {
        var currentX = 0f
        var currentY = 0f
        detectDragGesturesAfterLongPress(
            onDragStart = {
                currentX = currentPos().x
                currentY = currentPos().y
                onDragStart()
            },
            onDragEnd = onDragEnd,
            onDragCancel = onDragEnd,
            onDrag = { change, dragAmount ->
                change.consume()
                currentX += dragAmount.x
                currentY += dragAmount.y
                onMove(Offset(currentX, currentY))
            }
        )
    }
