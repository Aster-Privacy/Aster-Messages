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

package org.astermail.messages.sms.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream

class BackupImportGuardTest {
    private val now = 1_800_000_000_000L

    private fun drain(text: String): String =
        DeclarationRejectingStream(ByteArrayInputStream(text.toByteArray())).readBytes().decodeToString()

    @Test
    fun far_future_dates_are_cleared() {
        val sms = BackupSms(address = "+15551234567", date = 253_402_300_799_000L, type = 2, body = "hi", date_sent = 253_402_300_799_000L)
        val restored = BackupDates.sms(sms, now)
        assertEquals(0L, restored.date)
        assertEquals(0L, restored.date_sent)
    }

    @Test
    fun past_dates_are_kept() {
        val mms = BackupMms(date = now - 5_000L, date_sent = now - 6_000L, msg_box = 1, address = "+15551234567")
        val restored = BackupDates.mms(mms, now)
        assertEquals(now - 5_000L, restored.date)
        assertEquals(now - 6_000L, restored.date_sent)
    }

    @Test
    fun negative_dates_are_cleared() {
        assertEquals(0L, BackupDates.restored(-1L, now))
        assertEquals(0L, BackupDates.restored_sent(-1L, now))
    }

    @Test
    fun xml_with_a_document_type_is_refused() {
        val doc = "<?xml version=\"1.0\"?><!DOCTYPE smses [<!ENTITY a \"aaaa\">]><smses>&a;</smses>"
        assertThrows(BackupDeclarationRejected::class.java) { drain(doc) }
    }

    @Test
    fun xml_with_comments_and_cdata_is_read() {
        val doc = "<?xml version=\"1.0\"?><!--File Created--><smses><![CDATA[x]]></smses>"
        assertEquals(doc, drain(doc))
    }

    @Test
    fun far_future_dates_fall_back_to_the_sent_date() {
        val sms = BackupSms(address = "+15551234567", date = 253_402_300_799_000L, type = 1, body = "hi", date_sent = now - 6_000L)
        val mms = BackupMms(date = 253_402_300_799_000L, date_sent = now - 6_000L, msg_box = 1, address = "+15551234567")
        assertEquals(now - 6_000L, BackupDates.sms(sms, now).date)
        assertEquals(now - 6_000L, BackupDates.mms(mms, now).date)
    }

    @Test
    fun repeated_imports_restore_the_same_date() {
        val sms = BackupSms(address = "+15551234567", date = 253_402_300_799_000L, type = 1, body = "hi")
        assertEquals(BackupDates.sms(sms, now), BackupDates.sms(sms, now + 60_000L))
    }
}
