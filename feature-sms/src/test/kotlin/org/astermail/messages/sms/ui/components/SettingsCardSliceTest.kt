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

import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsCardSliceTest {

    private val row_size = Size(width = 1000f, height = 150f)
    private val extend_px = 160f

    @Test
    fun every_slice_paints_only_inside_its_own_bounds() {
        settings_slice.entries.forEach { slice ->
            val paint = settings_slice_paint_rect(slice, row_size, extend_px)
            assertTrue("$slice paints above its row", paint.top >= 0f)
            assertTrue("$slice paints below its row", paint.bottom <= row_size.height)
            assertTrue("$slice paints left of its row", paint.left >= 0f)
            assertTrue("$slice paints right of its row", paint.right <= row_size.width)
        }
    }

    @Test
    fun every_slice_fills_its_whole_row() {
        settings_slice.entries.forEach { slice ->
            val paint = settings_slice_paint_rect(slice, row_size, extend_px)
            assertEquals(0f, paint.top, 0f)
            assertEquals(row_size.height, paint.bottom, 0f)
            assertEquals(row_size.width, paint.width, 0f)
        }
    }

    @Test
    fun stacked_rows_do_not_cover_each_other() {
        val slices = listOf(settings_slice.first, settings_slice.middle, settings_slice.middle, settings_slice.last)
        val painted = slices.mapIndexed { index, slice ->
            val offset = index * row_size.height
            val paint = settings_slice_paint_rect(slice, row_size, extend_px)
            (paint.top + offset)..(paint.bottom + offset)
        }
        painted.zipWithNext().forEach { (above, below) ->
            assertTrue("a row paints over the row above it", below.start >= above.endInclusive)
        }
    }

    @Test
    fun open_edges_extend_the_rounded_outline_past_the_row() {
        val outline = settings_slice_outline_rect(settings_slice.middle, row_size, extend_px)
        assertEquals(-extend_px, outline.top, 0f)
        assertEquals(row_size.height + extend_px, outline.bottom, 0f)
        val single = settings_slice_outline_rect(settings_slice.single, row_size, extend_px)
        assertEquals(0f, single.top, 0f)
        assertEquals(row_size.height, single.bottom, 0f)
    }
}
