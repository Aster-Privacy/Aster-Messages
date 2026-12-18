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

package org.astermail.messages.sms.ui.components

import coil.decode.DecodeUtils
import coil.size.Scale
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaDecodeScaleTest {
    @Test
    fun ordinary_photos_fill_their_frame() {
        assertEquals(Scale.FILL, media_decode_scale(4f / 3f, 4f / 3f))
        assertEquals(Scale.FILL, media_decode_scale(3f / 4f, 1f))
    }

    @Test
    fun extreme_shapes_fit_inside_the_frame_instead_of_growing_past_it() {
        assertEquals(Scale.FIT, media_decode_scale(1f / 50_000f, 0.7f))
        assertEquals(Scale.FIT, media_decode_scale(100_000f, 2f))
        assertEquals(Scale.FIT, media_decode_scale(30f, 1f))
    }

    private fun preview_multiplier(width: Int, height: Int): Double {
        val edge = preview_decode_edge(200)
        return DecodeUtils.computeSizeMultiplier(width, height, edge, edge, preview_decode_scale)
    }

    @Test
    fun composer_previews_never_decode_past_the_frame() {
        assertEquals(400.0, 10_000 * preview_multiplier(10, 10_000), 0.5)
        assertEquals(400.0, 4_000 * preview_multiplier(4_000, 3_000), 0.5)
    }

    @Test
    fun unknown_shapes_fit_inside_the_frame() {
        assertEquals(Scale.FIT, media_decode_scale(null, 1f))
        assertEquals(Scale.FIT, media_decode_scale(Float.NaN, 1f))
        assertEquals(Scale.FIT, media_decode_scale(0f, 1f))
    }
}
