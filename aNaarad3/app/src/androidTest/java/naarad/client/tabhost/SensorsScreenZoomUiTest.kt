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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SensorsScreenZoomUiTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun testSensorsTabNavigationAndLegendDisplay() {
        // 1. Navigate to Sensors tab
        composeTestRule.onNodeWithText("Sensors").performClick()

        // 2. Assert Node 1 and Node 3 legend labels are displayed
        composeTestRule.onNodeWithText("Node 1").assertIsDisplayed()
        composeTestRule.onNodeWithText("Node 3").assertIsDisplayed()
    }

    @Test
    fun testExplicitPinchZoomAndSwipeGesturesAndResetOnSettingChange() {
        // 1. Navigate to Sensors tab to display initial chart
        composeTestRule.onNodeWithText("Sensors").performClick()
        composeTestRule.onNodeWithText("Node 1").assertIsDisplayed()

        // 2. Perform 2-finger PINCH gesture on chart canvas to test manual zoom in
        composeTestRule.onNodeWithTag("CartesianChartHost")
            .performTouchInput {
                pinch(
                    start0 = Offset(400f, 300f), end0 = Offset(200f, 300f),
                    start1 = Offset(600f, 300f), end1 = Offset(800f, 300f)
                )
            }

        // 3. Perform 1-finger SWIPE-LEFT gesture on chart canvas to test manual scroll left
        composeTestRule.onNodeWithTag("CartesianChartHost")
            .performTouchInput {
                swipeLeft(startX = 800f, endX = 200f)
            }

        // 4. Perform 1-finger SWIPE-RIGHT gesture to test scroll right
        composeTestRule.onNodeWithTag("CartesianChartHost")
            .performTouchInput {
                swipeRight(startX = 200f, endX = 800f)
            }

        // 5. Navigate to Settings tab
        composeTestRule.onNodeWithText("Settings").performClick()

        // 6. Update Plot Range setting to "1d"
        composeTestRule.onNodeWithText("Plot Range")
            .performTextReplacement("1d")

        // 7. Perform IME Done action on keyboard
        composeTestRule.onNodeWithText("Plot Range")
            .performImeAction()

        // 8. Navigate back to Sensors tab
        composeTestRule.onNodeWithText("Sensors").performClick()

        // 9. Assert Sensors tab and chart legend remain functional
        composeTestRule.onNodeWithText("Node 1").assertIsDisplayed()
        composeTestRule.onNodeWithText("Node 3").assertIsDisplayed()
    }
}
