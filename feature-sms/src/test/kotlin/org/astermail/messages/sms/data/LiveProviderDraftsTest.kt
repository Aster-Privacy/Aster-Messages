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
import org.junit.Test

class LiveProviderDraftsTest {
    @Test
    fun the_newest_draft_per_thread_wins() {
        val rows = listOf(provider_draft(1L, "old", 10L), provider_draft(1L, "new", 20L))
        assertEquals(mapOf(1L to "new"), live_provider_drafts(rows, mapOf(1L to 5L)))
    }

    @Test
    fun a_draft_older_than_the_last_message_is_dropped() {
        val rows = listOf(provider_draft(1L, "stale", 10L), provider_draft(2L, "fresh", 30L))
        assertEquals(mapOf(2L to "fresh"), live_provider_drafts(rows, mapOf(1L to 20L, 2L to 20L)))
    }

    @Test
    fun a_newest_blank_draft_clears_older_text() {
        val rows = listOf(provider_draft(1L, "typed", 10L), provider_draft(1L, " ", 20L))
        assertEquals(emptyMap<Long, String>(), live_provider_drafts(rows, emptyMap()))
    }

    @Test
    fun a_thread_with_no_messages_keeps_its_draft() {
        val rows = listOf(provider_draft(3L, "hi", 1L))
        assertEquals(mapOf(3L to "hi"), live_provider_drafts(rows, emptyMap()))
    }
}
