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

package org.astermail.messages.sms.notify

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutStampsTest {
    @Test
    fun recorded_stamp_matches_until_it_changes() {
        val stamps = ShortcutStamps()
        assertFalse(stamps.matches(1L, "a"))
        stamps.record(1L, "a", 4)
        assertTrue(stamps.matches(1L, "a"))
        assertFalse(stamps.matches(1L, "b"))
        stamps.record(1L, "b", 4)
        assertTrue(stamps.matches(1L, "b"))
    }

    @Test
    fun oldest_entries_are_forgotten_past_the_capacity() {
        val stamps = ShortcutStamps()
        stamps.record(1L, "a", 2)
        stamps.record(2L, "a", 2)
        stamps.record(3L, "a", 2)
        assertFalse(stamps.matches(1L, "a"))
        assertTrue(stamps.matches(2L, "a"))
        assertTrue(stamps.matches(3L, "a"))
    }

    @Test
    fun recording_again_makes_an_entry_the_newest() {
        val stamps = ShortcutStamps()
        stamps.record(1L, "a", 2)
        stamps.record(2L, "a", 2)
        stamps.record(1L, "b", 2)
        stamps.record(3L, "a", 2)
        assertTrue(stamps.matches(1L, "b"))
        assertFalse(stamps.matches(2L, "a"))
        assertTrue(stamps.matches(3L, "a"))
    }

    @Test
    fun capacity_never_drops_below_one() {
        val stamps = ShortcutStamps()
        stamps.record(1L, "a", 0)
        assertTrue(stamps.matches(1L, "a"))
        stamps.record(2L, "a", -3)
        assertFalse(stamps.matches(1L, "a"))
        assertTrue(stamps.matches(2L, "a"))
    }

    @Test
    fun remove_and_clear_forget_entries() {
        val stamps = ShortcutStamps()
        stamps.record(1L, "a", 4)
        stamps.record(2L, "a", 4)
        stamps.remove(1L)
        assertFalse(stamps.matches(1L, "a"))
        assertTrue(stamps.matches(2L, "a"))
        stamps.clear()
        assertFalse(stamps.matches(2L, "a"))
    }
}
