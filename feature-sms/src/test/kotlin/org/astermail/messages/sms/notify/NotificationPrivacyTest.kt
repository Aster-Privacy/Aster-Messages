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

import org.astermail.messages.sms.receiver.NotificationActionReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationPrivacyTest {
    @Test
    fun app_lock_hides_everything() {
        assertEquals(NotificationContentMode.hide_all, NotificationPrivacy.content_mode(show_previews = true, app_lock_enabled = true))
        assertEquals(NotificationContentMode.hide_all, NotificationPrivacy.content_mode(show_previews = false, app_lock_enabled = true))
    }

    @Test
    fun previews_off_hides_body_only() {
        val mode = NotificationPrivacy.content_mode(show_previews = false, app_lock_enabled = false)
        assertEquals(NotificationContentMode.hide_body, mode)
        assertTrue(NotificationPrivacy.shows_sender(mode))
        assertFalse(NotificationPrivacy.shows_body(mode))
        assertFalse(NotificationPrivacy.actions_require_auth(mode))
    }

    @Test
    fun full_mode_shows_sender_and_body() {
        val mode = NotificationPrivacy.content_mode(show_previews = true, app_lock_enabled = false)
        assertEquals(NotificationContentMode.full, mode)
        assertTrue(NotificationPrivacy.shows_sender(mode))
        assertTrue(NotificationPrivacy.shows_body(mode))
        assertFalse(NotificationPrivacy.actions_require_auth(mode))
    }

    @Test
    fun hide_all_requires_auth_and_stays_local() {
        val mode = NotificationContentMode.hide_all
        assertFalse(NotificationPrivacy.shows_sender(mode))
        assertFalse(NotificationPrivacy.shows_body(mode))
        assertTrue(NotificationPrivacy.actions_require_auth(mode))
        assertTrue(NotificationPrivacy.local_only(mode, is_code = false))
    }

    @Test
    fun codes_never_leave_the_device() {
        assertTrue(NotificationPrivacy.local_only(NotificationContentMode.full, is_code = true))
        assertFalse(NotificationPrivacy.local_only(NotificationContentMode.full, is_code = false))
        assertFalse(NotificationPrivacy.local_only(NotificationContentMode.hide_body, is_code = false))
    }

    @Test
    fun request_codes_are_unique_per_thread_and_slot() {
        val threads = listOf(1L, 2L, 3L, 99L, 100_000L, 100_001L, 0x0FFF_FFFFL)
        val slots = listOf(
            NotificationPrivacy.slot_reply,
            NotificationPrivacy.slot_mark_read,
            NotificationPrivacy.slot_dismissed,
            NotificationPrivacy.slot_copy_code,
            NotificationPrivacy.slot_open,
        )
        val codes = threads.flatMap { thread -> slots.map { slot -> NotificationPrivacy.request_code(thread, slot) } }
        assertEquals(codes.size, codes.toSet().size)
        assertTrue(codes.all { it >= 0 })
    }

    @Test
    fun request_codes_do_not_wrap_the_old_modulo() {
        assertNotEquals(
            NotificationPrivacy.request_code(1L, NotificationPrivacy.slot_reply),
            NotificationPrivacy.request_code(100_001L, NotificationPrivacy.slot_reply),
        )
    }

    @Test
    fun notification_ids_are_non_negative() {
        assertEquals(1, NotificationPrivacy.thread_notification_id(1L))
        assertTrue(NotificationPrivacy.thread_notification_id(Long.MAX_VALUE) >= 0)
        assertTrue(NotificationPrivacy.message_notification_id(-5L) >= 0)
    }

    @Test
    fun only_clean_codes_are_copyable() {
        assertTrue(NotificationPrivacy.is_copyable_code("482193"))
        assertTrue(NotificationPrivacy.is_copyable_code("X7K9P2"))
        assertTrue(NotificationPrivacy.is_copyable_code("9876543210"))
        assertFalse(NotificationPrivacy.is_copyable_code(null))
        assertFalse(NotificationPrivacy.is_copyable_code(""))
        assertFalse(NotificationPrivacy.is_copyable_code("123"))
        assertFalse(NotificationPrivacy.is_copyable_code("12345678901"))
        assertFalse(NotificationPrivacy.is_copyable_code("12 34"))
        assertFalse(NotificationPrivacy.is_copyable_code("abc123"))
        assertFalse(NotificationPrivacy.is_copyable_code("١٢٣٤٥٦"))
    }

    @Test
    fun copy_code_waits_for_the_app_lock() {
        assertTrue(NotificationPrivacy.copy_code_allowed("482193", device_locked = false, app_lock_enabled = false))
        assertFalse(NotificationPrivacy.copy_code_allowed("482193", device_locked = false, app_lock_enabled = true))
        assertFalse(NotificationPrivacy.copy_code_allowed("482193", device_locked = true, app_lock_enabled = false))
        assertFalse(NotificationPrivacy.copy_code_allowed("12", device_locked = false, app_lock_enabled = false))
        assertFalse(NotificationPrivacy.copy_code_allowed(null, device_locked = false, app_lock_enabled = false))
    }

    @Test
    fun copy_code_action_is_left_out_while_the_app_lock_hides_everything() {
        assertFalse(NotificationPrivacy.offers_copy_code(NotificationContentMode.hide_all))
        assertTrue(NotificationPrivacy.offers_copy_code(NotificationContentMode.hide_body))
        assertTrue(NotificationPrivacy.offers_copy_code(NotificationContentMode.full))
    }

    @Test
    fun long_bodies_are_cut_for_notifications() {
        val short = "see you at 6"
        assertEquals(short, NotificationPrivacy.preview_text(short))
        val long = "a".repeat(200_000)
        val cut = NotificationPrivacy.preview_text(long)
        assertEquals(NotificationPrivacy.max_preview_chars + 1, cut.length)
        assertTrue(cut.endsWith("\u2026"))
        val emoji = "a".repeat(NotificationPrivacy.max_preview_chars - 1) + "\uD83D\uDE00" + "b".repeat(10)
        val emoji_cut = NotificationPrivacy.preview_text(emoji)
        assertFalse(Character.isHighSurrogate(emoji_cut[emoji_cut.length - 2]))
    }

    @Test
    fun a_code_keeps_the_whole_thread_off_wearables() {
        var seen = false
        seen = NotificationPrivacy.keeps_code_local(seen, is_code = true)
        seen = NotificationPrivacy.keeps_code_local(seen, is_code = false)
        assertTrue(seen)
        assertTrue(NotificationPrivacy.local_only(NotificationContentMode.full, seen))
        assertFalse(NotificationPrivacy.keeps_code_local(seen_code = false, is_code = false))
    }

    @Test
    fun oldest_threads_make_room_for_new_ones() {
        val posted = (1..30).map { it to it * 1000L }
        assertEquals((1..7).toList(), NotificationPrivacy.threads_to_evict(posted, incoming_id = 99, max = 24))
        assertEquals((1..6).toList(), NotificationPrivacy.threads_to_evict(posted, incoming_id = 30, max = 24))
        assertEquals(emptyList<Int>(), NotificationPrivacy.threads_to_evict(posted.take(10), incoming_id = 99, max = 24))
    }

    @Test
    fun turning_on_the_lock_clears_notifications_that_name_people() {
        assertTrue(MessageNotifier.cancels_on_lock(MessageNotifier.thread_tag))
        assertTrue(MessageNotifier.cancels_on_lock(MessageNotifier.failure_sms_tag))
        assertTrue(MessageNotifier.cancels_on_lock(MessageNotifier.failure_mms_tag))
        assertFalse(MessageNotifier.cancels_on_lock(null))
        assertFalse(MessageNotifier.cancels_on_lock(MessageNotifier.reply_failure_tag))
    }

    @Test
    fun with_the_app_lock_on_reply_opens_the_app_instead_of_an_inline_reply_that_is_refused() {
        val locked = NotificationPrivacy.content_mode(show_previews = true, app_lock_enabled = true)
        assertTrue(NotificationPrivacy.reply_opens_app(locked))
        assertFalse(NotificationActionReceiver.action_allowed(NotificationActionReceiver.action_reply, app_lock_on = true) { false })
    }

    @Test
    fun with_the_app_lock_on_mark_read_and_delete_are_not_offered() {
        val locked = NotificationPrivacy.content_mode(show_previews = true, app_lock_enabled = true)
        assertFalse(NotificationPrivacy.background_actions_shown(locked))
        assertFalse(NotificationActionReceiver.action_allowed(NotificationActionReceiver.action_mark_read, app_lock_on = true) { false })
        assertFalse(NotificationActionReceiver.action_allowed(NotificationActionReceiver.action_delete, app_lock_on = true) { false })
        assertTrue(NotificationPrivacy.background_actions_shown(NotificationPrivacy.content_mode(show_previews = true, app_lock_enabled = false)))
    }

    @Test
    fun without_the_app_lock_reply_stays_inline() {
        assertFalse(NotificationPrivacy.reply_opens_app(NotificationPrivacy.content_mode(show_previews = true, app_lock_enabled = false)))
        assertFalse(NotificationPrivacy.reply_opens_app(NotificationPrivacy.content_mode(show_previews = false, app_lock_enabled = false)))
        assertTrue(NotificationActionReceiver.action_allowed(NotificationActionReceiver.action_reply, app_lock_on = false) { true })
    }
}
