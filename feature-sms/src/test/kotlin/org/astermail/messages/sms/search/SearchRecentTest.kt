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

package org.astermail.messages.sms.search

import org.astermail.messages.sms.model.Conversation
import org.astermail.messages.sms.model.MessageBox
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchRecentTest {
    private fun conversation(id: Long, date: Long, archived: Boolean = false, blocked: Boolean = false) = Conversation(
        thread_id = id,
        recipients = listOf("+1555000$id"),
        title = "",
        snippet = "",
        date = date,
        unread_count = 0,
        message_count = 1,
        is_group = false,
        archived = archived,
        has_draft = false,
        last_box = MessageBox.inbox,
        blocked = blocked,
    )

    @Test
    fun blocked_and_archived_threads_are_not_suggested() {
        val threads = listOf(
            conversation(1, 10),
            conversation(2, 40, blocked = true),
            conversation(3, 30, archived = true),
            conversation(4, 20),
        )
        assertEquals(listOf(4L, 1L), recent_pool(threads, 10).map { it.thread_id })
        assertEquals(listOf(4L), recent_pool(threads, 1).map { it.thread_id })
    }

    @Test
    fun spam_threads_are_not_suggested() {
        val threads = listOf(conversation(1, 10), conversation(2, 40))
        assertEquals(listOf(1L), recent_pool(threads, 10, setOf(2L)).map { it.thread_id })
    }

    @Test
    fun spam_and_blocked_threads_are_flagged_in_results() {
        assertEquals(true, is_flagged(conversation(1, 10), setOf(1L)))
        assertEquals(true, is_flagged(conversation(2, 10, blocked = true), emptySet()))
        assertEquals(false, is_flagged(conversation(3, 10), setOf(1L)))
    }
}
