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


package org.astermail.messages.sms.ui.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaMathTest {
    @Test
    fun sample_size_keeps_small_images_whole() {
        assertEquals(1, sample_size_for(800, 600, 2048, 8_000_000L))
    }

    @Test
    fun sample_size_halves_until_under_dimension() {
        assertEquals(4, sample_size_for(8000, 6000, 2048, 100_000_000L))
    }

    @Test
    fun sample_size_respects_pixel_cap() {
        val sample = sample_size_for(4000, 4000, 10_000, 4_000_000L)
        assertEquals(2, sample)
        assertTrue((4000 / sample).toLong() * (4000 / sample) <= 4_000_000L)
    }

    @Test
    fun sample_size_handles_bad_input() {
        assertEquals(1, sample_size_for(0, 100, 2048, 1L))
        assertEquals(1, sample_size_for(-5, -5, 2048, 1L))
    }

    @Test
    fun sample_size_stops_on_huge_headers() {
        assertTrue(sample_size_for(Int.MAX_VALUE, Int.MAX_VALUE, 1, 1L) <= 1 shl 14)
    }

    @Test
    fun exif_orientation_maps_to_rotation() {
        assertEquals(0, exif_rotation(1))
        assertEquals(90, exif_rotation(6))
        assertEquals(180, exif_rotation(3))
        assertEquals(270, exif_rotation(8))
        assertTrue(exif_flipped(2))
        assertFalse(exif_flipped(6))
    }

    @Test
    fun oriented_size_swaps_on_quarter_turns() {
        assertEquals(300 to 400, oriented_size(400, 300, 90))
        assertEquals(400 to 300, oriented_size(400, 300, 180))
    }

    @Test
    fun oriented_box_maps_back_inside_raw_bounds() {
        val box = int_box(10, 20, 110, 70)
        listOf(0, 90, 180, 270).forEach { rotation ->
            val (oriented_w, oriented_h) = oriented_size(400, 300, rotation)
            assertTrue(box.right <= oriented_w && box.bottom <= oriented_h)
            val raw = oriented_to_raw(box, rotation, 400, 300)
            assertTrue(raw.left >= 0 && raw.top >= 0 && raw.right <= 400 && raw.bottom <= 300)
            assertEquals(box.width * box.height, raw.width * raw.height)
        }
    }

    @Test
    fun fit_size_letterboxes() {
        assertEquals(1000f to 500f, fit_size(2000f, 1000f, 1000f, 2000f))
        assertEquals(0f to 0f, fit_size(0f, 10f, 10f, 10f))
    }

    @Test
    fun pan_bound_is_zero_when_content_fits() {
        assertEquals(0f, pan_bound(500f, 1000f, 1f))
        assertEquals(250f, pan_bound(500f, 500f, 2f))
    }

    @Test
    fun rubber_scale_resists_past_limits() {
        val over = rubber_scale(zoom_max, 2f, zoom_min, zoom_max)
        assertTrue(over > zoom_max && over < zoom_max * 2f)
        assertTrue(rubber_scale(1f, 0.01f, zoom_min, zoom_max) >= zoom_min * 0.5f)
        assertEquals(2f, rubber_scale(1f, 2f, zoom_min, zoom_max))
    }

    @Test
    fun tile_sample_is_power_of_two() {
        assertEquals(1, tile_sample_for(1000, 1000f))
        assertEquals(4, tile_sample_for(8000, 1500f))
        assertEquals(1, tile_sample_for(1000, 0f))
    }

    @Test
    fun tile_keys_are_unique_per_cell() {
        val keys = setOf(tile_key(1, 0, 0), tile_key(1, 1, 0), tile_key(1, 0, 1), tile_key(2, 0, 0))
        assertEquals(4, keys.size)
    }

    @Test
    fun plan_tiles_skips_when_base_is_sharp_enough() {
        assertNull(plan_tiles(2000, 1000, 1000f, 500f, 0f, 0f, 1000f, 2000f, 2000))
    }

    @Test
    fun plan_tiles_covers_only_the_visible_area() {
        val plan = plan_tiles(8000, 8000, 8000f, 8000f, -1000f, -1000f, 1000f, 1000f, 1024)
        assertNotNull(plan)
        plan!!
        assertEquals(1, plan.sample)
        assertTrue(plan.tiles.isNotEmpty())
        plan.tiles.forEach { tile ->
            assertTrue(tile.box.right > 1000 && tile.box.left < 2000)
            assertTrue(tile.box.bottom > 1000 && tile.box.top < 2000)
            assertTrue(tile.box.right <= 8000 && tile.box.bottom <= 8000)
        }
    }
}
