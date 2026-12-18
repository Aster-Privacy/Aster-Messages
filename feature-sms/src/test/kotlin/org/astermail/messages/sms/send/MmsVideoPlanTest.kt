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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsVideoPlanTest {
    private val one_mb = 1024 * 1024

    @Test
    fun thirty_second_video_fits_a_one_megabyte_limit_without_clipping() {
        val plan = MmsVideoCompressor.plan(30_000L, one_mb, 1080)
        assertNotNull(plan)
        assertNull(plan?.clip_ms)
        val total_bits = ((plan!!.video_bitrate + plan.audio_bitrate).toLong() * 30L)
        assertTrue(total_bits <= one_mb * 8L)
        assertEquals(360, plan.short_side)
    }

    @Test
    fun long_video_on_a_small_limit_is_clipped_to_fit() {
        val plan = MmsVideoCompressor.plan(30_000L, 300 * 1024, 1080)
        assertNotNull(plan?.clip_ms)
        val clip = plan!!.clip_ms!!
        assertTrue(clip in MmsVideoCompressor.min_clip_ms until 30_000L)
        assertEquals(MmsVideoCompressor.min_video_bitrate, plan.video_bitrate)
        val bits = (plan.video_bitrate + plan.audio_bitrate).toLong() * clip / 1000L
        assertTrue(bits <= 300L * 1024L * 8L)
    }

    @Test
    fun never_upscales_a_small_source() {
        val plan = MmsVideoCompressor.plan(5_000L, 4 * one_mb, 241)
        assertEquals(240, plan?.short_side)
    }

    @Test
    fun budget_too_small_for_any_clip_returns_null() {
        assertNull(MmsVideoCompressor.plan(30_000L, 20 * 1024, 1080))
        assertNull(MmsVideoCompressor.plan(30_000L, 0, 1080))
    }

    @Test
    fun lower_steps_reduce_the_bitrate() {
        val full = MmsVideoCompressor.plan(30_000L, one_mb, 1080)!!
        val reduced = MmsVideoCompressor.plan(30_000L, one_mb, 1080, 0.7)!!
        assertTrue(reduced.video_bitrate < full.video_bitrate)
    }
}
