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

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class MmsPduCarrierHeadersTest {
    private val image_bytes = ByteArray(200) { (it * 3).toByte() }

    private fun group_conf(): RetrieveConf = RetrieveConf(
        transaction_id = "T-group",
        message_id = "mid-group",
        from = "+15559876543",
        to = listOf("+15551112222", "+15553334444"),
        cc = emptyList(),
        subject = null,
        date = 1_800_000_000L,
        retrieve_status = MmsPduConstants.retrieve_status_ok,
        content_type = PduContentType(MmsPduConstants.mime_multipart_mixed),
        parts = listOf(PduPart(PduContentType("image/jpeg"), "image_0", "image_0.jpg", image_bytes)),
    )

    private fun application_header(name: String, value: String): ByteArray =
        PduWriter().text_string(name).text_string(value).bytes()

    @Test
    fun retrieve_conf_with_application_headers_still_parses() {
        val encoded = MmsPdu.encode_retrieve_conf(group_conf())
        val extra = application_header("X-Carrier-Group", "1") + application_header("X-Mms-Origin", "relay")
        val bytes = encoded.copyOfRange(0, 2) + extra + encoded.copyOfRange(2, encoded.size)
        val parsed = MmsPdu.parse_retrieve_conf(bytes)
        assertNotNull(parsed)
        assertEquals(listOf("+15551112222", "+15553334444"), parsed?.to)
        assertEquals(1, parsed?.parts?.size)
        assertArrayEquals(image_bytes, parsed?.parts?.first()?.data)
    }

    @Test
    fun notification_ind_with_application_header_still_parses() {
        val ind = NotificationInd(
            transaction_id = "T-n",
            content_location = "http://mmsc.example.net/mms?id=7",
            from = "+15551234567",
            subject = null,
            message_size = 50_000L,
            expiry = 1_900_000_000L,
            message_class = "personal",
        )
        val encoded = MmsPdu.encode_notification_ind(ind)
        val bytes = encoded.copyOfRange(0, 2) + application_header("X-Carrier-Tag", "abc") + encoded.copyOfRange(2, encoded.size)
        val parsed = MmsPdu.parse_notification_ind(bytes)
        assertEquals("http://mmsc.example.net/mms?id=7", parsed?.content_location)
    }

    @Test
    fun part_with_text_header_and_binary_value_keeps_its_data() {
        val headers = PduWriter()
            .content_type(PduContentType("image/jpeg"))
            .text_string("X-Part-Flag")
            .byte(0x81)
            .byte(0x80 or MmsPduConstants.part_header_content_location)
            .text_string("photo.jpg")
            .bytes()
        val w = PduWriter()
        w.uintvar(1L)
        w.uintvar(headers.size.toLong())
        w.uintvar(image_bytes.size.toLong())
        w.raw(headers)
        w.raw(image_bytes)
        val parts = MmsPdu.read_multipart(PduReader(w.bytes()))
        assertEquals(1, parts.size)
        assertEquals("photo.jpg", parts.first().content_location)
        assertArrayEquals(image_bytes, parts.first().data)
    }
}
