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

package org.astermail.messages.sms.send

import android.app.PendingIntent
import org.astermail.messages.sms.model.MessageBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsSenderPolicyTest {
    @Test
    fun sent_intent_is_immutable() {
        assertEquals(PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE, SmsSender.pending_flags(false, 34))
    }

    @Test
    fun delivered_intent_is_mutable_on_api_31_and_later() {
        assertEquals(PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE, SmsSender.pending_flags(true, 31))
        assertEquals(PendingIntent.FLAG_UPDATE_CURRENT, SmsSender.pending_flags(true, 30))
    }

    @Test
    fun late_success_overrides_timeout_failure_only() {
        assertTrue(SmsSender.accepts_sent_result(MessageBox.failed, SmsSender.error_code_timeout))
        assertFalse(SmsSender.accepts_sent_result(MessageBox.failed, 1))
        assertFalse(SmsSender.accepts_sent_result(null, 0))
    }

    @Test
    fun only_phone_numbers_are_sms_destinations() {
        assertTrue(SmsSender.is_sms_destination("+15550001111"))
        assertTrue(SmsSender.is_sms_destination("72345"))
        assertFalse(SmsSender.is_sms_destination("PAY@4321"))
        assertFalse(SmsSender.is_sms_destination("4321@example.com"))
        assertFalse(SmsSender.is_sms_destination("BANK"))
        assertFalse(SmsSender.is_sms_destination("+"))
        assertFalse(SmsSender.is_sms_destination("555*0100"))
        assertFalse(SmsSender.is_sms_destination("1".repeat(40)))
    }

    @Test
    fun only_messages_created_by_this_app_are_resumed() {
        assertTrue(SmsSender.is_own_message("org.astermail.messages", "org.astermail.messages"))
        assertFalse(SmsSender.is_own_message("com.example.sms", "org.astermail.messages"))
        assertFalse(SmsSender.is_own_message(null, "org.astermail.messages"))
    }
}
