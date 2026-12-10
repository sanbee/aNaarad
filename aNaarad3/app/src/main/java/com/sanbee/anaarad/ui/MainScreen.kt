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

package com.sanbee.anaarad.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.sanbee.anaarad.control.ControlScreen
import com.sanbee.anaarad.control.ControlViewModel
import com.sanbee.anaarad.NaaradApp
import com.sanbee.anaarad.sensors.SensorsScreen
import com.sanbee.anaarad.sensors.SensorsViewModel
import com.sanbee.anaarad.settings.SettingsScreen
import com.sanbee.anaarad.settings.SettingsViewModel
import com.sanbee.anaarad.theme.NaaradTheme

@Composable
fun MainScreen(
    mainViewModel: MainViewModel,
    controlViewModel: ControlViewModel,
    sensorsViewModel: SensorsViewModel,
    settingsViewModel: SettingsViewModel
) {
    val mainUiState by mainViewModel.uiState.collectAsStateWithLifecycle()
    val controlUiState by controlViewModel.uiState.collectAsStateWithLifecycle()
    val sensorsUiState by sensorsViewModel.uiState.collectAsStateWithLifecycle()
    val settingsUiState by settingsViewModel.uiState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val app = context.applicationContext as? NaaradApp
    val focusManager = LocalFocusManager.current

    val activity = context as? Activity
    LaunchedEffect(settingsUiState.orientationMode) {
        activity?.requestedOrientation = when (settingsUiState.orientationMode) {
            0 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            1 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val systemDark = isSystemInDarkTheme()
    val isDark = when (mainUiState.themeMode) {
        1 -> false
        2 -> true
        else -> systemDark
    }

    LaunchedEffect(Unit) {
        focusManager.clearFocus()
    }

    NaaradTheme(
        darkTheme = isDark,
        dynamicColor = mainUiState.dynamicColor
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
            val coroutineScope = rememberCoroutineScope()

            LaunchedEffect(pagerState.currentPage) {
                focusManager.clearFocus()
                mainViewModel.selectTab(pagerState.currentPage)
            }

            Column(modifier = Modifier.fillMaxSize()) {
                val tabTitles = listOf(
                    "🎛️" to "Controls",
                    "📈" to "Sensors",
                    "⚙️" to "Settings"
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .background(if (isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC)),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .width(250.dp)
                            .fillMaxHeight(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        tabTitles.forEachIndexed { index, (icon, label) ->
                            val isSelected = pagerState.currentPage == index
                            val isSensorsTab = (index == 1)
                            val activeColor = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                            val targetColor = if (isSensorsTab && mainUiState.isSensorsBlinking) {
                                Color.Green
                            } else if (isSelected) {
                                activeColor
                            } else {
                                activeColor.copy(alpha = 0.5f)
                            }

                            val textColor by animateColorAsState(
                                targetValue = targetColor,
                                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                                label = "TabBlinkAnimation"
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable {
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(index)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = icon,
                                        fontSize = 11.sp,
                                        lineHeight = 11.sp
                                    )
                                    Text(
                                        text = label,
                                        color = textColor,
                                        fontSize = 10.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        lineHeight = 10.sp
                                    )
                                }

                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .height(2.dp)
                                            .background(Color(0xFF06B6D4))
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 2,
                    userScrollEnabled = app?.swipeState ?: true,
                    modifier = Modifier.fillMaxSize().weight(1f)
                ) { page ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .focusProperties { canFocus = pagerState.currentPage == page }
                    ) {
                        when (page) {
                            0 -> ControlScreen(
                                uiState = controlUiState,
                                onLampToggle = { index -> controlViewModel.toggleLamp(index) },
                                onBubbleUnitToggle = { nodeid -> controlViewModel.toggleBubbleUnit(nodeid) },
                                onBulbPositionChanged = { index, newPos -> controlViewModel.updateBulbPosition(index, newPos) },
                                onBubblePositionChanged = { index, newPos -> controlViewModel.updateBubblePosition(index, newPos) },
                                onDragStart = { app?.swipeState = false },
                                onDragEnd = { app?.swipeState = true },
                                onLongPress = {}
                            )
                            1 -> SensorsScreen(
                                sensorsViewModel = sensorsViewModel,
                                modifier = Modifier.fillMaxSize()
                            )
                            2 -> SettingsScreen(
                                uiState = settingsUiState,
                                onThemeModeChanged = { mode -> settingsViewModel.updateThemeMode(mode) },
                                onDynamicColorChanged = { enabled -> settingsViewModel.updateDynamicColor(enabled) },
                                onOrientationModeChanged = { mode -> settingsViewModel.updateOrientationMode(mode) },
                                onServerNameChanged = { name -> settingsViewModel.updateServerName(name) },
                                onServerPortChanged = { portStr -> settingsViewModel.updateServerPort(portStr) },
                                onPingTimeoutChanged = { value -> settingsViewModel.updatePingTimeout(value) },
                                onPlotTimerangeChanged = { value -> settingsViewModel.updatePlotTimerange(value) },
                                onReSyncTimescaleChanged = { value -> settingsViewModel.updateReSyncTimescale(value) },
                                onWifiControlChanged = { enabled -> settingsViewModel.updateWifiControl(enabled) },
                                onWakeControlChanged = { enabled -> settingsViewModel.updateWakeControl(enabled) },
                                onSaveSettings = { name, portStr, pingTO, plotRange, reSyncScale, wifiOn, wakeOn ->
                                    settingsViewModel.saveSettings(name, portStr, pingTO, plotRange, reSyncScale, wifiOn, wakeOn)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
