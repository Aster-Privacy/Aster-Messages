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

import android.Manifest
import android.app.Application
import android.provider.Telephony
import io.mockk.every
import io.mockk.mockk
import org.astermail.messages.sms.data.ContactResolver
import org.astermail.messages.sms.data.FakeTelephonyProvider
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.send.SmsSender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SendResultTest {
    private val provider = FakeTelephonyProvider()
    private lateinit var store: MmsStore

    @Before
    fun setup() {
        val app: Application = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.READ_SMS)
        provider.register()
        val contacts = mockk<ContactResolver>(relaxed = true)
        every { contacts.lookup(any()) } returns null
        store = MmsStore(app, SmsRepository(app, contacts))
        provider.add("pdu", "_id" to 5L, "thread_id" to 1L, "date" to 1L, "msg_box" to Telephony.Mms.MESSAGE_BOX_OUTBOX)
    }

    private fun box(): Int = provider.db.rawQuery("SELECT msg_box FROM pdu WHERE _id=5", null).use {
        it.moveToFirst()
        it.getInt(0)
    }

    @Test
    fun a_late_failure_does_not_undo_a_sent_message() {
        assertFalse(MmsSentReceiver.record_result(store, 5L, true, 0, "id-1"))
        assertFalse(MmsSentReceiver.record_result(store, 5L, false, SmsSender.error_code_generic, null))
        assertEquals(Telephony.Mms.MESSAGE_BOX_SENT, box())
    }

    @Test
    fun a_failure_while_sending_marks_the_message_failed() {
        assertTrue(MmsSentReceiver.record_result(store, 5L, false, SmsSender.error_code_generic, null))
        assertEquals(MmsStore.box_failed, box())
    }

    @Test
    fun each_attempt_writes_its_own_file() {
        assertNotEquals(MmsSentReceiver.pdu_file_name(5L, 1_000L), MmsSentReceiver.pdu_file_name(5L, 2_000L))
    }
}
