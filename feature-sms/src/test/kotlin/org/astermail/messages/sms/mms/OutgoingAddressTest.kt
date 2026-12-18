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
import android.content.ContentValues
import android.database.sqlite.SQLiteFullException
import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import org.astermail.messages.sms.data.ContactResolver
import org.astermail.messages.sms.data.FakeTelephonyProvider
import org.astermail.messages.sms.data.SmsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OutgoingAddressTest {
    private val provider = FakeTelephonyProvider()
    private lateinit var store: MmsStore
    private var addr_writes = 0
    private var failing_write: ((Int) -> Uri?)? = null

    @Before
    fun setup() {
        val app: Application = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.READ_SMS)
        provider.register()
        provider.on_insert = { uri, values -> insert(uri, values) }
        val contacts = mockk<ContactResolver>(relaxed = true)
        every { contacts.lookup(any()) } returns null
        store = MmsStore(app, SmsRepository(app, contacts))
    }

    private fun insert(uri: Uri, values: ContentValues): Uri? {
        val segments = uri.pathSegments
        return when {
            segments.isEmpty() -> {
                val id = provider.db.insert("pdu", null, ContentValues().apply { put("msg_box", values.getAsInteger("msg_box")) })
                Uri.parse("content://mms/$id")
            }
            segments.last() == "part" -> {
                val id = provider.db.insert("part", null, ContentValues().apply {
                    put("mid", segments[0].toLong())
                    put("ct", values.getAsString("ct"))
                    put("text", values.getAsString("text"))
                })
                Uri.parse("content://mms/part/$id")
            }
            segments.last() == "addr" -> {
                addr_writes += 1
                val write = failing_write
                if (write != null) write(addr_writes) else Uri.parse("content://mms/${segments[0]}/addr/$addr_writes")
            }
            else -> null
        }
    }

    private fun send(): Long? = store.insert_outgoing(
        recipients = listOf("+15555550100", "+15555550101", "+15555550102"),
        subject = null,
        parts = listOf(OutgoingPart("text/plain", "text_0", "text_0.txt", "hello", null)),
        thread_id = 4L,
        sub_id = -1,
        related = false,
    )

    @Test
    fun a_refused_recipient_removes_the_message() {
        failing_write = { n -> if (n == 3) null else Uri.parse("content://mms/1/addr/$n") }
        assertNull(send())
        assertEquals(0, provider.count("pdu"))
    }

    @Test
    fun full_storage_removes_the_message() {
        failing_write = { n -> if (n == 3) throw SQLiteFullException("full") else Uri.parse("content://mms/1/addr/$n") }
        assertNull(send())
        assertEquals(0, provider.count("pdu"))
    }

    @Test
    fun every_recipient_written_keeps_the_message() {
        assertNotNull(send())
        assertEquals(1, provider.count("pdu"))
        assertEquals(4, addr_writes)
    }
}
