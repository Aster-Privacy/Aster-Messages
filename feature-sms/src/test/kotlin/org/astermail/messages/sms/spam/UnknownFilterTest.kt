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

package org.astermail.messages.sms.spam

import org.astermail.messages.sms.model.Conversation
import org.astermail.messages.sms.model.MessageBox
import org.junit.Assert.assertEquals
import org.junit.Test

class UnknownFilterTest {
    private fun conversation(snippet: String, known: Boolean = false) = Conversation(
        thread_id = 7L,
        recipients = listOf("+15551234567"),
        title = "Someone",
        snippet = snippet,
        date = 1L,
        unread_count = 1,
        message_count = 1,
        is_group = false,
        archived = false,
        has_draft = false,
        last_box = MessageBox.inbox,
        is_known_contact = known,
    )

    private fun classify(
        snippet: String = "hello there",
        known: Boolean = false,
        outgoing: Boolean = false,
        marked: Boolean = false,
        filter: Boolean = true,
        latest: String = snippet,
    ) = UnknownFilter.classify(conversation(snippet, known), known, outgoing, latest, marked, filter)

    @Test
    fun unknown_sender_goes_to_unknown_when_filter_on() {
        assertEquals(Tab.unknown, classify())
    }

    @Test
    fun filter_off_puts_everything_in_main() {
        assertEquals(Tab.main, classify(filter = false))
        assertEquals(Tab.main, classify(filter = false, known = true))
        assertEquals(Tab.main, classify(filter = false, snippet = "Your code is 482193"))
    }

    @Test
    fun otp_from_unknown_short_code_stays_in_main() {
        assertEquals(Tab.main, classify(snippet = "Your code is 482193"))
        assertEquals(Tab.main, classify(snippet = "G-123456 is your verification code"))
        assertEquals(Tab.main, classify(snippet = "hello", latest = "Use 774411 as your one-time passcode"))
    }

    @Test
    fun outgoing_message_makes_main() {
        assertEquals(Tab.main, classify(outgoing = true))
    }

    @Test
    fun contact_makes_main() {
        assertEquals(Tab.main, classify(known = true))
    }

    @Test
    fun marked_known_makes_main() {
        assertEquals(Tab.main, classify(marked = true))
    }

    @Test
    fun plain_number_without_keyword_is_not_otp() {
        assertEquals(Tab.unknown, classify(snippet = "Call me at 555 1234 later"))
    }

    @Test
    fun known_flag_on_conversation_alone_is_enough() {
        val tab = UnknownFilter.classify(conversation("hi", known = true), false, false, "hi", false, true)
        assertEquals(Tab.main, tab)
    }

    @Test
    fun code_with_a_link_stays_in_unknown() {
        assertEquals(Tab.unknown, classify(snippet = "Your code is 482193. Confirm at https://bit.ly/x1"))
    }
}
