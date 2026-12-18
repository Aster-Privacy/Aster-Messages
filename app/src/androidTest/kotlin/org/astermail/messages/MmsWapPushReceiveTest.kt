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

package org.astermail.messages

import android.provider.Telephony
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.astermail.messages.sms.SmsGraph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MmsWapPushReceiveTest {
    private val transaction = "T1WAP${System.currentTimeMillis()}"

    private fun notification_pdu(): ByteArray {
        val out = ArrayList<Byte>()
        fun bytes(vararg values: Int) = values.forEach { out.add(it.toByte()) }
        fun text(value: String) { value.toByteArray().forEach { out.add(it) }; out.add(0) }
        bytes(0x8c, 0x82)
        bytes(0x98); text(transaction)
        bytes(0x8d, 0x92)
        val from = "+15557770000/TYPE=PLMN"
        bytes(0x89, from.length + 2, 0x80); text(from)
        bytes(0x8a, 0x80)
        bytes(0x96); text("WAP push test")
        bytes(0x8e, 0x02, 0x10, 0x00)
        bytes(0x88, 0x04, 0x81, 0x02, 0x54, 0x60)
        bytes(0x83); text("http://10.0.2.2:18080/mms/$transaction")
        return out.toByteArray()
    }

    @Test
    fun notification_ind_lands_in_the_inbox_with_its_sender() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = SmsGraph.from(context)
        graph.mms_inbound.on_wap_push(notification_pdu(), 1)
        val resolver = context.contentResolver
        val projection = arrayOf(Telephony.Mms._ID, Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_TYPE, Telephony.Mms.THREAD_ID, Telephony.Mms.CONTENT_LOCATION)
        val cursor = resolver.query(Telephony.Mms.CONTENT_URI, projection, "${Telephony.Mms.TRANSACTION_ID} = ?", arrayOf(transaction), null)
        assertNotNull(cursor)
        cursor!!.use {
            assertEquals(1, it.count)
            it.moveToFirst()
            val id = it.getLong(0)
            assertEquals(Telephony.Mms.MESSAGE_BOX_INBOX, it.getInt(1))
            assertEquals(0x82, it.getInt(2))
            assert(it.getLong(3) > 0)
            assertEquals("http://10.0.2.2:18080/mms/$transaction", it.getString(4))
            val addr = resolver.query(Telephony.Mms.CONTENT_URI.buildUpon().appendPath(id.toString()).appendPath("addr").build(), arrayOf(Telephony.Mms.Addr.ADDRESS, Telephony.Mms.Addr.TYPE), null, null, null)
            assertNotNull(addr)
            addr!!.use { a ->
                assertEquals(1, a.count)
                a.moveToFirst()
                assertEquals("+15557770000", a.getString(0))
                assertEquals(137, a.getInt(1))
            }
        }
    }
}
