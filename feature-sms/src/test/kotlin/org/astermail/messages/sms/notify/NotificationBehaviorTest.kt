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


package org.astermail.messages.sms.notify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationBehaviorTest {
    @Test
    fun timed_mute_expires_after_duration() {
        val now = 1_000_000L
        assertEquals(now + 3_600_000L, ThreadMute.expiry_for(MuteDuration.one_hour, now))
        assertEquals(now + 28_800_000L, ThreadMute.expiry_for(MuteDuration.eight_hours, now))
        assertEquals(now + 86_400_000L, ThreadMute.expiry_for(MuteDuration.one_day, now))
        assertNull(ThreadMute.expiry_for(MuteDuration.always, now))
    }

    @Test
    fun mute_without_expiry_never_expires() {
        assertFalse(ThreadMute.is_expired(null, Long.MAX_VALUE))
        assertFalse(ThreadMute.is_expired(2_000L, 1_999L))
        assertTrue(ThreadMute.is_expired(2_000L, 2_000L))
    }

    @Test
    fun threads_without_unread_are_cleared() {
        val cleared = ReadStateWatcher.threads_read_elsewhere(setOf(1L, 2L, 3L), mapOf(1L to 2, 3L to 0))
        assertEquals(setOf(2L, 3L), cleared.toSet())
    }

    @Test
    fun bubble_slot_has_its_own_request_code() {
        val slots = listOf(
            NotificationPrivacy.slot_reply,
            NotificationPrivacy.slot_mark_read,
            NotificationPrivacy.slot_dismissed,
            NotificationPrivacy.slot_copy_code,
            NotificationPrivacy.slot_open,
            NotificationPrivacy.slot_bubble,
        )
        val codes = slots.map { NotificationPrivacy.request_code(42L, it) }
        assertEquals(slots.size, codes.toSet().size)
    }

    @Test
    fun duplicates_and_bursts_alert_quietly() {
        assertTrue(NotificationPrivacy.alert_quietly(true, 0L, 10_000L))
        assertTrue(NotificationPrivacy.alert_quietly(false, 9_000L, 10_000L))
        assertFalse(NotificationPrivacy.alert_quietly(false, 5_000L, 10_000L))
        assertFalse(NotificationPrivacy.alert_quietly(false, 0L, 10_000L))
    }

    @Test
    fun same_message_matches_by_id_then_content() {
        assertTrue(NotificationPrivacy.same_message(5L, false, "a", 1L, 5L, false, "b", 2L))
        assertFalse(NotificationPrivacy.same_message(5L, false, "a", 1L, 5L, true, "a", 1L))
        assertTrue(NotificationPrivacy.same_message(0L, false, "a", 1L, 7L, false, "a", 1L))
        assertFalse(NotificationPrivacy.same_message(0L, false, "a", 1L, 7L, false, "a", 2L))
    }
}
