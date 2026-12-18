//
// Aster Communications Inc.
//
// Copyright (c) 2026 Aster Communications Inc.
//
// This file is part of this project.
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU Affero General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
// GNU Affero General Public License for more details.
//
// You should have received a copy of the GNU Affero General Public License
// along with this program. If not, see <https://www.gnu.org/licenses/>.
//

package org.astermail.messages.sms.send

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationFreshnessTest {
    private fun fix(accuracy: Float?) = LocationFix(1.0, 2.0, accuracy, 0L, "gps", true)

    @Test
    fun access_prefers_fine() {
        assertEquals(LocationAccess.precise, LocationFreshness.access(true, true))
        assertEquals(LocationAccess.approximate, LocationFreshness.access(false, true))
        assertEquals(LocationAccess.denied, LocationFreshness.access(false, false))
    }

    @Test
    fun stale_fixes_are_rejected() {
        val now = 100_000_000_000L
        val age = LocationFreshness.age_ms(now - 31_000_000_000L, now)
        assertEquals(31_000L, age)
        assertFalse(LocationFreshness.is_usable(age, 5f))
        assertTrue(LocationFreshness.is_usable(LocationFreshness.age_ms(now - 2_000_000_000L, now), 5f))
        assertFalse(LocationFreshness.is_usable(1_000L, Float.NaN))
        assertFalse(LocationFreshness.is_usable(1_000L, 0f))
    }

    @Test
    fun precise_tries_gps_first() {
        assertEquals(listOf("gps", "fused", "network"), LocationFreshness.providers(LocationAccess.precise, 34) { true })
        assertEquals(listOf("gps", "network"), LocationFreshness.providers(LocationAccess.precise, 30) { true })
        assertEquals(listOf("fused", "network"), LocationFreshness.providers(LocationAccess.approximate, 34) { true })
        assertTrue(LocationFreshness.providers(LocationAccess.denied, 34) { true }.isEmpty())
        assertEquals(listOf("network"), LocationFreshness.providers(LocationAccess.precise, 30) { it == "network" })
    }

    @Test
    fun accuracy_rounds_to_friendly_values() {
        assertEquals(4, LocationFreshness.round_accuracy(4.3f))
        assertEquals(15, LocationFreshness.round_accuracy(12f))
        assertEquals(250, LocationFreshness.round_accuracy(241f))
        assertEquals(1600, LocationFreshness.round_accuracy(1550f))
    }

    @Test
    fun better_keeps_the_tighter_fix() {
        val coarse = fix(800f)
        val fine = fix(12f)
        assertEquals(fine, LocationFreshness.better(coarse, fine))
        assertEquals(fine, LocationFreshness.better(fine, coarse))
        assertEquals(coarse, LocationFreshness.better(null, coarse))
    }

    @Test
    fun radius_grows_with_accuracy() {
        assertTrue(LocationText.radius_fraction(10f) < LocationText.radius_fraction(1000f))
        assertEquals(1f, LocationText.radius_fraction(null))
    }
}
