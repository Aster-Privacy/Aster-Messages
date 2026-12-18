//
// Aster Mail - Privacy-first encrypted email
// Copyright (C) 2026 Aster Privacy
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU Affero General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
// GNU Affero General Public License for more details.
//
// You should have received a copy of the GNU Affero General Public License
// along with this program.  If not, see <https://www.gnu.org/licenses/>.
//

package org.astermail.android.design

import org.astermail.android.design.components.top_toast
import org.astermail.android.design.components.top_toast_defaults
import org.astermail.android.design.components.top_toast_queue
import org.astermail.android.design.components.top_toast_swipe_dismisses
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class top_toast_queue_test {

    @Test
    fun showing_a_toast_replaces_the_current_one() {
        val queue = top_toast_queue()
        val first = top_toast(message = "first")
        val second = top_toast(message = "second")
        queue.show(first)
        queue.show(second)
        assertEquals(second, queue.state.value)
    }

    @Test
    fun dismiss_only_clears_the_matching_toast() {
        val queue = top_toast_queue()
        val first = top_toast(message = "first")
        val second = top_toast(message = "second")
        queue.show(first)
        queue.show(second)
        queue.dismiss(first.key)
        assertEquals(second, queue.state.value)
        queue.dismiss(second.key)
        assertNull(queue.state.value)
    }

    @Test
    fun clear_removes_any_toast() {
        val queue = top_toast_queue()
        queue.show(top_toast(message = "first"))
        queue.clear()
        assertNull(queue.state.value)
    }

    @Test
    fun every_toast_gets_its_own_key() {
        assertNotEquals(top_toast(message = "a").key, top_toast(message = "a").key)
    }

    @Test
    fun durations_match_the_short_and_long_windows() {
        assertEquals(top_toast_defaults.short_ms, top_toast(message = "a").duration_ms)
        assertTrue(top_toast_defaults.long_ms > top_toast_defaults.short_ms)
        assertNull(top_toast(message = "a", duration_ms = null).duration_ms)
    }

    @Test
    fun swipe_dismisses_when_far_or_fast_enough() {
        assertTrue(top_toast_swipe_dismisses(far_enough = true, fast_enough = false))
        assertTrue(top_toast_swipe_dismisses(far_enough = false, fast_enough = true))
        assertFalse(top_toast_swipe_dismisses(far_enough = false, fast_enough = false))
    }
}
