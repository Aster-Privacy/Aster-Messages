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
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaGridAndSniffTest {
    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

    private fun raw(text: String): ByteArray = text.toByteArray(Charsets.ISO_8859_1)

    private fun ascii(text: String): ByteArray = raw(text) + ByteArray(32)

    private fun box(brand: String): ByteArray = bytes(0, 0, 0, 0x18) + ascii("ftyp$brand")

    @Test
    fun grid_plans_one_to_four_without_overflow() {
        assertEquals(media_grid_plan(1, 0, 1f, -1), plan_media_grid(1))
        assertEquals(media_grid_plan(2, 0, 2f, -1), plan_media_grid(2))
        assertEquals(media_grid_plan(3, 0, 1.5f, -1), plan_media_grid(3))
        assertEquals(media_grid_plan(4, 0, 1f, -1), plan_media_grid(4))
    }

    @Test
    fun grid_overflow_opens_first_hidden_item() {
        val plan = plan_media_grid(9)
        assertEquals(4, plan.shown)
        assertEquals(5, plan.overflow)
        assertEquals(4, grid_tile_target(plan, 3))
        assertEquals(2, grid_tile_target(plan, 2))
    }

    @Test
    fun grid_last_tile_targets_itself_without_overflow() {
        assertEquals(3, grid_tile_target(plan_media_grid(4), 3))
    }

    @Test
    fun viewer_start_falls_back_to_first() {
        assertEquals(2, viewer_start_index(listOf("a", "b", "c"), "c"))
        assertEquals(0, viewer_start_index(listOf("a"), "z"))
    }

    @Test
    fun sniffs_images_from_bytes() {
        assertEquals(sniffed_media.jpeg, sniff_media(bytes(0xFF, 0xD8, 0xFF, 0xE0)))
        assertEquals(sniffed_media.png, sniff_media(bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)))
        assertEquals(sniffed_media.gif, sniff_media(ascii("GIF89a")))
        assertEquals(sniffed_media.webp, sniff_media(raw("RIFF") + bytes(0, 0, 0, 0) + ascii("WEBPVP8 ")))
        assertEquals(sniffed_media.heif, sniff_media(box("heic")))
        assertEquals(sniffed_media.mp4, sniff_media(box("isom")))
    }

    @Test
    fun refuses_markup_and_unknown_bytes() {
        val svg = sniff_media(ascii("  <svg width=\"1\">"))
        assertEquals(sniffed_media.markup, svg)
        assertFalse(svg.is_image || svg.is_video)
        assertEquals(sniffed_media.unknown, sniff_media(bytes(0x00, 0x01, 0x02, 0x03)))
        assertEquals(sniffed_media.unknown, sniff_media(bytes(0xFF)))
    }

    @Test
    fun large_phone_photos_open_and_full_canvas_formats_have_a_lower_limit() {
        val lossy = raw("RIFF") + bytes(0, 0, 0, 0) + ascii("WEBPVP8 ")
        val lossless = raw("RIFF") + bytes(0, 0, 0, 0) + ascii("WEBPVP8L")
        val none = ByteArray(0)
        assertTrue(is_decode_allowed(sniffed_media.jpeg, none, 16_320, 12_240))
        assertTrue(is_decode_allowed(sniffed_media.heif, none, 16_320, 12_240))
        assertTrue(is_decode_allowed(sniffed_media.avif, none, 8_160, 6_120))
        assertTrue(is_decode_allowed(sniffed_media.gif, none, 480, 480))
        assertTrue(is_decode_allowed(sniffed_media.webp, lossless, 4_000, 3_000))
        assertFalse(is_decode_allowed(sniffed_media.gif, none, 20_000, 20_000))
        assertFalse(is_decode_allowed(sniffed_media.webp, lossless, 16_383, 16_383))
        assertTrue(is_decode_allowed(sniffed_media.webp, lossy, 16_000, 12_000))
        assertFalse(is_decode_allowed(sniffed_media.png, none, 60_000, 60_000))
    }

    @Test
    fun detects_animated_webp_flag() {
        val header = raw("RIFF") + bytes(0, 0, 0, 0) + ascii("WEBPVP8X")
        assertFalse(is_animated_webp(header))
        header[20] = 0x02
        assertTrue(is_animated_webp(header))
        assertTrue(is_animated_kind(sniffed_media.gif, ByteArray(0)))
    }
}
