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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsPduTest {
    @Test
    fun notification_ind_round_trip() {
        val ind = NotificationInd(
            transaction_id = "T123abc",
            content_location = "http://mmsc.example.net/mms?id=42",
            from = "+15551234567",
            subject = "Hello",
            message_size = 24_576L,
            expiry = 1_900_000_000L,
            message_class = "personal",
        )
        val bytes = MmsPdu.encode_notification_ind(ind)
        val parsed = MmsPdu.parse_notification_ind(bytes)
        assertNotNull(parsed)
        assertEquals(ind.transaction_id, parsed?.transaction_id)
        assertEquals(ind.content_location, parsed?.content_location)
        assertEquals(ind.from, parsed?.from)
        assertEquals(ind.subject, parsed?.subject)
        assertEquals(ind.message_size, parsed?.message_size)
        assertEquals(ind.expiry, parsed?.expiry)
        assertEquals("personal", parsed?.message_class)
    }

    @Test
    fun notification_ind_hand_built_bytes() {
        val w = PduWriter()
        w.byte(MmsPduConstants.header_message_type).byte(MmsPduConstants.message_type_notification_ind)
        w.byte(MmsPduConstants.header_transaction_id).text_string("tr-1")
        w.byte(MmsPduConstants.header_mms_version).byte(MmsPduConstants.mms_version_1_2)
        val from = PduWriter().byte(MmsPduConstants.address_present_token).encoded_string("15550001111/TYPE=PLMN").bytes()
        w.byte(MmsPduConstants.header_from).value_length(from.size).raw(from)
        w.byte(MmsPduConstants.header_message_class).byte(0x80)
        w.byte(MmsPduConstants.header_message_size).long_int(1000L)
        val expiry = PduWriter().byte(MmsPduConstants.expiry_relative_token).long_int(3600L).bytes()
        w.byte(MmsPduConstants.header_expiry).value_length(expiry.size).raw(expiry)
        w.byte(MmsPduConstants.header_content_location).text_string("http://mmsc/1")
        val parsed = MmsPdu.parse_notification_ind(w.bytes())
        assertNotNull(parsed)
        assertEquals("tr-1", parsed?.transaction_id)
        assertEquals("15550001111", parsed?.from)
        assertEquals("http://mmsc/1", parsed?.content_location)
        assertEquals(1000L, parsed?.message_size)
        assertTrue((parsed?.expiry ?: 0L) > 3600L)
    }

    @Test
    fun retrieve_conf_round_trip_with_text_and_image() {
        val text = PduPart(
            PduContentType(MmsPduConstants.mime_text_plain, mapOf("charset" to MmsPduConstants.charset_utf8.toString())),
            "text_0",
            "text_0.txt",
            "hi there é".toByteArray(Charsets.UTF_8),
        )
        val image_bytes = ByteArray(300) { (it * 7).toByte() }
        val image = PduPart(PduContentType("image/jpeg"), "image_0", "image_0.jpg", image_bytes)
        val conf = RetrieveConf(
            transaction_id = "T9",
            message_id = "mid-9",
            from = "+15559876543",
            to = listOf("+15551112222"),
            cc = emptyList(),
            subject = "Photo",
            date = 1_800_000_000L,
            retrieve_status = MmsPduConstants.retrieve_status_ok,
            content_type = PduContentType(MmsPduConstants.mime_multipart_mixed),
            parts = listOf(text, image),
        )
        val bytes = MmsPdu.encode_retrieve_conf(conf)
        val parsed = MmsPdu.parse_retrieve_conf(bytes)
        assertNotNull(parsed)
        assertEquals("T9", parsed?.transaction_id)
        assertEquals("mid-9", parsed?.message_id)
        assertEquals("+15559876543", parsed?.from)
        assertEquals(listOf("+15551112222"), parsed?.to)
        assertEquals("Photo", parsed?.subject)
        assertEquals(1_800_000_000L, parsed?.date)
        assertEquals(2, parsed?.parts?.size)
        val parsed_text = parsed?.parts?.get(0)
        assertEquals(MmsPduConstants.mime_text_plain, parsed_text?.mime)
        assertEquals("text_0", parsed_text?.content_id)
        assertEquals("hi there é", parsed_text?.text)
        val parsed_image = parsed?.parts?.get(1)
        assertEquals("image/jpeg", parsed_image?.mime)
        assertEquals("image_0.jpg", parsed_image?.name)
        assertArrayEquals(image_bytes, parsed_image?.data)
    }

    @Test
    fun send_req_encodes_related_multipart() {
        val smil = PduPart(PduContentType(MmsPduConstants.mime_smil), "smil", "smil.xml", "<smil/>".toByteArray())
        val text = PduPart(PduContentType(MmsPduConstants.mime_text_plain, mapOf("charset" to "106")), "text_0", "text_0.txt", "hello".toByteArray())
        val req = SendReq("T1_2", listOf("+15550001111", "+15550002222"), null, 1_800_000_000L, 604_800L, listOf(smil, text), "smil")
        val bytes = MmsPdu.encode_send_req(req)
        assertEquals(MmsPduConstants.header_message_type, bytes[0].toInt() and 0xFF)
        assertEquals(MmsPduConstants.message_type_send_req, bytes[1].toInt() and 0xFF)
        val reader = PduReader(bytes)
        var content_type: PduContentType? = null
        var to_count = 0
        while (reader.has_more() && content_type == null) {
            when (reader.read_byte()) {
                MmsPduConstants.header_message_type, MmsPduConstants.header_mms_version, MmsPduConstants.header_delivery_report,
                MmsPduConstants.header_read_report, MmsPduConstants.header_priority -> reader.read_byte()
                MmsPduConstants.header_transaction_id -> assertEquals("T1_2", reader.read_text_string())
                MmsPduConstants.header_date -> assertEquals(1_800_000_000L, reader.read_long_int())
                MmsPduConstants.header_from -> reader.skip(reader.read_value_length())
                MmsPduConstants.header_expiry -> reader.skip(reader.read_value_length())
                MmsPduConstants.header_to -> {
                    to_count += 1
                    assertTrue(reader.read_encoded_string().endsWith("/TYPE=PLMN"))
                }
                MmsPduConstants.header_content_type -> content_type = reader.read_content_type()
                else -> reader.skip_generic_value()
            }
        }
        assertEquals(2, to_count)
        assertEquals(MmsPduConstants.mime_multipart_related, content_type?.mime)
        assertEquals("<smil>", content_type?.params?.get("start"))
        val parts = MmsPdu.read_multipart(reader)
        assertEquals(2, parts.size)
        assertEquals("smil", parts[0].content_id)
        assertEquals("hello", parts[1].text)
    }

    @Test
    fun send_conf_parses_status() {
        val w = PduWriter()
        w.byte(MmsPduConstants.header_message_type).byte(MmsPduConstants.message_type_send_conf)
        w.byte(MmsPduConstants.header_transaction_id).text_string("T7")
        w.byte(MmsPduConstants.header_mms_version).byte(MmsPduConstants.mms_version_1_2)
        w.byte(MmsPduConstants.header_response_status).byte(MmsPduConstants.response_status_ok)
        w.byte(MmsPduConstants.header_message_id).text_string("server-id")
        val conf = MmsPdu.parse_send_conf(w.bytes())
        assertNotNull(conf)
        assertEquals(MmsPduConstants.response_status_ok, conf?.response_status)
        assertEquals("server-id", conf?.message_id)
        assertNull(MmsPdu.parse_notification_ind(w.bytes()))
    }

    @Test
    fun garbage_returns_null() {
        assertNull(MmsPdu.parse_notification_ind(byteArrayOf(0x01, 0x02, 0x03)))
        assertNull(MmsPdu.parse_retrieve_conf(ByteArray(0)))
    }

    @Test
    fun multipart_count_larger_than_remaining_bytes_is_rejected() {
        val w = PduWriter()
        w.byte(MmsPduConstants.header_message_type).byte(MmsPduConstants.message_type_retrieve_conf)
        w.byte(MmsPduConstants.header_transaction_id).text_string("T9")
        w.byte(MmsPduConstants.header_mms_version).byte(MmsPduConstants.mms_version_1_2)
        w.byte(MmsPduConstants.header_content_type).content_type(PduContentType(MmsPduConstants.mime_multipart_mixed))
        val head = w.bytes()
        val huge = byteArrayOf(0x87.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0x7F)
        assertNull(MmsPdu.parse_retrieve_conf(head + huge))
        val reader = PduReader(byteArrayOf(0x7F, 0x00, 0x00))
        var rejected = false
        try {
            MmsPdu.read_multipart(reader)
        } catch (e: PduFormatException) {
            rejected = true
        }
        assertTrue(rejected)
    }

    @Test
    fun multipart_with_zero_parts_parses() {
        assertTrue(MmsPdu.read_multipart(PduReader(byteArrayOf(0x00))).isEmpty())
    }

    @Test
    fun plmn_suffix_only_for_phone_numbers() {
        assertEquals("+15551234567/TYPE=PLMN", MmsPdu.pdu_address("+15551234567"))
        assertEquals("someone@example.net", MmsPdu.pdu_address("someone@example.net"))
        assertEquals("+15551234567/TYPE=PLMN", MmsPdu.pdu_address("+15551234567/TYPE=PLMN"))
        val req = SendReq("T1", listOf("someone@example.net", "5550001"), null, 1L, 1L, emptyList(), null)
        val text = String(MmsPdu.encode_send_req(req), Charsets.ISO_8859_1)
        assertTrue(text.contains("someone@example.net "))
        assertFalse(text.contains("someone@example.net/TYPE"))
        assertTrue(text.contains("5550001/TYPE=PLMN"))
    }

    private fun subject_round_trip(subject: String): String? {
        val ind = NotificationInd("T1", "http://mmsc/1", "+15551234567", subject, 10L, 1_900_000_000L, "personal")
        return MmsPdu.parse_notification_ind(MmsPdu.encode_notification_ind(ind))?.subject
    }

    @Test
    fun non_ascii_subject_is_quoted_and_round_trips() {
        val encoded = PduWriter().encoded_string("é").bytes()
        assertEquals(5, encoded[0].toInt())
        assertEquals(0x7F, encoded[2].toInt() and 0xFF)
        assertEquals("é", PduReader(encoded).read_encoded_string())
        assertEquals("Ünïcode subject", subject_round_trip("Ünïcode subject"))
    }

    @Test
    fun subject_starting_with_a_double_quote_keeps_it() {
        assertEquals("\"Sale\" today", subject_round_trip("\"Sale\" today"))
        val plain = byteArrayOf('"'.code.toByte(), 'h'.code.toByte(), 'i'.code.toByte(), 0)
        assertEquals("\"hi", PduReader(plain).read_encoded_string())
    }

    @Test
    fun utf16_subject_is_read_past_embedded_zero_bytes() {
        listOf("Hi é", "Ā").forEach { subject ->
            val body = PduWriter().long_int(MmsPduConstants.charset_utf16.toLong()).raw(subject.toByteArray(Charsets.UTF_16BE)).byte(0).byte(0).bytes()
            val reader = PduReader(PduWriter().value_length(body.size).raw(body).byte('z'.code).bytes())
            assertEquals(subject, reader.read_encoded_string())
            assertEquals('z'.code, reader.read_byte())
        }
    }

    @Test
    fun encoded_string_longer_than_the_input_is_rejected() {
        var rejected = false
        try {
            PduReader(byteArrayOf(0x0A, 0xEA.toByte(), 'a'.code.toByte(), 0)).read_encoded_string()
        } catch (e: PduFormatException) {
            rejected = true
        }
        assertTrue(rejected)
    }

    @Test
    fun strip_address_removes_type_suffix() {
        assertEquals("+15551234567", MmsPdu.strip_address("+15551234567/TYPE=PLMN"))
        assertEquals("someone@example.net", MmsPdu.strip_address("someone@example.net"))
        assertNull(MmsPdu.strip_address(null))
    }
}
