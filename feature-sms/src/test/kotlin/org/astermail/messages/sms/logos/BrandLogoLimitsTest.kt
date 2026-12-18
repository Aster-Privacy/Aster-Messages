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

package org.astermail.messages.sms.logos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandLogoLimitsTest {
    private val max_pixels = 16L * 1024 * 1024

    @Test
    fun extreme_aspect_icons_are_rejected() {
        assertNull(logo_sample_size(65_536, 256, 256, max_pixels))
        assertNull(logo_sample_size(256, 65_536, 256, max_pixels))
        assertNull(logo_sample_size(2_048, 256, 256, max_pixels))
    }

    @Test
    fun sampled_icon_stays_small() {
        listOf(256 to 256, 1_024 to 256, 4_096 to 4_096, 4_096 to 1_024, 300 to 1_200).forEach { (width, height) ->
            val sample = logo_sample_size(width, height, 256, max_pixels)!!
            assertTrue("$width x $height", (width / sample).toLong() * (height / sample) <= 1024L * 1024)
        }
        assertEquals(16, logo_sample_size(4_096, 4_096, 256, max_pixels))
    }

    @Test
    fun invalid_or_huge_bounds_are_rejected() {
        assertNull(logo_sample_size(0, 256, 256, max_pixels))
        assertNull(logo_sample_size(8_192, 8_192, 256, max_pixels))
    }

    @Test
    fun disabling_invalidates_pending_work() {
        val generation = logo_generation()
        val token = generation.token()
        assertTrue(generation.is_current(token))
        generation.invalidate()
        assertFalse(generation.is_current(token))
        assertTrue(generation.is_current(generation.token()))
    }
}
