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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LongTextLayoutTest {
    @Test
    fun huge_bodies_are_cut_for_the_bubble() {
        val shown = bubble_display_text("a".repeat(500_000))
        assertTrue(shown.length <= max_bubble_chars + 1)
        assertTrue(shown.endsWith("\u2026"))
    }

    @Test
    fun thousands_of_line_breaks_are_cut_for_the_bubble() {
        val shown = bubble_display_text("x\n".repeat(5_000))
        assertTrue(shown.count { it == '\n' } < max_bubble_lines)
        assertTrue(shown.endsWith("\u2026"))
    }

    @Test
    fun normal_bodies_are_unchanged() {
        val body = "See you at 6\nBring the keys"
        assertEquals(body, bubble_display_text(body))
    }

    @Test
    fun cuts_never_split_an_emoji() {
        val body = "a".repeat(max_bubble_chars - 1) + "\uD83D\uDE00" + "b".repeat(10)
        val shown = bubble_display_text(body)
        assertTrue(!Character.isHighSurrogate(shown[shown.length - 2]))
    }

    @Test
    fun emoji_only_messages_lose_padding_lines() {
        assertEquals("\uD83D\uDE00 \uD83D\uDE00", emoji_display_text("\uD83D\uDE00" + "\n".repeat(10_000) + "\uD83D\uDE00"))
    }

    @Test
    fun long_joiner_runs_are_not_shown_as_large_emoji() {
        assertFalse(is_emoji_only("\uD83D\uDE00" + "\u200D".repeat(10_000)))
        assertFalse(is_emoji_only("\uD83D\uDE00" + "\uFE0F\u20E3".repeat(40)))
    }

    @Test
    fun five_family_emoji_stay_large() {
        val family = "\uD83D\uDC68\uD83C\uDFFD\u200D\uD83D\uDC69\uD83C\uDFFD\u200D\uD83D\uDC67\uD83C\uDFFD"
        assertTrue(is_emoji_only(family))
        assertTrue(is_emoji_only("\uD83D\uDE00".repeat(5)))
    }

    @Test
    fun the_menu_copy_of_a_tall_bubble_fits_the_screen() {
        assertEquals(2_000, menu_bubble_height(900_000f, 2_000))
        assertEquals(120, menu_bubble_height(120.4f, 2_000))
        assertEquals(0, menu_bubble_height(Float.NaN, 2_000))
    }
}
