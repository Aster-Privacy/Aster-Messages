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

package org.astermail.messages.sms.ui.composer

import org.astermail.messages.sms.emoji.delete_last_grapheme
import org.junit.Assert.assertEquals
import org.junit.Test

class ComposerTextEditTest {
    private val smile = "😀"
    private val thumbs_medium = "👍🏽"
    private val family = "👨‍👩‍👧‍👦"
    private val technologist = "👩🏽‍💻"
    private val flag_fr = "🇫🇷"
    private val flag_de = "🇩🇪"
    private val keycap = "1️⃣"
    private val heart = "❤️"
    private val scotland = "🏴󠁧󠁢󠁳󠁣󠁴󠁿"
    private val accented = "é"

    @Test
    fun insert_at_start_moves_cursor_after_insert() {
        val edit = insert_at_selection("hello", 0, 0, smile)
        assertEquals(smile + "hello", edit.text)
        assertEquals(smile.length, edit.cursor)
    }

    @Test
    fun insert_in_middle_keeps_surrounding_text() {
        val edit = insert_at_selection("ab", 1, 1, thumbs_medium)
        assertEquals("a" + thumbs_medium + "b", edit.text)
        assertEquals(1 + thumbs_medium.length, edit.cursor)
    }

    @Test
    fun insert_at_end_places_cursor_at_end() {
        val edit = insert_at_selection("hi ", 3, 3, family)
        assertEquals("hi " + family, edit.text)
        assertEquals(edit.text.length, edit.cursor)
    }

    @Test
    fun insert_replaces_selection_in_either_direction() {
        assertEquals(composer_edit("a" + smile + "d", 1 + smile.length), insert_at_selection("abcd", 1, 3, smile))
        assertEquals(composer_edit("a" + smile + "d", 1 + smile.length), insert_at_selection("abcd", 3, 1, smile))
    }

    @Test
    fun insert_never_splits_a_surrogate_pair() {
        val text = "a" + smile + "b"
        val edit = insert_at_selection(text, 2, 2, "x")
        assertEquals("ax" + smile + "b", edit.text)
        assertEquals(2, edit.cursor)
    }

    @Test
    fun insert_clamps_out_of_range_selection() {
        val edit = insert_at_selection("ab", 9, 12, "c")
        assertEquals("abc", edit.text)
        assertEquals(3, edit.cursor)
    }

    @Test
    fun backspace_removes_whole_emoji_sequences() {
        listOf(smile, thumbs_medium, family, technologist, flag_fr, keycap, heart, scotland, accented).forEach { glyph ->
            val text = "a$glyph"
            val edit = delete_before_cursor(text, text.length, text.length)
            assertEquals("a", edit.text)
            assertEquals(1, edit.cursor)
        }
    }

    @Test
    fun backspace_splits_adjacent_flags_correctly() {
        val text = flag_fr + flag_de
        assertEquals(composer_edit(flag_fr, flag_fr.length), delete_before_cursor(text, text.length, text.length))
    }

    @Test
    fun backspace_in_middle_only_removes_previous_grapheme() {
        val text = "a" + family + "b"
        val cursor = 1 + family.length
        assertEquals(composer_edit("ab", 1), delete_before_cursor(text, cursor, cursor))
    }

    @Test
    fun backspace_with_selection_removes_selection() {
        assertEquals(composer_edit("ad", 1), delete_before_cursor("abcd", 3, 1))
    }

    @Test
    fun backspace_at_start_is_no_op() {
        assertEquals(composer_edit("abc", 0), delete_before_cursor("abc", 0, 0))
    }

    @Test
    fun backspace_treats_crlf_as_one_grapheme() {
        assertEquals(composer_edit("a", 1), delete_before_cursor("a\r\n", 3, 3))
    }

    @Test
    fun boundaries_walk_whole_text() {
        val text = "x" + technologist + flag_fr + "y"
        assertEquals(1, next_grapheme_boundary(text, 0))
        assertEquals(1 + technologist.length, next_grapheme_boundary(text, 1))
        assertEquals(1 + technologist.length + flag_fr.length, next_grapheme_boundary(text, 1 + technologist.length))
        assertEquals(1 + technologist.length, previous_grapheme_boundary(text, text.length - 1))
    }

    @Test
    fun delete_last_grapheme_uses_same_rules() {
        assertEquals("hi", delete_last_grapheme("hi" + family))
        assertEquals("", delete_last_grapheme(""))
    }
}
