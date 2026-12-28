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

import android.telephony.SmsManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsDownloadPolicyTest {
    private val base = "http://mms.carrier.example/servlets/mms?message-id="

    private fun retrieve_header(): PduWriter = PduWriter()
        .byte(MmsPduConstants.header_message_type).byte(MmsPduConstants.message_type_retrieve_conf)
        .byte(MmsPduConstants.header_transaction_id).text_string("T9")
        .byte(MmsPduConstants.header_mms_version).byte(MmsPduConstants.mms_version_1_2)

    @Test
    fun transaction_id_completes_an_open_ended_address_when_the_carrier_asks() {
        assertEquals("${base}T123", mms_download_url(base, "T123", true))
    }

    @Test
    fun address_is_unchanged_without_the_carrier_flag_or_an_open_end() {
        assertEquals(base, mms_download_url(base, "T123", false))
        assertEquals("http://mmsc.example/abc", mms_download_url("http://mmsc.example/abc", "T123", true))
        assertEquals(base, mms_download_url(base, null, true))
        assertEquals(base, mms_download_url(base, "", true))
    }

    @Test
    fun appending_twice_gives_the_same_address() {
        val once = mms_download_url(base, "dHg=", true)
        assertEquals("${base}dHg=", once)
        assertEquals(once, mms_download_url(once, "dHg=", true))
    }

    @Test
    fun open_ended_address_is_not_a_duplicate_key() {
        val (selection, args) = MmsStore.duplicate_selection("T2", base)
        assertEquals(listOf("T2"), args.toList())
        assertFalse(selection.contains(" OR "))
    }

    @Test
    fun duplicates_are_only_looked_up_among_inbound_messages() {
        val (selection, _) = MmsStore.duplicate_selection("T2", "http://mmsc.example/abc")
        assertTrue(selection.startsWith("m_type IN (130,132) AND ("))
    }

    @Test
    fun response_goes_to_the_message_address_only_when_the_carrier_asks() {
        assertEquals("${base}T1", mms_notify_location("${base}T1", true))
        assertNull(mms_notify_location("${base}T1", false))
        assertNull(mms_notify_location(null, true))
    }

    @Test
    fun carrier_error_confirmation_is_a_permanent_failure() {
        val bytes = retrieve_header().byte(MmsPduConstants.header_retrieve_status).byte(0xE2).bytes()
        val parsed = MmsPdu.parse_retrieve_conf(bytes)
        assertNotNull(parsed)
        val failure = MmsDownloadFailures.retrieve(parsed!!.retrieve_status)
        assertEquals("C226", failure?.code)
        assertEquals(false, failure?.auto_retry)
    }

    @Test
    fun transient_carrier_errors_retry_and_success_is_not_a_failure() {
        assertEquals(true, MmsDownloadFailures.retrieve(0xC1)?.auto_retry)
        assertNull(MmsDownloadFailures.retrieve(MmsPduConstants.retrieve_status_ok))
    }

    @Test
    fun confirmation_without_a_body_or_an_error_is_unreadable() {
        assertNull(MmsPdu.parse_retrieve_conf(retrieve_header().bytes()))
    }

    @Test
    fun platform_results_become_content_free_codes() {
        assertEquals("H403", MmsDownloadFailures.platform(SmsManager.MMS_ERROR_HTTP_FAILURE, 403).code)
        assertEquals(false, MmsDownloadFailures.platform(SmsManager.MMS_ERROR_HTTP_FAILURE, 404).auto_retry)
        assertEquals("P4", MmsDownloadFailures.platform(SmsManager.MMS_ERROR_HTTP_FAILURE, 0).code)
        assertEquals("P3", MmsDownloadFailures.platform(SmsManager.MMS_ERROR_UNABLE_CONNECT_MMS, 0).code)
    }

    @Test
    fun errors_that_need_the_user_first_do_not_retry() {
        listOf(
            SmsManager.MMS_ERROR_INVALID_APN,
            SmsManager.MMS_ERROR_CONFIGURATION_ERROR,
            SmsManager.MMS_ERROR_INVALID_SUBSCRIPTION_ID,
            SmsManager.MMS_ERROR_INACTIVE_SUBSCRIPTION,
            SmsManager.MMS_ERROR_DATA_DISABLED,
            SmsManager.MMS_ERROR_MMS_DISABLED_BY_CARRIER,
        ).forEach { assertFalse("result $it", MmsDownloadFailures.platform(it, 0).auto_retry) }
    }

    @Test
    fun temporary_network_errors_still_retry() {
        listOf(
            SmsManager.MMS_ERROR_UNSPECIFIED,
            SmsManager.MMS_ERROR_UNABLE_CONNECT_MMS,
            SmsManager.MMS_ERROR_HTTP_FAILURE,
            SmsManager.MMS_ERROR_IO_ERROR,
            SmsManager.MMS_ERROR_RETRY,
            SmsManager.MMS_ERROR_NO_DATA_NETWORK,
        ).forEach { assertTrue("result $it", MmsDownloadFailures.platform(it, 0).auto_retry) }
    }

    @Test
    fun repeated_notification_retries_only_a_failed_placeholder() {
        val waiting = MmsPduConstants.message_type_notification_ind
        assertTrue(should_retry_failed_duplicate(waiting, downloading = false, failed = true))
        assertFalse(should_retry_failed_duplicate(waiting, downloading = true, failed = true))
        assertFalse(should_retry_failed_duplicate(waiting, downloading = false, failed = false))
        assertFalse(should_retry_failed_duplicate(MmsPduConstants.message_type_retrieve_conf, downloading = false, failed = true))
        assertFalse(should_retry_failed_duplicate(null, downloading = false, failed = true))
    }

    @Test
    fun long_part_names_fit_the_file_system_limit() {
        val capped = mms_part_name("写".repeat(120) + ".jpg")
        assertTrue(capped.toByteArray(Charsets.UTF_8).size <= max_part_name_bytes)
        assertTrue(capped.endsWith(".jpg"))
        assertFalse(Character.isLowSurrogate(mms_part_name("😀".repeat(80)).first()))
        assertEquals("photo.jpg", mms_part_name("photo.jpg"))
        assertEquals(max_part_name_chars, mms_part_name("a".repeat(300)).length)
    }
}
