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

import org.astermail.messages.sms.model.Conversation
import org.astermail.messages.sms.model.DeliveryState
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.model.MessageBox
import org.astermail.messages.sms.spam.InboxTabs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ConversationStoreLogicTest {
    private fun message(id: Long, date: Long, is_mms: Boolean = false) = Message(
        id = id,
        thread_id = 1,
        address = "",
        body = "",
        date = date,
        date_sent = date,
        box = MessageBox.inbox,
        delivery = DeliveryState.none,
        read = true,
        sub_id = -1,
        is_mms = is_mms,
        error_code = 0,
    )

    private fun conversation(thread_id: Long, date: Long) = Conversation(
        thread_id = thread_id,
        recipients = listOf("+14155550100"),
        title = "",
        snippet = "",
        date = date,
        unread_count = 0,
        message_count = 1,
        is_group = false,
        archived = false,
        has_draft = false,
        last_box = MessageBox.inbox,
    )

    private val previous = listOf(message(1, 10), message(2, 20), message(3, 30), message(4, 40))

    @Test
    fun prepend_older_puts_history_first_and_skips_duplicates() {
        val older = listOf(message(8, 2), message(9, 5), message(1, 10))
        val merged = ConversationStore.prepend_older(previous, older)
        assertEquals(listOf(8L, 9L, 1L, 2L, 3L, 4L), merged.map { it.id })
    }

    @Test
    fun prepend_older_keeps_same_list_when_nothing_new() {
        assertSame(previous, ConversationStore.prepend_older(previous, emptyList()))
        assertSame(previous, ConversationStore.prepend_older(previous, listOf(message(2, 20))))
    }

    @Test
    fun tail_merge_appends_new_messages() {
        val merged = ConversationStore.merge_tail(previous, listOf(message(3, 30), message(4, 40), message(5, 50)), false)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), merged!!.map { it.id })
    }

    @Test
    fun tail_merge_drops_deleted_tail_messages() {
        val merged = ConversationStore.merge_tail(previous, listOf(message(3, 30), message(5, 50)), false)
        assertEquals(listOf(1L, 2L, 3L, 5L), merged!!.map { it.id })
    }

    @Test
    fun tail_merge_without_overlap_needs_full_reload() {
        assertNull(ConversationStore.merge_tail(previous, listOf(message(7, 70), message(8, 80)), false))
    }

    @Test
    fun complete_tail_replaces_everything() {
        val tail = listOf(message(9, 90))
        assertEquals(tail, ConversationStore.merge_tail(previous, tail, true))
    }

    @Test
    fun starred_keys_mark_messages() {
        val thread = ThreadMessages(listOf(message(1, 10), message(2, 20, is_mms = true)), loaded = true, complete = true)
        val starred = ConversationStore.apply_starred(thread, setOf("mms:2"))
        assertEquals(listOf(false, true), starred.messages.map { it.starred })
        assertSame(thread, ConversationStore.apply_starred(thread, emptySet()))
    }

    @Test
    fun index_of_finds_message_position() {
        val thread = ThreadMessages(previous, loaded = true, complete = true)
        assertEquals(2, thread.index_of("sms:3"))
        assertEquals(-1, thread.index_of("mms:3"))
    }

    @Test
    fun unread_target_picks_the_newer_row() {
        assertEquals(10L to false, SmsRepository.unread_target(10L to 500L, 20L to 400L))
        assertEquals(20L to true, SmsRepository.unread_target(10L to 400L, 20L to 500L))
        assertEquals(20L to true, SmsRepository.unread_target(null, 20L to 500L))
        assertNull(SmsRepository.unread_target(null, null))
    }

    @Test
    fun outgoing_candidates_skip_cached_threads() {
        val list = listOf(conversation(1, 10), conversation(2, 20), conversation(3, 30))
        val pending = InboxTabs.outgoing_candidates(list, setOf(1L), mapOf(2L to 20L, 3L to 25L))
        assertEquals(listOf(3L), pending.map { it.thread_id })
    }
}
