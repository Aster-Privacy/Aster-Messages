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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageSizingTest {
    @Test
    fun long_edge_never_exceeds_cap_or_source() {
        assertEquals(800, ImageSizing.start_long_edge(800, 600, 10_000_000))
        assertEquals(ImageSizing.max_long_edge, ImageSizing.start_long_edge(4000, 3000, 10_000_000))
    }

    @Test
    fun small_budget_shrinks_long_edge() {
        val budget = 100 * 1024
        val edge = ImageSizing.start_long_edge(4000, 3000, budget)
        assertTrue(edge < ImageSizing.max_long_edge)
        assertTrue(edge >= ImageSizing.min_long_edge)
        val short = edge * 3 / 4
        assertTrue(edge.toFloat() * short * ImageSizing.bytes_per_pixel_estimate <= budget * 1.05f)
    }

    @Test
    fun sample_size_is_power_of_two_above_target() {
        assertEquals(1, ImageSizing.sample_size(1000, 800, 1600))
        assertEquals(2, ImageSizing.sample_size(4000, 3000, 1600))
        assertEquals(4, ImageSizing.sample_size(8000, 6000, 1600))
        assertTrue(8000 / ImageSizing.sample_size(8000, 6000, 1600) >= 1600)
    }

    @Test
    fun scaled_size_keeps_aspect_ratio() {
        assertEquals(1600 to 1200, ImageSizing.scaled_size(4000, 3000, 1600))
        assertEquals(1200 to 1600, ImageSizing.scaled_size(3000, 4000, 1600))
        assertEquals(500 to 400, ImageSizing.scaled_size(500, 400, 1600))
    }

    @Test
    fun shrink_stops_at_minimum() {
        assertEquals(1200, ImageSizing.next_long_edge(1600))
        assertNull(ImageSizing.next_long_edge(ImageSizing.min_long_edge))
    }

    @Test
    fun budget_splits_between_images() {
        val one = ImageSizing.per_image_budget(300 * 1024, 1000, 1)
        val two = ImageSizing.per_image_budget(300 * 1024, 1000, 2)
        assertEquals(300 * 1024 - ImageSizing.header_overhead - 1000, one)
        assertEquals(one / 2, two)
        assertEquals(ImageSizing.per_image_budget(ImageSizing.default_carrier_bytes, 0, 1), ImageSizing.per_image_budget(0, 0, 1))
        assertEquals(0, ImageSizing.per_image_budget(1000, 5000, 1))
    }

    @Test
    fun fits_rejects_empty_and_oversized() {
        assertTrue(ImageSizing.fits(100, 100))
        assertFalse(ImageSizing.fits(101, 100))
        assertFalse(ImageSizing.fits(0, 100))
    }

    @Test
    fun exif_orientation_maps_to_rotation() {
        assertTrue(ImageSizing.orientation_op(1).is_identity)
        assertTrue(ImageSizing.orientation_op(0).is_identity)
        assertEquals(90, ImageSizing.orientation_op(6).degrees)
        assertTrue(ImageSizing.orientation_op(6).swaps_axes)
        assertEquals(180, ImageSizing.orientation_op(3).degrees)
        assertFalse(ImageSizing.orientation_op(3).swaps_axes)
        assertEquals(270, ImageSizing.orientation_op(8).degrees)
        assertTrue(ImageSizing.orientation_op(2).flip_horizontal)
        assertTrue(ImageSizing.orientation_op(4).flip_vertical)
    }
}
