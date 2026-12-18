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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsPduAddressTest {
    private fun conf(to: List<String>, cc: List<String>) = RetrieveConf(
        transaction_id = "t1",
        message_id = "m1",
        from = "+15550000001",
        to = to,
        cc = cc,
        subject = null,
        date = 1_700_000_000L,
        retrieve_status = MmsPduConstants.retrieve_status_ok,
        content_type = PduContentType(MmsPduConstants.mime_multipart_mixed),
        parts = listOf(PduPart(PduContentType(MmsPduConstants.mime_text_plain), "text0", "text0.txt", "hi".toByteArray())),
    )

    @Test
    fun recipient_lists_are_capped_when_parsed() {
        val to = (1..300).map { "+1555${it.toString().padStart(7, '0')}" }
        val cc = (301..600).map { "+1555${it.toString().padStart(7, '0')}" }
        val parsed = MmsPdu.parse_retrieve_conf(MmsPdu.encode_retrieve_conf(conf(to, cc)))
        assertNotNull(parsed)
        assertEquals(MmsPdu.max_recipients, parsed!!.to.size + parsed.cc.size)
        assertEquals(to.first(), parsed.to.first())
    }

    @Test
    fun small_recipient_lists_are_kept() {
        val parsed = MmsPdu.parse_retrieve_conf(MmsPdu.encode_retrieve_conf(conf(listOf("+15550000002"), listOf("+15550000003"))))
        assertEquals(listOf("+15550000002"), parsed!!.to)
        assertEquals(listOf("+15550000003"), parsed.cc)
    }

    @Test
    fun control_characters_are_removed_from_addresses() {
        assertEquals("+15551234", MmsPdu.strip_address("+1555\u00001234"))
        assertEquals("+15551234", MmsPdu.strip_address("+1555\n1234/TYPE=PLMN"))
    }

    @Test
    fun overlong_address_is_dropped() {
        assertNull(MmsPdu.strip_address("1".repeat(MmsPdu.max_address_chars + 1)))
        assertNotNull(MmsPdu.strip_address("1".repeat(MmsPdu.max_address_chars)))
    }

    @Test
    fun text_string_never_writes_an_inner_nul() {
        assertArrayEquals(byteArrayOf('a'.code.toByte(), 'b'.code.toByte(), 0), PduWriter().text_string("a\u0000b").bytes())
    }

    @Test
    fun nul_in_recipient_cannot_end_the_to_header_early() {
        val req = SendReq(
            transaction_id = "t2",
            to = listOf("5551234\u0000\u0096injected"),
            subject = null,
            date_seconds = 1_700_000_000L,
            expiry_seconds = 3600L,
            parts = listOf(PduPart(PduContentType(MmsPduConstants.mime_text_plain), "text0", "text0.txt", "hi".toByteArray())),
            related_start_id = null,
        )
        val bytes = MmsPdu.encode_send_req(req)
        val needle = "5551234".toByteArray()
        val index = (0..bytes.size - needle.size).firstOrNull { start -> needle.indices.all { bytes[start + it] == needle[it] } }
        assertNotNull(index)
        assertNotEquals(0.toByte(), bytes[index!! + needle.size])
        assertTrue(String(bytes, Charsets.ISO_8859_1).contains("injected/TYPE=PLMN"))
    }
}
