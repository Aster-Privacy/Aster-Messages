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

import org.astermail.messages.sms.data.SmsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HiddenSenderNotificationTest {
    @Test
    fun a_notification_without_a_sender_is_filed_under_the_unknown_sender() {
        assertEquals(SmsRepository.unknown_sender_address, mms_notification_thread_address(null))
        assertEquals(SmsRepository.unknown_sender_address, mms_notification_thread_address(" "))
    }

    @Test
    fun a_notification_with_a_sender_uses_that_sender() {
        assertEquals("+15550000001", mms_notification_thread_address("+15550000001"))
    }

    @Test
    fun the_retrieved_message_is_not_kept_in_the_unknown_sender_thread() {
        assertNull(mms_placeholder_thread(12L, null, "+15550000001"))
    }
}
