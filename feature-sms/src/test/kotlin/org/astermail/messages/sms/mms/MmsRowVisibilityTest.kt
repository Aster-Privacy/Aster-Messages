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

package org.astermail.messages.sms.mms

import android.provider.Telephony
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsRowVisibilityTest {
    private val inbox = Telephony.Mms.MESSAGE_BOX_INBOX
    private val sent = Telephony.Mms.MESSAGE_BOX_SENT

    @Test
    fun a_received_message_with_nothing_to_show_gets_a_placeholder() {
        assertFalse(hides_mms_row(inbox, needs_download = false, keep_empty = false, renderable = false))
        assertTrue(shows_unsupported_label(inbox, needs_download = false, renderable = false, text_empty = true, unsupported = false))
    }

    @Test
    fun an_empty_sent_message_stays_hidden() {
        assertTrue(hides_mms_row(sent, needs_download = false, keep_empty = false, renderable = false))
        assertFalse(shows_unsupported_label(sent, needs_download = false, renderable = false, text_empty = true, unsupported = false))
    }

    @Test
    fun readable_and_pending_messages_keep_their_content() {
        assertFalse(shows_unsupported_label(inbox, needs_download = false, renderable = true, text_empty = false, unsupported = false))
        assertFalse(shows_unsupported_label(inbox, needs_download = true, renderable = false, text_empty = true, unsupported = false))
        assertFalse(hides_mms_row(inbox, needs_download = true, keep_empty = false, renderable = false))
    }
}
