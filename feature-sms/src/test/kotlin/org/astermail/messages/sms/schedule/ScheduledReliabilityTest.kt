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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduledReliabilityTest {
    @Test
    fun remaining_recipients_skips_already_sent() {
        val all = listOf("5551", "5552", "5553")
        assertEquals(all, ScheduleCodec.remaining_recipients(all, emptyList()))
        assertEquals(listOf("5553"), ScheduleCodec.remaining_recipients(all, listOf("5551", "5552")))
        assertEquals(emptyList<String>(), ScheduleCodec.remaining_recipients(all, all))
    }

    @Test
    fun sending_row_is_stuck_after_threshold() {
        assertTrue(ScheduleCodec.is_stuck_sending("sending", 0L, 700_000L, 600_000L))
        assertFalse(ScheduleCodec.is_stuck_sending("sending", 200_000L, 700_000L, 600_000L))
        assertFalse(ScheduleCodec.is_stuck_sending("pending", 0L, 700_000L, 600_000L))
    }

    @Test
    fun attachment_file_names_are_sanitized() {
        assertEquals("0_photo.jpg", ScheduledAttachments.file_name(0, "photo.jpg"))
        assertEquals("1_attachment", ScheduledAttachments.file_name(1, null))
        assertEquals("2_attachment", ScheduledAttachments.file_name(2, "../.."))
        assertEquals("3_evil.png", ScheduledAttachments.file_name(3, "ev il.png"))
    }

    @Test
    fun alarm_work_name_differs_from_send_work_name() {
        assertEquals("scheduled_alarm_7", ScheduledSendManager.alarm_work_name(7L))
        assertEquals("scheduled_send_7", ScheduledSendManager.work_name(7L))
    }

    @Test
    fun partly_sent_message_is_not_restarted_as_a_group() {
        assertTrue(ScheduledSendManager.uses_group_mms(true, 3, 0))
        assertFalse(ScheduledSendManager.uses_group_mms(true, 3, 1))
        assertFalse(ScheduledSendManager.uses_group_mms(true, 1, 0))
        assertFalse(ScheduledSendManager.uses_group_mms(false, 3, 0))
    }
}
