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

class ThreadSelectAllTest {
    private val all_keys = (1..110).map { "sms:$it" }

    @Test
    fun select_all_on_a_partly_loaded_thread_ends_with_every_message_selected() {
        val first_page = all_keys.takeLast(50)
        val start = select_all_start(first_page, history_complete = false)
        assertTrue(start.load_history)
        assertTrue(start.following)

        val done = select_all_follow(start.keys, all_keys, history_complete = true)

        assertEquals(110, done.keys.size)
        assertEquals(all_keys.toSet(), done.keys)
        assertFalse(done.following)
    }

    @Test
    fun select_all_stays_available_while_older_messages_are_not_loaded() {
        assertTrue(select_all_enabled(selected_count = 50, loaded_count = 50, history_complete = false))
        assertFalse(select_all_enabled(selected_count = 110, loaded_count = 110, history_complete = true))
    }

    @Test
    fun select_all_on_a_fully_loaded_thread_does_not_reload() {
        val start = select_all_start(all_keys, history_complete = true)
        assertEquals(110, start.keys.size)
        assertFalse(start.load_history)
        assertFalse(start.following)
    }
}
