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

import org.astermail.messages.sms.local.ScheduledMessageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleDelayTest {
    @Test
    fun delay_is_difference_when_in_future() {
        assertEquals(90_000L, ScheduleCodec.delay_ms(send_at = 1_000_000L, now = 910_000L))
    }

    @Test
    fun delay_clamps_to_zero_when_past() {
        assertEquals(0L, ScheduleCodec.delay_ms(send_at = 100L, now = 500L))
        assertEquals(0L, ScheduleCodec.delay_ms(send_at = 500L, now = 500L))
    }

    @Test
    fun due_within_slack() {
        assertTrue(ScheduleCodec.is_due(send_at = 1_030_000L, now = 1_000_000L))
        assertFalse(ScheduleCodec.is_due(send_at = 1_090_000L, now = 1_000_000L))
    }

    @Test
    fun list_codec_round_trips_recipients_and_attachments() {
        val recipients = listOf("+15551234567", "5556", "with \"quote\"")
        val encoded = ScheduleCodec.encode_list(recipients)
        assertEquals(recipients, ScheduleCodec.decode_list(encoded))
        assertEquals(emptyList<String>(), ScheduleCodec.decode_list(""))
        assertEquals(emptyList<String>(), ScheduleCodec.decode_list("not json"))
    }

    @Test
    fun entity_maps_to_model_with_unknown_state_as_pending() {
        val entity = ScheduledMessageEntity(
            id = 3L,
            thread_id = 9L,
            recipients_json = ScheduleCodec.encode_list(listOf("5556")),
            body = "later",
            attachments_json = "[]",
            sub_id = 1,
            send_at = 42L,
            state = "bogus",
            created_at = 1L,
        )
        val model = ScheduleCodec.to_model(entity)
        assertEquals(ScheduledState.pending, model.state)
        assertEquals(listOf("5556"), model.recipients)
        assertFalse(model.has_attachments)
        assertEquals("scheduled_send_3", ScheduledSendManager.work_name(model.id))
    }
}
