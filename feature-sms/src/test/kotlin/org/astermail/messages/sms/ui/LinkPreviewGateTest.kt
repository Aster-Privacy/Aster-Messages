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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkPreviewGateTest {
    @Test
    fun a_stranger_in_a_group_with_one_contact_gets_no_preview() {
        assertFalse(link_preview_allowed(true, false, false, true, thread_has_contact = true, sender_is_contact = false))
    }

    @Test
    fun a_contact_in_a_group_gets_a_preview() {
        assertTrue(link_preview_allowed(true, false, false, true, thread_has_contact = true, sender_is_contact = true))
    }

    @Test
    fun one_to_one_threads_follow_the_thread_contact() {
        assertTrue(link_preview_allowed(true, false, false, false, thread_has_contact = true, sender_is_contact = false))
        assertFalse(link_preview_allowed(true, false, false, false, thread_has_contact = false, sender_is_contact = false))
    }

    @Test
    fun sent_links_preview_unless_off_or_blocked() {
        assertTrue(link_preview_allowed(true, false, true, true, thread_has_contact = false, sender_is_contact = false))
        assertFalse(link_preview_allowed(false, false, true, false, thread_has_contact = true, sender_is_contact = true))
        assertFalse(link_preview_allowed(true, true, true, false, thread_has_contact = true, sender_is_contact = true))
    }

    @Test
    fun no_preview_until_the_block_state_is_known() {
        assertFalse(link_preview_allowed(true, null, true, false, thread_has_contact = true, sender_is_contact = true))
        assertFalse(link_preview_allowed(true, null, false, false, thread_has_contact = true, sender_is_contact = true))
    }
}
