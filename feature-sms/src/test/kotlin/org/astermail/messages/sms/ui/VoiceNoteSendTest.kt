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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceNoteSendTest {
    @Test
    fun a_voice_note_alone_sends_at_once() {
        assertTrue(voice_note_sends_now(emptyList(), listOf("voice")))
        assertTrue(voice_note_sends_now(listOf("photo"), listOf("photo", "voice")))
    }

    @Test
    fun a_file_that_arrived_unseen_holds_the_send_for_review() {
        assertFalse(voice_note_sends_now(emptyList(), listOf("shared", "voice")))
        assertFalse(voice_note_sends_now(listOf("photo"), listOf("photo", "shared", "voice")))
        assertFalse(voice_note_sends_now(listOf("photo"), listOf("other", "voice")))
    }

    @Test
    fun a_file_that_arrived_while_recording_holds_the_send() {
        val shown = voice_note_shown(listOf("photo"), listOf("photo", "shared"))
        assertFalse(voice_note_sends_now(shown, listOf("photo", "shared", "voice")))
    }

    @Test
    fun files_shown_before_recording_are_sent_with_the_note() {
        val shown = voice_note_shown(listOf("photo"), listOf("photo"))
        assertTrue(voice_note_sends_now(shown, listOf("photo", "voice")))
        assertTrue(voice_note_sends_now(voice_note_shown(null, emptyList()), listOf("voice")))
    }
}
