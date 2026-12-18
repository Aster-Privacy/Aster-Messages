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

import org.astermail.messages.sms.recycle.recycle_selection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationSelectAllTest {

    private val pinned = listOf(11L, 12L)
    private val inbox = pinned + listOf(21L, 22L, 23L)
    private val archived = listOf(31L, 32L)

    @Test
    fun select_all_takes_every_row_in_the_current_list() {
        val next = recycle_selection.toggle_all(setOf(21L), inbox)
        assertEquals(inbox.toSet(), next)
        assertTrue(pinned.all { it in next })
    }

    @Test
    fun select_all_stays_inside_the_current_folder() {
        val next = recycle_selection.toggle_all(emptySet(), archived)
        assertEquals(archived.toSet(), next)
        assertTrue(inbox.none { it in next })
    }

    @Test
    fun deselect_all_clears_the_current_list() {
        val next = recycle_selection.toggle_all(inbox.toSet(), inbox)
        assertTrue(next.isEmpty())
    }

    @Test
    fun deselect_all_keeps_rows_outside_the_list() {
        val next = recycle_selection.toggle_all(inbox.toSet() + Long.MIN_VALUE, inbox)
        assertEquals(setOf(Long.MIN_VALUE), next)
    }

    @Test
    fun label_flips_once_everything_is_selected() {
        assertTrue(recycle_selection.can_select_all(setOf(11L), inbox))
        assertFalse(recycle_selection.can_select_all(inbox.toSet(), inbox))
    }

    @Test
    fun empty_list_offers_no_select_all() {
        assertFalse(recycle_selection.can_select_all(emptySet(), emptyList<Long>()))
        assertTrue(recycle_selection.toggle_all(emptySet(), emptyList<Long>()).isEmpty())
    }

    @Test
    fun new_rows_after_select_all_bring_select_all_back() {
        val selected = recycle_selection.toggle_all(emptySet(), inbox)
        val grown = inbox + 24L
        assertTrue(recycle_selection.can_select_all(selected, grown))
        assertEquals(grown.toSet(), recycle_selection.toggle_all(selected, grown))
    }

    @Test
    fun removed_rows_drop_out_of_the_selection() {
        val selected = recycle_selection.toggle_all(emptySet(), inbox)
        val shrunk = inbox - 22L
        assertEquals(shrunk.toSet(), recycle_selection.prune(selected, shrunk))
    }
}
