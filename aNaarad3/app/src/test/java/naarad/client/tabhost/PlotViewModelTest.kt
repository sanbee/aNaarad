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

import naarad.client.tabhost.ui.TelemetryDataPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlotViewModelTest {

    @Test
    fun testTelemetryDataPoint_CreationAndOrder() {
        val point1 = TelemetryDataPoint(-86400000.0, 20.5)
        val point2 = TelemetryDataPoint(0.0, 21.0)

        assertTrue(point1.x < point2.x)
        assertEquals(20.5, point1.y, 0.001)
        assertEquals(21.0, point2.y, 0.001)
    }

    @Test
    fun testTimeSpan_Calculation() {
        val points = mutableListOf(
            TelemetryDataPoint(-172800000.0, 19.0), // 2 days ago
            TelemetryDataPoint(-86400000.0, 20.0),  // 1 day ago
            TelemetryDataPoint(0.0, 21.0)           // now
        )

        val totalSpanMs = points.last().x - points.first().x
        assertEquals(172800000.0, totalSpanMs, 0.001) // 2 days in ms

        // Simulate pruning points older than 1 day (-86,400,000 ms)
        val minX = 0.0 - 86400000.0
        while (points.isNotEmpty() && points.first().x < minX) {
            points.removeAt(0)
        }

        assertEquals(2, points.size)
        val prunedSpanMs = points.last().x - points.first().x
        assertEquals(86400000.0, prunedSpanMs, 0.001) // 1 day in ms
    }
}
