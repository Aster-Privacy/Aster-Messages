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
import org.junit.Assert.assertNull
import org.junit.Test

class ThreadDragSelectionTest {
    private val ordered = listOf("a", "b", "c", "d", "e")

    @Test
    fun adds_range_between_anchor_and_current() {
        val result = thread_drag_selection(setOf("a"), ordered, "b", "d", adding = true)
        assertEquals(setOf("a", "b", "c", "d"), result)
    }

    @Test
    fun range_works_when_dragging_backward() {
        val result = thread_drag_selection(emptySet(), ordered, "d", "b", adding = true)
        assertEquals(setOf("b", "c", "d"), result)
    }

    @Test
    fun removes_range_when_not_adding() {
        val result = thread_drag_selection(ordered.toSet(), ordered, "b", "c", adding = false)
        assertEquals(setOf("a", "d", "e"), result)
    }

    @Test
    fun unknown_keys_keep_base() {
        val base = setOf("a")
        assertEquals(base, thread_drag_selection(base, ordered, "x", "c", adding = true))
        assertEquals(base, thread_drag_selection(base, ordered, "a", "x", adding = true))
    }

    @Test
    fun session_adds_when_anchor_is_selected() {
        val session = thread_drag_select_session()
        session.start("b")
        assertNull(session.move("b", setOf("b"), ordered))
        assertEquals(setOf("b", "c", "d"), session.move("d", setOf("b"), ordered))
        assertEquals(setOf("b", "c"), session.move("c", setOf("b", "c", "d"), ordered))
    }

    @Test
    fun session_removes_when_anchor_is_not_selected() {
        val session = thread_drag_select_session()
        session.start("b")
        assertEquals(setOf("a", "e"), session.move("d", ordered.toSet() - "b", ordered))
    }

    @Test
    fun session_ignores_moves_after_end() {
        val session = thread_drag_select_session()
        session.start("a")
        session.end()
        assertNull(session.move("c", setOf("a"), ordered))
    }
}
