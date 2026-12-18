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

package org.astermail.messages.sms.ui.components

import org.astermail.messages.sms.model.DeliveryState
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.model.MessageBox
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadSenderTest {
    private fun message(id: Long, address: String, box: MessageBox = MessageBox.inbox) = Message(
        id = id,
        thread_id = 1L,
        address = address,
        body = "x",
        date = id * 1000L,
        date_sent = 0L,
        box = box,
        delivery = DeliveryState.none,
        read = true,
        sub_id = -1,
        is_mms = true,
        error_code = 0,
    )

    @Test
    fun different_incoming_senders_do_not_group() {
        assertFalse(same_sender(message(1, "+15554440002"), message(2, "+15559870001")))
    }

    @Test
    fun same_sender_in_other_format_groups() {
        assertTrue(same_sender(message(1, "+15554440002"), message(2, "(555) 444-0002")))
    }

    @Test
    fun outgoing_messages_group_together() {
        assertTrue(same_sender(message(1, "+15554440002", MessageBox.sent), message(2, "+15559870001", MessageBox.sent)))
    }

    @Test
    fun incoming_and_outgoing_never_group() {
        assertFalse(same_sender(message(1, "+15554440002"), message(2, "+15554440002", MessageBox.sent)))
    }

    @Test
    fun label_shows_on_first_bubble_of_a_run_in_groups_only() {
        val incoming = message(1, "+15554440002")
        assertTrue(shows_sender_label(is_group = true, message = incoming, has_previous = false))
        assertFalse(shows_sender_label(is_group = true, message = incoming, has_previous = true))
        assertFalse(shows_sender_label(is_group = false, message = incoming, has_previous = false))
        assertFalse(shows_sender_label(is_group = true, message = message(2, "", MessageBox.sent), has_previous = false))
    }

    @Test
    fun a_number_sharing_only_the_last_digits_is_a_different_sender() {
        assertFalse(same_sender(message(1, "5554440002"), message(2, "+445554440002")))
        assertFalse(same_sender(message(1, "5554440002"), message(2, "+75554440002")))
        assertFalse(same_sender(message(1, "+15554440002"), message(2, "+4415554440002")))
    }

    @Test
    fun the_same_number_in_another_format_still_groups() {
        assertTrue(same_sender(message(1, "+15554440002"), message(2, "15554440002")))
        assertTrue(same_sender(message(1, "5554440002"), message(2, "+1 555 444 0002")))
    }
}
