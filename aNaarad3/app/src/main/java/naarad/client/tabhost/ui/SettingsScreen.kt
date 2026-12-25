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

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import naarad.client.tabhost.NaaradUtils

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onThemeModeChanged: (Int) -> Unit = {},
    onDynamicColorChanged: (Boolean) -> Unit = {},
    onOrientationModeChanged: (Int) -> Unit = {},
    onServerNameChanged: (String) -> Unit = {},
    onServerPortChanged: (String) -> Unit = {},
    onPingTimeoutChanged: (String) -> Unit = {},
    onPlotTimerangeChanged: (String) -> Unit = {},
    onReSyncTimescaleChanged: (String) -> Unit = {},
    onWifiControlChanged: (Boolean) -> Unit = {},
    onWakeControlChanged: (Boolean) -> Unit = {},
    onOfflineThresholdChanged: (String) -> Unit = {},
    onWakeupGracePeriodChanged: (String) -> Unit = {},
    onSaveSettings: (String, String, String, String, String, Boolean, Boolean) -> Unit = { _, _, _, _, _, _, _ -> }
) {
    var serverName by remember(uiState.serverName) { mutableStateOf(uiState.serverName) }
    var serverPort by remember(uiState.serverPort) { mutableStateOf(uiState.serverPort) }
    var pingTimeout by remember(uiState.pingTimeout) { mutableStateOf(uiState.pingTimeout) }
    var plotTimerange by remember(uiState.plotTimerange) { mutableStateOf(uiState.plotTimerange) }
    var reSyncTimescale by remember(uiState.reSyncTimescale) { mutableStateOf(uiState.reSyncTimescale) }
    var offlineThreshold by remember(uiState.offlineThreshold) { mutableStateOf(uiState.offlineThreshold) }
    var wakeupGracePeriod by remember(uiState.wakeupGracePeriod) { mutableStateOf(uiState.wakeupGracePeriod) }
    var wifiControl by remember(uiState.wifiControl) { mutableStateOf(uiState.wifiControl) }
    var wakeControl by remember(uiState.wakeControl) { mutableStateOf(uiState.wakeControl) }

    val keyboardController = LocalSoftwareKeyboardController.current
    val configuration = LocalConfiguration.current
    val isAndroid12Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val extraScrollSpace = (configuration.screenHeightDp / 2).dp

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Helper function to check if input is a complete time unit string (ends with d, h, m, or s)
            fun isCompleteDhmsString(input: String): Boolean {
                val trimmed = input.trim()
                if (trimmed.isEmpty()) return false
                val lastChar = trimmed.last()
                return lastChar.equals('d', ignoreCase = true) ||
                       lastChar.equals('h', ignoreCase = true) ||
                       lastChar.equals('m', ignoreCase = true) ||
                       lastChar.equals('s', ignoreCase = true)
            }

            // Compact Time Configuration Entry Boxes (First item in Settings)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = pingTimeout,
                    onValueChange = { newValue ->
                        pingTimeout = newValue
                    },
                    label = { Text("Ping Timeout") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        keyboardController?.hide()
                        val sec = NaaradUtils.parseHmsToSeconds(pingTimeout)
                        if (sec > 0.0) {
                            onPingTimeoutChanged(pingTimeout)
                        }
                    })
                )

                OutlinedTextField(
                    value = plotTimerange,
                    onValueChange = { newValue ->
                        plotTimerange = newValue
                    },
                    label = { Text("Plot Range") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        keyboardController?.hide()
                        val sec = NaaradUtils.parseHmsToSeconds(plotTimerange)
                        if (sec > 0.0) {
                            onPlotTimerangeChanged(plotTimerange)
                        }
                    })
                )

                OutlinedTextField(
                    value = reSyncTimescale,
                    onValueChange = { newValue ->
                        reSyncTimescale = newValue
                    },
                    label = { Text("ReSync Scale") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        keyboardController?.hide()
                        val sec = NaaradUtils.parseHmsToSeconds(reSyncTimescale)
                        if (sec > 0.0) {
                            onReSyncTimescaleChanged(reSyncTimescale)
                        }
                    })
                )
            }

            // Theme Mode & Material You Settings Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Theme & Appearance",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    // Theme Mode Selector Chips
                    Text(
                        text = "Theme Mode",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val options = listOf("System", "Light", "Dark")
                        options.forEachIndexed { index, label ->
                            FilterChip(
                                selected = uiState.themeMode == index,
                                onClick = { onThemeModeChanged(index) },
                                label = { Text(label) }
                            )
                        }
                    }

                    // Material You Dynamic Color Switch (Android 12+)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Material You Dynamic Colors",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isAndroid12Plus) "Use Android 12+ wallpaper color scheme" else "Requires Android 12+",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.dynamicColor && isAndroid12Plus,
                            onCheckedChange = { enabled -> onDynamicColorChanged(enabled) },
                            enabled = isAndroid12Plus
                        )
                    }
                }
            }

            // Server Connection Card
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = serverName,
                    onValueChange = { newValue ->
                        serverName = newValue
                        if (newValue.trim().isNotEmpty()) {
                            onServerNameChanged(newValue)
                        }
                    },
                    label = { Text("Server IP") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = serverPort,
                    onValueChange = { newValue ->
                        serverPort = newValue
                        val port = newValue.trim().toIntOrNull()
                        if (port != null && port > 0) {
                            onServerPortChanged(newValue)
                        }
                    },
                    label = { Text("Port") },
                    modifier = Modifier.weight(0.6f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                Button(
                    onClick = {
                        onSaveSettings(
                            serverName,
                            serverPort,
                            pingTimeout,
                            plotTimerange,
                            reSyncTimescale,
                            wifiControl,
                            wakeControl
                        )
                    }
                ) {
                    Text("Set")
                }
            }

            // Screen Orientation Card (Below Server IP)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Screen Orientation",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val options = listOf("Landscape", "Portrait", "Device")
                        options.forEachIndexed { index, label ->
                            FilterChip(
                                selected = uiState.orientationMode == index,
                                onClick = { onOrientationModeChanged(index) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            // Controls & Wakelock Checkboxes
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Checkbox(
                    checked = wifiControl,
                    onCheckedChange = {
                        wifiControl = it
                        onWifiControlChanged(it)
                    }
                )
                Text(
                    text = "Turn wifi on/off?",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Checkbox(
                    checked = wakeControl,
                    onCheckedChange = {
                        wakeControl = it
                        onWakeControlChanged(it)
                    }
                )
                Text(
                    text = "Keep CPU + WiFi on in the background?",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Offline Detection & Wakeup Grace Period (First-Class Time Configuration Entry Boxes)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = offlineThreshold,
                    onValueChange = { newValue ->
                        offlineThreshold = newValue
                    },
                    label = { Text("Offline Threshold") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        keyboardController?.hide()
                        val sec = NaaradUtils.parseHmsToSeconds(offlineThreshold)
                        if (sec > 0.0) {
                            onOfflineThresholdChanged(offlineThreshold)
                        }
                    })
                )

                OutlinedTextField(
                    value = wakeupGracePeriod,
                    onValueChange = { newValue ->
                        wakeupGracePeriod = newValue
                    },
                    label = { Text("Wakeup Grace") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        keyboardController?.hide()
                        val sec = NaaradUtils.parseHmsToSeconds(wakeupGracePeriod)
                        if (sec > 0.0) {
                            onWakeupGracePeriodChanged(wakeupGracePeriod)
                        }
                    })
                )
            }

            // Bottom spacer providing extra scroll range so any item can be scrolled to the top
            Spacer(modifier = Modifier.height(extraScrollSpace))
        }
    }
}
