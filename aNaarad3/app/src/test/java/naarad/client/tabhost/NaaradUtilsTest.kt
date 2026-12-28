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

import org.junit.Assert.assertEquals
import org.junit.Test

class NaaradUtilsTest {

    @Test
    fun testParseHmsToSeconds_Days() {
        val result = NaaradUtils.parseHmsToSeconds("2d")
        assertEquals(172800.0, result, 0.001)
    }

    @Test
    fun testParseHmsToSeconds_OneDay() {
        val result = NaaradUtils.parseHmsToSeconds("1d")
        assertEquals(86400.0, result, 0.001)
    }

    @Test
    fun testParseHmsToSeconds_Hours() {
        val result = NaaradUtils.parseHmsToSeconds("12h")
        assertEquals(43200.0, result, 0.001)
    }

    @Test
    fun testParseHmsToSeconds_Minutes() {
        val result = NaaradUtils.parseHmsToSeconds("30m")
        assertEquals(1800.0, result, 0.001)
    }

    @Test
    fun testParseHmsToSeconds_Seconds() {
        val result = NaaradUtils.parseHmsToSeconds("45s")
        assertEquals(45.0, result, 0.001)
    }

    @Test
    fun testParseHmsToSeconds_RawNumberFallback() {
        val result = NaaradUtils.parseHmsToSeconds("120")
        assertEquals(120.0, result, 0.001)
    }

    @Test
    fun testParseHmsToSeconds_Empty() {
        val result = NaaradUtils.parseHmsToSeconds("")
        assertEquals(0.0, result, 0.001)
    }
}
