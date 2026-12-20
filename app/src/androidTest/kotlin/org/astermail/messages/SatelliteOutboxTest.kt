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

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.model.MessageBox
import org.astermail.messages.sms.receiver.SmsSentReceiver
import org.astermail.messages.sms.send.SmsSender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class SatelliteOutboxTest {
    @Test
    fun delayed_result_updates_the_original_outbox_row() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = SmsGraph.from(context).repository
        val id = requireNotNull(repository.insert_outgoing("2025550186", "test", -1, null, false))
        val uri = ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id)
        try {
            repository.record_satellite_send(id)
            val values = ContentValues().apply { put(Telephony.Sms.DATE, System.currentTimeMillis() - 360_000L) }
            assertEquals(1, context.contentResolver.update(uri, values, null, null))
            assertTrue(requireNotNull(repository.message_by_id(id)).satellite_pending)
            assertFalse(id in repository.stuck_outbox_ids(120_000L))
            repository.clear_satellite_send(id)
            assertTrue(id in repository.stuck_outbox_ids(120_000L))
            repository.update_sms_type(id, Telephony.Sms.MESSAGE_TYPE_FAILED, SmsSender.error_code_timeout)
            val sent = Intent(context, SmsSentReceiver::class.java).apply {
                action = SmsSentReceiver.action
                putExtra(SmsSender.extra_message_id, id)
            }
            val done = CountDownLatch(1)
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = done.countDown()
            }
            context.sendOrderedBroadcast(sent, null, receiver, null, Activity.RESULT_OK, null, null)
            assertTrue(done.await(15, TimeUnit.SECONDS))
            assertEquals(MessageBox.sent, repository.message_by_id(id)?.box)
        } finally {
            repository.clear_satellite_send(id)
            context.contentResolver.delete(uri, null, null)
        }
    }
}
