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

package org.astermail.messages.sms.audio

import org.astermail.messages.sms.data.pending_message_delete
import org.astermail.messages.sms.data.pending_thread_delete
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoicePlaybackStopRulesTest {
    @Test
    fun screen_off_stops_playback_only_when_the_content_is_private() {
        assertTrue(VoicePlaybackPrivacy.stops_on_screen_off(app_lock_on = true, lock_screen_hides_content = false, playing = true))
        assertTrue(VoicePlaybackPrivacy.stops_on_screen_off(app_lock_on = false, lock_screen_hides_content = true, playing = false))
        assertFalse(VoicePlaybackPrivacy.stops_on_screen_off(app_lock_on = false, lock_screen_hides_content = true, playing = true))
        assertFalse(VoicePlaybackPrivacy.stops_on_screen_off(app_lock_on = false, lock_screen_hides_content = false, playing = false))
    }

    @Test
    fun the_thread_keeps_the_screen_on_while_a_voice_message_plays() {
        assertTrue(VoicePlaybackPrivacy.keeps_screen_on(setting = false, voice_playing = true))
        assertTrue(VoicePlaybackPrivacy.keeps_screen_on(setting = true, voice_playing = false))
        assertFalse(VoicePlaybackPrivacy.keeps_screen_on(setting = false, voice_playing = false))
    }

    @Test
    fun relocking_the_app_stops_playback() {
        assertTrue(VoicePlaybackPrivacy.stops_on_app_lock(lock_enabled = true, locked = true))
        assertFalse(VoicePlaybackPrivacy.stops_on_app_lock(lock_enabled = true, locked = false))
        assertFalse(VoicePlaybackPrivacy.stops_on_app_lock(lock_enabled = false, locked = true))
    }

    @Test
    fun deleting_the_message_or_its_thread_stops_playback() {
        assertTrue(VoicePlaybackPrivacy.removed_by(7, 3, listOf(pending_message_delete(7, true, 3, 1L))))
        assertTrue(VoicePlaybackPrivacy.removed_by(7, 3, listOf(pending_thread_delete(3, 1L))))
        assertFalse(VoicePlaybackPrivacy.removed_by(7, 3, listOf(pending_message_delete(7, false, 3, 1L))))
        assertFalse(VoicePlaybackPrivacy.removed_by(7, 3, listOf(pending_message_delete(8, true, 3, 1L), pending_thread_delete(4, 1L))))
        assertFalse(VoicePlaybackPrivacy.removed_by(7, 0, listOf(pending_thread_delete(0, 1L))))
    }
}
