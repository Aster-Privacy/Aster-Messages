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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationListableTest {
    private fun convo(
        recipients: List<String> = listOf("+15551234567"),
        title: String = "Sam",
        snippet: String = "hi",
        count: Int = 3,
        draft: Boolean = false,
    ) = Conversation(
        thread_id = 42L,
        recipients = recipients,
        title = title,
        snippet = snippet,
        date = 1L,
        unread_count = 0,
        message_count = count,
        is_group = false,
        archived = false,
        has_draft = draft,
        last_box = MessageBox.entries.first(),
    )

    @Test
    fun keeps_normal_threads() {
        assertTrue(is_listable(convo()))
        assertTrue(is_listable(convo(recipients = listOf("72345"), title = "72345", snippet = "Code 1234")))
    }

    @Test
    fun hides_empty_threads() {
        assertFalse(is_listable(convo(snippet = "", count = 0)))
        assertFalse(is_listable(convo(recipients = emptyList())))
        assertFalse(is_listable(convo(recipients = listOf(" "))))
    }

    @Test
    fun hides_hash_addresses_and_titles() {
        assertFalse(is_listable(convo(recipients = listOf("a3f9c2e17b4d8e90"), title = "a3f9c2e17b4d8e90")))
        assertEquals("+15551234567", clean_conversation(convo(title = "42"))?.title)
        assertEquals("+15551234567", clean_conversation(convo(title = ""))?.title)
        assertNull(clean_conversation(convo(recipients = listOf("a3f9c2e17b4d8e90"), title = "")))
    }

    @Test
    fun hides_silent_short_codes() {
        assertFalse(is_listable(convo(recipients = listOf("12345"), title = "12345", snippet = "x", count = 0)))
    }

    @Test
    fun keeps_drafts() {
        assertTrue(is_listable(convo(snippet = "", count = 0, draft = true)))
    }
}
