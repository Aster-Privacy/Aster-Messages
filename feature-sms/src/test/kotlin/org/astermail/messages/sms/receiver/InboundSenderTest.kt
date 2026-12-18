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

package org.astermail.messages.sms.receiver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InboundSenderTest {
    @Test
    fun sender_comes_from_the_network_address_not_the_text() {
        assertEquals("1234", SmsDeliverReceiver.sender_address("1234", "mom@example.com"))
        assertEquals("mom@example.com Please call me", SmsDeliverReceiver.message_text("mom@example.com Please call me", "Please call me"))
    }

    @Test
    fun email_from_the_text_is_never_used_as_the_sender() {
        assertNull(SmsDeliverReceiver.sender_address(null, "mom@example.com"))
        assertEquals("+15551234567", SmsDeliverReceiver.sender_address("", "+15551234567"))
    }
}
