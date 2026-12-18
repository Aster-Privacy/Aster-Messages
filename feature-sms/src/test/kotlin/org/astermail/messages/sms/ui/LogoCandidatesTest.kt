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

import org.astermail.messages.sms.model.Conversation
import org.astermail.messages.sms.model.MessageBox
import org.junit.Assert.assertEquals
import org.junit.Test

class LogoCandidatesTest {
    private fun conversation(id: Long, blocked: Boolean = false) = Conversation(
        thread_id = id,
        recipients = listOf("SHOP$id"),
        title = "",
        snippet = "",
        date = id,
        unread_count = 0,
        message_count = 1,
        is_group = false,
        archived = false,
        has_draft = false,
        last_box = MessageBox.inbox,
        blocked = blocked,
    )

    @Test
    fun spam_and_blocked_senders_get_no_logo_lookup() {
        val conversations = listOf(conversation(1), conversation(2), conversation(3, blocked = true))
        assertEquals(listOf(1L), logo_candidates(conversations, setOf(2L)).map { it.thread_id })
    }

    @Test
    fun logo_lookups_wait_until_spam_is_known() {
        assertEquals(emptyList<Conversation>(), logo_candidates(listOf(conversation(1)), null))
    }
}
