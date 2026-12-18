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

import org.astermail.messages.sms.R
import org.astermail.messages.sms.send.SendResult
import org.junit.Assert.assertEquals
import org.junit.Test

class DetailsReportMessageTest {
    private val sender = listOf("5555550100")

    @Test
    fun a_report_without_a_sender_says_so() {
        assertEquals(R.string.report_spam_no_sender, report_spam_message(emptyList(), null))
    }

    @Test
    fun a_report_with_a_sender_names_the_outcome() {
        assertEquals(R.string.report_spam_done, report_spam_message(sender, null))
        assertEquals(R.string.report_spam_carrier_failed, report_spam_message(sender, SendResult.Failed("x")))
    }
}
