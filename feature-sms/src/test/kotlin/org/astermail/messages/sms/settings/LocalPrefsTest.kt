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

package org.astermail.messages.sms.settings

import org.astermail.messages.sms.data.IncomingArchive
import org.astermail.messages.sms.notify.LockScreenPrivacy
import org.astermail.messages.sms.notify.NotificationContentMode
import org.astermail.messages.sms.send.ImageSizing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalPrefsTest {
    @Test
    fun lock_level_parses_known_values() {
        assertEquals(LockScreenLevel.sender_only, LocalPrefs.parse_lock_level("sender_only"))
        assertEquals(LockScreenLevel.sender_and_message, LocalPrefs.parse_lock_level("sender_and_message"))
    }

    @Test
    fun lock_level_defaults_to_nothing() {
        assertEquals(LockScreenLevel.nothing, LocalPrefs.parse_lock_level(null))
        assertEquals(LockScreenLevel.nothing, LocalPrefs.parse_lock_level("garbage"))
    }

    @Test
    fun photo_size_parses_and_defaults_to_large() {
        assertEquals(PhotoSendSize.small, LocalPrefs.parse_photo_size("small"))
        assertEquals(PhotoSendSize.large, LocalPrefs.parse_photo_size(null))
        assertEquals(PhotoSendSize.large, LocalPrefs.parse_photo_size("huge"))
    }

    @Test
    fun photo_sizes_shrink_in_order() {
        val edges = listOf(PhotoSendSize.original, PhotoSendSize.large, PhotoSendSize.medium, PhotoSendSize.small).map { it.long_edge }
        assertEquals(edges.sortedDescending(), edges)
    }

    @Test
    fun hide_all_mode_hides_everything_on_lock_screen() {
        val level = LockScreenPrivacy.effective(LockScreenLevel.sender_and_message, NotificationContentMode.hide_all, false)
        assertEquals(LockScreenLevel.nothing, level)
        assertFalse(LockScreenPrivacy.shows_sender(level))
    }

    @Test
    fun hidden_body_mode_drops_message_from_lock_screen() {
        val level = LockScreenPrivacy.effective(LockScreenLevel.sender_and_message, NotificationContentMode.hide_body, false)
        assertEquals(LockScreenLevel.sender_only, level)
        assertTrue(LockScreenPrivacy.shows_sender(level))
        assertFalse(LockScreenPrivacy.shows_body(level))
    }

    @Test
    fun codes_never_show_on_lock_screen() {
        val level = LockScreenPrivacy.effective(LockScreenLevel.sender_and_message, NotificationContentMode.full, true)
        assertEquals(LockScreenLevel.sender_only, level)
    }

    @Test
    fun full_mode_keeps_chosen_level() {
        assertEquals(
            LockScreenLevel.sender_and_message,
            LockScreenPrivacy.effective(LockScreenLevel.sender_and_message, NotificationContentMode.full, false),
        )
        assertEquals(LockScreenLevel.nothing, LockScreenPrivacy.effective(LockScreenLevel.nothing, NotificationContentMode.full, false))
    }

    @Test
    fun unarchived_thread_is_left_alone() {
        assertNull(IncomingArchive.desired_state(was_archived = false, keep_archived = true, blocked = true))
    }

    @Test
    fun archived_thread_returns_to_inbox_by_default() {
        assertEquals(false, IncomingArchive.desired_state(was_archived = true, keep_archived = false, blocked = false))
    }

    @Test
    fun archived_thread_stays_archived_when_kept_or_blocked() {
        assertEquals(true, IncomingArchive.desired_state(was_archived = true, keep_archived = true, blocked = false))
        assertEquals(true, IncomingArchive.desired_state(was_archived = true, keep_archived = false, blocked = true))
    }

    @Test
    fun long_edge_cap_limits_start_size() {
        val budget = 10 * 1024 * 1024
        assertEquals(640, ImageSizing.start_long_edge(4000, 3000, budget, PhotoSendSize.small.long_edge))
        assertEquals(1024, ImageSizing.start_long_edge(4000, 3000, budget, PhotoSendSize.medium.long_edge))
    }

    @Test
    fun carrier_budget_still_wins_over_original_size() {
        val small_budget = 100 * 1024
        val edge = ImageSizing.start_long_edge(4000, 3000, small_budget, PhotoSendSize.original.long_edge)
        assertTrue(edge < PhotoSendSize.original.long_edge)
        assertEquals(edge, ImageSizing.start_long_edge(4000, 3000, small_budget, PhotoSendSize.large.long_edge))
    }

    @Test
    fun small_source_is_never_upscaled() {
        assertEquals(500, ImageSizing.start_long_edge(500, 400, 10 * 1024 * 1024, PhotoSendSize.original.long_edge))
    }

    @Test
    fun picture_messages_wait_for_a_tap_while_roaming() {
        val settings = AppSettingsState.default
        assertTrue(settings.auto_download_mms_for(unmetered = false))
        assertTrue(settings.auto_download_mms_for(unmetered = true))
        assertFalse(settings.auto_download_mms_for(unmetered = false, roaming = true))
        assertFalse(settings.auto_download_mms_for(unmetered = true, roaming = true))
    }
}
