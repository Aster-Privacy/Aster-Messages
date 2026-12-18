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

package org.astermail.messages.sms.schedule

import org.astermail.messages.sms.data.pending_delete_outcome
import org.astermail.messages.sms.data.pending_message_delete
import org.astermail.messages.sms.data.pending_thread_delete
import org.astermail.messages.sms.local.ScheduledMessageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ScheduledThreadDeleteTest {
    private fun row(id: Long, thread_id: Long, state: ScheduledState) =
        ScheduledMessageEntity(id = id, thread_id = thread_id, recipients_json = "[]", body = "hi", attachments_json = "[]", sub_id = -1, send_at = 0L, state = state.name)

    @Test
    fun a_message_without_a_conversation_is_never_scheduled() {
        assertEquals(7L, ScheduleCodec.require_thread(7L))
        assertThrows(IllegalStateException::class.java) { ScheduleCodec.require_thread(null) }
        assertThrows(IllegalStateException::class.java) { ScheduleCodec.require_thread(0L) }
    }

    @Test
    fun deleting_a_conversation_cancels_its_waiting_messages() {
        val rows = listOf(
            row(1, 7, ScheduledState.pending),
            row(2, 7, ScheduledState.failed),
            row(3, 8, ScheduledState.pending),
            row(4, 7, ScheduledState.sent),
            row(5, 7, ScheduledState.sending),
        )
        assertEquals(listOf(1L, 2L, 5L), ScheduleCodec.ids_for_thread(rows, 7))
        assertEquals(emptyList<Long>(), ScheduleCodec.ids_for_thread(rows, 0))
    }

    @Test
    fun deleting_conversations_from_the_list_cancels_their_waiting_messages() {
        val rows = listOf(
            row(1, 7, ScheduledState.pending),
            row(2, 8, ScheduledState.pending),
            row(3, 9, ScheduledState.pending),
            row(4, 7, ScheduledState.sent),
        )
        val outcome = pending_delete_outcome(
            deleted = listOf(pending_thread_delete(7, 0L), pending_message_delete(50, false, 9, 0L)),
            kept = listOf(pending_thread_delete(8, 0L)),
        )
        assertEquals(listOf(1L), ScheduleCodec.ids_for_threads(rows, outcome.deleted_threads))
        assertEquals(emptyList<Long>(), ScheduleCodec.ids_for_threads(rows, emptySet()))
    }
}
