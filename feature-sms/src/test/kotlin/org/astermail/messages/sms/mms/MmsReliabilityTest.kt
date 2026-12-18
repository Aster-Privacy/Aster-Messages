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

import android.app.Activity
import android.telephony.SmsManager
import org.astermail.messages.sms.send.SmsSender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsReliabilityTest {
    @Test
    fun purge_skips_referenced_files() {
        val cutoff = 1_000L
        assertTrue(MmsFiles.should_purge("old.jpg", 10L, cutoff, emptySet()))
        assertFalse(MmsFiles.should_purge("old.jpg", 10L, cutoff, setOf("old.jpg")))
        assertFalse(MmsFiles.should_purge("new.jpg", 5_000L, cutoff, emptySet()))
    }

    @Test
    fun referenced_names_take_last_path_segment() {
        val names = MmsFiles.referenced_names(
            listOf(
                "content://org.astermail.messages.files/mms/scheduled_1.jpg",
                "file:///data/user/0/app/cache/mms/scheduled_2.png?x=1",
                "",
            ),
        )
        assertEquals(setOf("scheduled_1.jpg", "scheduled_2.png"), names)
    }

    @Test
    fun download_retries_are_capped_with_growing_backoff() {
        assertTrue(MmsInboundHandler.should_retry_download(0))
        assertTrue(MmsInboundHandler.should_retry_download(MmsInboundHandler.max_download_attempts - 2))
        assertFalse(MmsInboundHandler.should_retry_download(MmsInboundHandler.max_download_attempts - 1))
        assertFalse(MmsInboundHandler.should_retry_download(MmsInboundHandler.max_download_attempts))
        assertTrue(MmsInboundHandler.download_backoff_ms(1) > MmsInboundHandler.download_backoff_ms(0))
        assertTrue(MmsInboundHandler.download_backoff_ms(100) > 0)
    }

    @Test
    fun sent_result_codes_map_to_known_errors() {
        assertEquals(SmsSender.error_code_no_service, MmsSentReceiver.error_code_for(SmsManager.MMS_ERROR_NO_DATA_NETWORK, null))
        assertEquals(SmsSender.error_code_invalid, MmsSentReceiver.error_code_for(SmsManager.MMS_ERROR_INVALID_APN, null))
        assertEquals(SmsSender.error_code_generic, MmsSentReceiver.error_code_for(SmsManager.MMS_ERROR_IO_ERROR, null))
        assertEquals(SmsSender.error_code_generic, MmsSentReceiver.error_code_for(SmsManager.MMS_ERROR_HTTP_FAILURE, null))
        assertEquals(SmsSender.error_code_invalid, MmsSentReceiver.error_code_for(Activity.RESULT_OK, 0xE2))
        assertEquals(SmsSender.error_code_generic, MmsSentReceiver.error_code_for(Activity.RESULT_OK, 0xC1))
        assertEquals(SmsSender.error_code_generic, MmsSentReceiver.error_code_for(12345, null))
    }

    @Test
    fun duplicate_lookup_falls_back_to_content_location() {
        val (only_tr, only_args) = MmsStore.duplicate_selection("T1", null)
        assertEquals(1, only_args.size)
        assertFalse(only_tr.contains(" OR "))
        val (both, args) = MmsStore.duplicate_selection("T1", "http://mmsc.example/abc")
        assertTrue(both.contains(" OR "))
        assertEquals(listOf("T1", "http://mmsc.example/abc"), args.toList())
    }
}
