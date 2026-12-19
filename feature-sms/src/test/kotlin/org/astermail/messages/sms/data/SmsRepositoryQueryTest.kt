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

package org.astermail.messages.sms.data

import android.Manifest
import android.app.Application
import android.provider.Telephony
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
class SmsRepositoryQueryTest {
    private val provider = FakeTelephonyProvider()
    private val base = 1_700_000_000_000L
    private lateinit var repository: SmsRepository

    @Before
    fun setup() {
        val app: Application = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.READ_SMS)
        provider.register()
        val contacts = mockk<ContactResolver>(relaxed = true)
        every { contacts.lookup(any()) } returns null
        repository = SmsRepository(app, contacts)
    }

    private fun sms(id: Long, date: Long, type: Int = Telephony.Sms.MESSAGE_TYPE_INBOX, read: Int = 1) =
        provider.add("sms", "_id" to id, "thread_id" to 1L, "address" to "+15555550100", "body" to "hello $id", "date" to date, "type" to type, "read" to read)

    private fun mms(id: Long, date: Long) =
        provider.add("pdu", "_id" to id, "thread_id" to 1L, "date" to date / 1000L, "msg_box" to Telephony.Mms.MESSAGE_BOX_INBOX)

    private fun thread(date: Long, snippet: String?) {
        provider.add("canonical_addresses", "_id" to 1L, "address" to "+15555550100")
        provider.add("threads", "_id" to 1L, "date" to date, "message_count" to 1, "recipient_ids" to "1", "snippet" to snippet)
    }

    private fun capture(sms_ids: List<Long>) = object : DeleteCapture {
        override fun capture_thread(thread_id: Long): DeleteCaptureResult = DeleteCaptureResult.captured("e", sms_ids, emptyList())
        override fun capture_message(id: Long, is_mms: Boolean): DeleteCaptureResult = DeleteCaptureResult.skipped
        override fun settle(entry_id: String?, captured: Int, deleted: Int) = Unit
    }

    @Test
    fun an_mms_received_after_the_request_counts() {
        sms(1L, base)
        assertFalse(repository.received_since(1L, base + 5_000L))
        mms(2L, base + 10_000L)
        assertTrue(repository.received_since(1L, base + 5_000L))
    }

    @Test
    fun a_reply_after_an_inbound_message_does_not_hide_it() {
        sms(1L, base + 10_000L)
        sms(2L, base + 20_000L, Telephony.Sms.MESSAGE_TYPE_SENT)
        assertTrue(repository.received_since(1L, base + 5_000L))
        assertFalse(repository.received_since(1L, base + 15_000L))
    }

    @Test
    fun an_unreadable_store_counts_as_received() {
        provider.failing.add("pdu")
        assertTrue(repository.received_since(1L, base))
    }

    @Test
    fun a_thread_with_a_message_left_is_not_reported_deleted() {
        sms(1L, base)
        sms(2L, base + 1_000L)
        sms(3L, base + 2_000L)
        repository.delete_capture = capture(listOf(1L, 2L))
        assertFalse(repository.delete_thread(1L))
        assertEquals(1, provider.count("sms"))
        repository.delete_capture = capture(listOf(3L))
        assertTrue(repository.delete_thread(1L))
        assertEquals(0, provider.count("sms"))
    }

    @Test
    fun a_failed_unread_query_is_not_an_empty_count() {
        thread(base, "hello 1")
        sms(1L, base, read = 0)
        assertEquals(mapOf(1L to 1), repository.unread_counts())
        assertEquals(1, repository.total_unread())
        provider.failing.add("pdu")
        assertNull(repository.unread_counts())
        assertNull(repository.total_unread())
        assertEquals(1, repository.conversations().single().unread_count)
    }

    @Test
    fun a_failed_part_query_does_not_drop_or_cache_the_conversation() {
        thread(base, null)
        mms(5L, base)
        provider.add("part", "_id" to 9L, "mid" to 5L, "ct" to "text/plain", "text" to "dinner at eight")
        provider.failing.add("part")
        assertEquals("", repository.conversations().single().snippet)
        provider.failing.clear()
        assertEquals("dinner at eight", repository.conversations().single().snippet)
    }

    @Test
    fun a_failed_message_query_does_not_show_an_older_snippet() {
        thread(base, null)
        sms(1L, base)
        mms(5L, base + 1_000L)
        provider.add("part", "_id" to 9L, "mid" to 5L, "ct" to "text/plain", "text" to "dinner at eight")
        provider.failing.add("pdu")
        assertEquals("", repository.conversations().single().snippet)
        provider.failing.clear()
        assertEquals("dinner at eight", repository.conversations().single().snippet)
    }

    @Test
    fun a_draft_cleared_by_a_later_message_is_hidden() {
        thread(base + 10_000L, "hello 1")
        sms(2L, base, Telephony.Sms.MESSAGE_TYPE_DRAFT)
        sms(1L, base + 10_000L, Telephony.Sms.MESSAGE_TYPE_SENT)
        assertFalse(repository.conversations().single().has_draft)
        assertNull(repository.draft_for(1L))
    }

    @Test
    fun a_blank_provider_draft_is_hidden() {
        thread(base, "hello 1")
        sms(1L, base)
        provider.add("sms", "_id" to 2L, "thread_id" to 1L, "address" to "+15555550100", "body" to "  ", "date" to base + 5_000L, "type" to Telephony.Sms.MESSAGE_TYPE_DRAFT)
        assertFalse(repository.conversations().single().has_draft)
        assertNull(repository.draft_for(1L))
    }

    @Test
    fun a_draft_newer_than_the_last_message_is_shown() {
        thread(base + 20_000L, "hello 1")
        sms(1L, base)
        sms(2L, base + 20_000L, Telephony.Sms.MESSAGE_TYPE_DRAFT)
        val conversation = repository.conversations().single()
        assertTrue(conversation.has_draft)
        assertEquals("hello 2", conversation.snippet)
        assertEquals("hello 2", repository.draft_for(1L))
    }
}
