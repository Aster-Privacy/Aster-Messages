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

package org.astermail.messages.sms.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlankConversationTest {
    @Test
    fun blank_messages_on_top_of_older_ones_keep_the_conversation() {
        assertTrue(keeps_blank_conversation(has_draft = false, message_count = 40, blank_rows = 16))
    }

    @Test
    fun conversation_of_only_blank_messages_is_hidden() {
        assertFalse(keeps_blank_conversation(has_draft = false, message_count = 3, blank_rows = 3))
    }

    @Test
    fun conversation_with_a_draft_is_kept() {
        assertTrue(keeps_blank_conversation(has_draft = true, message_count = 0, blank_rows = 0))
    }

    @Test
    fun oversized_parts_are_not_loaded_for_snippets() {
        val big = java.io.ByteArrayInputStream(ByteArray(snippet_part_limit + 1))
        org.junit.Assert.assertNull(read_at_most(big, snippet_part_limit))
        val small = java.io.ByteArrayInputStream("hello".toByteArray())
        org.junit.Assert.assertArrayEquals("hello".toByteArray(), read_at_most(small, snippet_part_limit))
    }

    @Test
    fun inbox_snippets_are_capped_without_splitting_characters() {
        assertEquals(snippet_max_chars, cap_snippet("a".repeat(50_000)).length)
        val emoji = "a".repeat(snippet_max_chars - 1) + "\uD83D\uDE00"
        assertEquals(snippet_max_chars - 1, cap_snippet(emoji).length)
        assertEquals("short", cap_snippet("short"))
    }
}
