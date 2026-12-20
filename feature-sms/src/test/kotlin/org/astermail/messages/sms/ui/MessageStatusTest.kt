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

import org.astermail.messages.sms.model.DeliveryState
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.model.MessageBox
import org.astermail.messages.sms.ui.components.bubble_status
import org.astermail.messages.sms.ui.components.message_status
import org.junit.Assert.assertEquals
import org.junit.Test

class MessageStatusTest {
    private val now = 1_800_000_000_000L

    private fun message(box: MessageBox, age_ms: Long, delivery: DeliveryState = DeliveryState.none) = Message(
        id = 1L,
        thread_id = 1L,
        address = "5550100",
        body = "hello",
        date = now - age_ms,
        date_sent = 0L,
        box = box,
        delivery = delivery,
        read = true,
        sub_id = -1,
        is_mms = false,
        error_code = 0,
    )

    @Test
    fun pending_satellite_send_waits_for_the_network_result() {
        val pending = message(MessageBox.outbox, 10 * 60_000L).copy(satellite_pending = true)
        assertEquals(bubble_status.sending, message_status(pending, now))
        assertEquals(bubble_status.failed, message_status(pending.copy(box = MessageBox.failed), now))
        assertEquals(bubble_status.sent, message_status(pending.copy(box = MessageBox.sent), now))
        assertEquals(bubble_status.failed, message_status(pending.copy(satellite_pending = false), now))
    }

    @Test
    fun fresh_outbox_message_is_sending() {
        assertEquals(bubble_status.sending, message_status(message(MessageBox.outbox, 10_000L), now))
    }

    @Test
    fun stale_outbox_message_is_failed() {
        assertEquals(bubble_status.failed, message_status(message(MessageBox.outbox, 6 * 60_000L), now))
    }

    @Test
    fun stale_queued_message_is_failed() {
        assertEquals(bubble_status.failed, message_status(message(MessageBox.queued, 30 * 60_000L), now))
    }

    @Test
    fun failed_box_is_failed() {
        assertEquals(bubble_status.failed, message_status(message(MessageBox.failed, 0L), now))
    }

    @Test
    fun delivered_sent_message_is_delivered() {
        assertEquals(bubble_status.delivered, message_status(message(MessageBox.sent, 60 * 60_000L, DeliveryState.delivered), now))
    }

    @Test
    fun old_sent_message_stays_sent() {
        assertEquals(bubble_status.sent, message_status(message(MessageBox.sent, 60 * 60_000L), now))
    }

    @Test
    fun incoming_message_has_no_status() {
        assertEquals(bubble_status.none, message_status(message(MessageBox.inbox, 60 * 60_000L), now))
    }
}
