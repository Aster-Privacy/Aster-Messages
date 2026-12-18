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

package org.astermail.messages.sms.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListSnippetTest {
    @Test
    fun huge_snippets_are_cut_for_the_inbox_row() {
        val shown = list_snippet_text("word ".repeat(200_000))
        assertTrue(shown.length <= max_list_snippet_chars + 1)
        assertTrue(shown.endsWith("\u2026"))
    }

    @Test
    fun line_breaks_become_spaces() {
        assertEquals("Hi there", list_snippet_text("Hi\n\n\nthere\n"))
        assertEquals("hi", list_snippet_text("\n".repeat(100_000) + "hi"))
    }

    @Test
    fun short_snippets_are_unchanged() {
        assertEquals("On my way", list_snippet_text("On my way"))
    }

    @Test
    fun direction_overrides_are_dropped_from_snippets() {
        assertEquals("pay gpj.exe", list_snippet_text("pay \u202egpj.exe\u202c"))
    }
}
