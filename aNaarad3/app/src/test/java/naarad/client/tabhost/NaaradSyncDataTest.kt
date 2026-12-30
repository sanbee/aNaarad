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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NaaradSyncDataTest {

    @Test
    fun testMultiNodeMinimumTime_Calculation() {
        val tNode1 = 1718300000000L // Node 1 timestamp (newer)
        val tNode3 = 1718200000000L // Node 3 timestamp (older)

        val times = listOf(tNode1, tNode3)
        var minLatestTimeMs = Long.MAX_VALUE
        for (t in times) {
            if (t in 1L..<minLatestTimeMs) {
                minLatestTimeMs = t
            }
        }

        assertEquals(tNode3, minLatestTimeMs)
    }

    @Test
    fun testMultiNodeMinimumTime_IgnoresZeroOrUninitialized() {
        val tNode1 = 1718300000000L
        val tNode3Uninitialized = 0L // Uninitialized node

        val times = listOf(tNode1, tNode3Uninitialized)
        var minLastPlotTimeMs = Long.MAX_VALUE
        for (t in times) {
            if (t in 1L..<minLastPlotTimeMs) {
                minLastPlotTimeMs = t
            }
        }

        val lastPlotTimeMs = if (minLastPlotTimeMs < Long.MAX_VALUE) minLastPlotTimeMs else 0L
        assertEquals(tNode1, lastPlotTimeMs) // Correctly ignores 0L
    }

    @Test
    fun testResyncNeeded_GapThresholdEvaluation() {
        val latestTimeMs = 1718300000000L
        val lastPlotTimeMsNormal = 1718299940000L // 60 seconds ago (Normal ping)
        val resyncTimescaleMs = 1800000L // 30 minutes in ms

        val normalDiffMs = latestTimeMs - lastPlotTimeMsNormal
        val resyncNeededNormal = (lastPlotTimeMsNormal > 0L && normalDiffMs > resyncTimescaleMs)
        assertFalse(resyncNeededNormal) // False during normal pings

        val lastPlotTimeMsGap = 1718295000000L // 50 minutes ago (Large gap)
        val gapDiffMs = latestTimeMs - lastPlotTimeMsGap
        val resyncNeededGap = (lastPlotTimeMsGap > 0L && gapDiffMs > resyncTimescaleMs)
        assertTrue(resyncNeededGap) // True when gap > 30 min
    }

    @Test
    fun testOldHistoryExtraction_RangeBoundaries() {
        val firstPlotTimeMs = 1718200000000L // 24 hours ago (oldest in RAM)
        val targetTimerangeMs = 172800000L // 48 hours target
        val latestTimeMs = 1718286400000L
        val minTargetTimeMs = latestTimeMs - targetTimerangeMs // 48 hours ago

        // Mock historical packet timestamps
        val pkt1 = 1718120000000L // 46 hours ago (within 48h target window) -> INCLUDED
        val pkt2 = 1718150000000L // 36 hours ago (within 48h target window) -> INCLUDED
        val pkt3 = 1718220000000L // 18 hours ago (newer than firstPlotTimeMs 24h) -> EXCLUDED

        val pkts = listOf(pkt1, pkt2, pkt3)
        val extracted = pkts.filter { t ->
            t < firstPlotTimeMs && (minTargetTimeMs <= 0L || t >= minTargetTimeMs)
        }

        assertEquals(2, extracted.size)
        assertEquals(pkt1, extracted[0])
        assertEquals(pkt2, extracted[1])
        assertFalse(extracted.contains(pkt3))
    }
}
