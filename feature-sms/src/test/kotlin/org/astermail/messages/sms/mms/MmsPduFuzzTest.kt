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

import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MmsPduFuzzTest {
    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

    private fun parse_all(input: ByteArray) {
        try {
            MmsPdu.parse_notification_ind(input)
            MmsPdu.parse_retrieve_conf(input)
            MmsPdu.parse_send_conf(input)
        } catch (e: Throwable) {
            fail("parser threw ${e.javaClass.simpleName} on ${input.joinToString(" ") { "%02X".format(it) }}")
        }
    }

    private fun sample_notification(): NotificationInd = NotificationInd(
        transaction_id = "T-fuzz-1",
        content_location = "https://mmsc.example.com/m?id=7",
        from = "+15555550100",
        subject = "Fuzz subject",
        message_size = 4_096L,
        expiry = 1_900_000_000L,
        message_class = "personal",
    )

    private fun sample_retrieve_conf(parts: List<PduPart> = sample_parts()): RetrieveConf = RetrieveConf(
        transaction_id = "T-fuzz-2",
        message_id = "mid-2",
        from = "+15555550101",
        to = listOf("+15555550102"),
        cc = listOf("+15555550103"),
        subject = "Group",
        date = 1_800_000_000L,
        retrieve_status = MmsPduConstants.retrieve_status_ok,
        content_type = PduContentType(MmsPduConstants.mime_multipart_mixed),
        parts = parts,
    )

    private fun sample_parts(): List<PduPart> = listOf(
        PduPart(
            PduContentType(MmsPduConstants.mime_text_plain, mapOf("charset" to MmsPduConstants.charset_utf8.toString())),
            "text_0",
            "text_0.txt",
            "hello".toByteArray(Charsets.UTF_8),
        ),
        PduPart(PduContentType("image/png"), "image_0", "image_0.png", ByteArray(64) { it.toByte() }),
    )

    @Test
    fun empty_input_returns_null() {
        assertNull(MmsPdu.parse_notification_ind(ByteArray(0)))
        assertNull(MmsPdu.parse_retrieve_conf(ByteArray(0)))
        assertNull(MmsPdu.parse_send_conf(ByteArray(0)))
    }

    @Test
    fun single_bytes_never_throw() {
        for (value in 0..255) parse_all(bytes(value))
    }

    @Test
    fun every_header_field_with_truncated_value_never_throws() {
        for (field in 0x80..0xFF) {
            parse_all(bytes(0x8C, 0x82, field))
            parse_all(bytes(0x8C, 0x84, field, 0x1F))
            parse_all(bytes(0x8C, 0x84, field, 0x1F, 0x85))
        }
    }

    @Test
    fun seeded_random_input_never_throws() {
        val random = Random(20261003)
        repeat(3_000) {
            val length = random.nextInt(0, 160)
            val input = ByteArray(length) { random.nextInt(0, 256).toByte() }
            if (length > 1) {
                input[0] = 0x8C.toByte()
                input[1] = listOf(0x81, 0x82, 0x84)[random.nextInt(0, 3)].toByte()
            }
            parse_all(input)
        }
    }

    @Test
    fun every_truncation_of_a_valid_notification_never_throws() {
        val encoded = MmsPdu.encode_notification_ind(sample_notification())
        for (end in 0..encoded.size) parse_all(encoded.copyOf(end))
    }

    @Test
    fun every_truncation_of_a_valid_retrieve_conf_never_throws() {
        val encoded = MmsPdu.encode_retrieve_conf(sample_retrieve_conf())
        for (end in 0..encoded.size) parse_all(encoded.copyOf(end))
    }

    @Test
    fun seeded_byte_mutations_of_valid_pdus_never_throw() {
        val random = Random(7)
        val seeds = listOf(
            MmsPdu.encode_notification_ind(sample_notification()),
            MmsPdu.encode_retrieve_conf(sample_retrieve_conf()),
            MmsPdu.encode_notify_resp_ind("T-fuzz-3"),
            MmsPdu.encode_acknowledge_ind("T-fuzz-4"),
        )
        repeat(4_000) { round ->
            val mutated = seeds[round % seeds.size].copyOf()
            repeat(random.nextInt(1, 6)) {
                val index = random.nextInt(0, mutated.size)
                mutated[index] = random.nextInt(0, 256).toByte()
            }
            parse_all(mutated)
        }
    }

    @Test
    fun truncated_retrieve_conf_body_is_rejected_not_padded() {
        val encoded = MmsPdu.encode_retrieve_conf(sample_retrieve_conf())
        assertNotNull(MmsPdu.parse_retrieve_conf(encoded))
        assertNull(MmsPdu.parse_retrieve_conf(encoded.copyOf(encoded.size - 1)))
    }

    @Test
    fun more_than_max_parts_is_rejected() {
        val part = PduPart(PduContentType("image/png"), null, null, ByteArray(1))
        val too_many = List(MmsPdu.max_multipart_parts + 1) { part }
        assertNull(MmsPdu.parse_retrieve_conf(MmsPdu.encode_retrieve_conf(sample_retrieve_conf(too_many))))
        val at_limit = List(MmsPdu.max_multipart_parts) { part }
        assertEquals(MmsPdu.max_multipart_parts, MmsPdu.parse_retrieve_conf(MmsPdu.encode_retrieve_conf(sample_retrieve_conf(at_limit)))?.parts?.size)
    }

    @Test
    fun part_data_length_past_the_end_is_rejected() {
        val header = PduWriter().content_type(PduContentType("image/png")).bytes()
        val w = PduWriter()
        w.byte(MmsPduConstants.header_message_type).byte(MmsPduConstants.message_type_retrieve_conf)
        w.byte(MmsPduConstants.header_content_type).content_type(PduContentType(MmsPduConstants.mime_multipart_mixed))
        w.uintvar(1).uintvar(header.size.toLong()).uintvar(10_000).raw(header).raw(ByteArray(8))
        assertNull(MmsPdu.parse_retrieve_conf(w.bytes()))
    }

    @Test
    fun part_header_length_past_the_end_is_rejected() {
        val w = PduWriter()
        w.byte(MmsPduConstants.header_message_type).byte(MmsPduConstants.message_type_retrieve_conf)
        w.byte(MmsPduConstants.header_content_type).content_type(PduContentType(MmsPduConstants.mime_multipart_mixed))
        w.uintvar(1).uintvar(Int.MAX_VALUE.toLong()).uintvar(1).short_int(0x20).raw(ByteArray(4))
        assertNull(MmsPdu.parse_retrieve_conf(w.bytes()))
    }

    @Test
    fun declared_part_header_shorter_than_content_type_is_rejected() {
        val header = PduWriter().content_type(PduContentType("image/png", mapOf("name" to "a.png"))).bytes()
        val w = PduWriter()
        w.byte(MmsPduConstants.header_message_type).byte(MmsPduConstants.message_type_retrieve_conf)
        w.byte(MmsPduConstants.header_content_type).content_type(PduContentType(MmsPduConstants.mime_multipart_mixed))
        w.uintvar(1).uintvar(1).uintvar(2).raw(header).raw(ByteArray(2))
        assertNull(MmsPdu.parse_retrieve_conf(w.bytes()))
    }

    @Test
    fun header_field_below_0x80_is_rejected() {
        assertNull(MmsPdu.parse_notification_ind(bytes(0x8C, 0x82, 0x10, 0x00)))
    }

    @Test
    fun notification_without_location_or_transaction_is_rejected() {
        val no_location = PduWriter()
            .byte(MmsPduConstants.header_message_type).byte(MmsPduConstants.message_type_notification_ind)
            .byte(MmsPduConstants.header_transaction_id).text_string("T1")
            .bytes()
        assertNull(MmsPdu.parse_notification_ind(no_location))
        val empty_transaction = PduWriter()
            .byte(MmsPduConstants.header_message_type).byte(MmsPduConstants.message_type_notification_ind)
            .byte(MmsPduConstants.header_transaction_id).text_string("")
            .byte(MmsPduConstants.header_content_location).text_string("https://mmsc.example.com/1")
            .bytes()
        assertNull(MmsPdu.parse_notification_ind(empty_transaction))
    }

    @Test
    fun wrong_message_type_is_rejected_by_each_parser() {
        val notification = MmsPdu.encode_notification_ind(sample_notification())
        assertNull(MmsPdu.parse_retrieve_conf(notification))
        assertNull(MmsPdu.parse_send_conf(notification))
        val retrieve = MmsPdu.encode_retrieve_conf(sample_retrieve_conf())
        assertNull(MmsPdu.parse_notification_ind(retrieve))
        assertNull(MmsPdu.parse_send_conf(retrieve))
    }

    @Test
    fun from_with_zero_value_length_is_rejected() {
        val w = PduWriter()
            .byte(MmsPduConstants.header_message_type).byte(MmsPduConstants.message_type_notification_ind)
            .byte(MmsPduConstants.header_transaction_id).text_string("T1")
            .byte(MmsPduConstants.header_from).byte(0).byte(MmsPduConstants.address_present_token)
            .byte(MmsPduConstants.header_content_location).text_string("https://mmsc.example.com/1")
        assertNull(MmsPdu.parse_notification_ind(w.bytes()))
    }

    @Test
    fun insert_address_token_leaves_sender_empty() {
        val w = PduWriter()
            .byte(MmsPduConstants.header_message_type).byte(MmsPduConstants.message_type_notification_ind)
            .byte(MmsPduConstants.header_transaction_id).text_string("T1")
            .byte(MmsPduConstants.header_from).value_length(1).byte(MmsPduConstants.insert_address_token)
            .byte(MmsPduConstants.header_content_location).text_string("https://mmsc.example.com/1")
        val parsed = MmsPdu.parse_notification_ind(w.bytes())
        assertNotNull(parsed)
        assertNull(parsed?.from)
    }

    @Test
    fun outgoing_subject_drops_null_bytes() {
        val parsed = MmsPdu.parse_notification_ind(MmsPdu.encode_notification_ind(sample_notification().copy(subject = "ab\u0000cd")))
        assertEquals("abcd", parsed?.subject)
    }

    @Test
    fun unicode_rtl_and_emoji_subject_round_trips() {
        val subject = "שלום ‮txt.exe 😀 مرحبا"
        val parsed = MmsPdu.parse_notification_ind(MmsPdu.encode_notification_ind(sample_notification().copy(subject = subject)))
        assertEquals(subject, parsed?.subject)
    }

    @Test
    fun subject_with_null_byte_is_cut_at_the_terminator() {
        val encoded = MmsPdu.encode_notification_ind(sample_notification().copy(subject = "abXcd"))
        val marker = "abXcd".toByteArray(Charsets.UTF_8)
        val at = (0..encoded.size - marker.size).first { i -> marker.indices.all { encoded[i + it] == marker[it] } }
        encoded[at + 2] = 0
        val parsed = MmsPdu.parse_notification_ind(encoded)
        assertNotNull(parsed)
        assertEquals("ab", parsed?.subject)
        assertEquals("https://mmsc.example.com/m?id=7", parsed?.content_location)
    }

    @Test
    fun very_long_subject_round_trips_through_uintvar_length() {
        val subject = "s".repeat(70_000)
        val parsed = MmsPdu.parse_notification_ind(MmsPdu.encode_notification_ind(sample_notification().copy(subject = subject)))
        assertEquals(subject, parsed?.subject)
    }

    @Test
    fun empty_part_data_round_trips() {
        val empty = PduPart(PduContentType("image/png"), "empty", null, ByteArray(0))
        val parsed = MmsPdu.parse_retrieve_conf(MmsPdu.encode_retrieve_conf(sample_retrieve_conf(listOf(empty))))
        assertEquals(1, parsed?.parts?.size)
        assertEquals(0, parsed?.parts?.first()?.data?.size)
        assertEquals("empty", parsed?.parts?.first()?.content_id)
    }

    @Test
    fun part_content_id_brackets_are_trimmed() {
        val parsed = MmsPdu.parse_retrieve_conf(MmsPdu.encode_retrieve_conf(sample_retrieve_conf()))
        assertEquals(listOf("text_0", "image_0"), parsed?.parts?.map { it.content_id })
    }

    @Test
    fun traversal_like_content_location_is_carried_as_plain_data() {
        val part = PduPart(PduContentType("image/png"), "p", "../../shared_prefs/evil.xml", ByteArray(4))
        val parsed = MmsPdu.parse_retrieve_conf(MmsPdu.encode_retrieve_conf(sample_retrieve_conf(listOf(part))))
        assertEquals("../../shared_prefs/evil.xml", parsed?.parts?.first()?.name)
    }

    @Test
    fun uintvar_round_trips_for_seeded_values() {
        val random = Random(99)
        val values = listOf(0L, 1L, 127L, 128L, 16_383L, 16_384L, Int.MAX_VALUE.toLong(), (1L shl 35) - 1) +
            List(500) { random.nextLong(0, 1L shl 35) }
        for (value in values) {
            val encoded = PduWriter().uintvar(value).bytes()
            assertTrue(encoded.size <= 5)
            assertEquals(value, PduReader(encoded).read_uintvar())
        }
    }

    @Test
    fun long_int_round_trips_for_seeded_values() {
        val random = Random(17)
        val values = listOf(0L, 1L, 255L, 256L, Long.MAX_VALUE, -1L, Long.MIN_VALUE) + List(500) { random.nextLong() }
        for (value in values) {
            val reader = PduReader(PduWriter().long_int(value).bytes())
            assertEquals(value, reader.read_long_int())
            assertTrue(!reader.has_more())
        }
    }

    @Test
    fun integer_value_round_trips_short_and_long_forms() {
        for (value in listOf(0L, 5L, 127L, 128L, 1_000L, 1L shl 40)) {
            assertEquals(value, PduReader(PduWriter().integer_value(value).bytes()).read_integer_value())
        }
    }

    @Test
    fun value_length_round_trips() {
        for (value in listOf(0, 1, 30, 31, 32, 127, 128, 70_000)) {
            assertEquals(value, PduReader(PduWriter().value_length(value).bytes()).read_value_length())
        }
    }

    @Test
    fun uintvar_longer_than_six_bytes_is_rejected() {
        assertThrows(PduFormatException::class.java) {
            PduReader(bytes(0x81, 0x81, 0x81, 0x81, 0x81, 0x81, 0x01)).read_uintvar()
        }
    }

    @Test
    fun long_int_length_over_thirty_is_rejected() {
        assertThrows(PduFormatException::class.java) { PduReader(bytes(31) + ByteArray(31)).read_long_int() }
    }

    @Test
    fun value_length_above_quote_is_rejected() {
        assertThrows(PduFormatException::class.java) { PduReader(bytes(0x20)).read_value_length() }
    }

    @Test
    fun reader_bounds_are_enforced() {
        val reader = PduReader(ByteArray(4))
        assertThrows(PduFormatException::class.java) { reader.read_bytes(5) }
        assertThrows(PduFormatException::class.java) { reader.read_bytes(-1) }
        assertThrows(PduFormatException::class.java) { reader.skip(-1) }
        assertThrows(PduFormatException::class.java) { reader.skip(5) }
        assertThrows(PduFormatException::class.java) { reader.seek(5) }
        reader.skip(2)
        assertThrows(PduFormatException::class.java) { reader.seek(1) }
        assertArrayEquals(ByteArray(2), reader.read_bytes(2))
        assertThrows(PduFormatException::class.java) { reader.peek() }
        assertEquals(0, reader.remaining)
    }

    @Test
    fun text_string_without_terminator_reads_to_end() {
        assertEquals("abc", PduReader("abc".toByteArray()).read_text_string())
    }

    @Test
    fun quoted_text_prefix_is_dropped() {
        assertEquals("x", PduReader(bytes(0x22, 'x'.code, 0)).read_text_string())
        assertEquals("y", PduReader(bytes(0x7F, 'y'.code, 0)).read_text_string())
    }

    @Test
    fun unknown_content_type_code_maps_to_octet_stream() {
        assertEquals("application/octet-stream", PduReader(bytes(0xFF)).read_content_type().mime)
    }

    @Test
    fun content_type_params_round_trip() {
        val type = PduContentType(
            MmsPduConstants.mime_multipart_related,
            mapOf("type" to MmsPduConstants.mime_smil, "start" to "<smil>", "charset" to "106", "name" to "n.txt"),
        )
        val parsed = PduReader(PduWriter().content_type(type).bytes()).read_content_type()
        assertEquals(type.mime, parsed.mime)
        assertEquals(type.params, parsed.params)
        assertTrue(parsed.is_multipart)
    }

    @Test
    fun unknown_charset_param_falls_back_to_utf8_text() {
        val part = PduPart(PduContentType(MmsPduConstants.mime_text_plain, mapOf("charset" to "999999")), null, null, "hé".toByteArray(Charsets.UTF_8))
        assertEquals("hé", part.text)
        val bad = PduPart(PduContentType(MmsPduConstants.mime_text_plain, mapOf("charset" to "not-a-number")), null, null, "ok".toByteArray())
        assertEquals("ok", bad.text)
    }

    @Test
    fun strip_address_handles_malformed_values() {
        assertNull(MmsPdu.strip_address(null))
        assertNull(MmsPdu.strip_address(""))
        assertNull(MmsPdu.strip_address("   "))
        assertNull(MmsPdu.strip_address("/TYPE=PLMN"))
        assertEquals("+15555550100", MmsPdu.strip_address(" +15555550100 /TYPE=PLMN"))
        assertEquals("user@example.com", MmsPdu.strip_address("user@example.com"))
    }

    @Test
    fun pdu_address_does_not_double_suffix() {
        assertEquals("+15555550100/TYPE=PLMN", MmsPdu.pdu_address("+15555550100"))
        assertEquals("+15555550100/TYPE=PLMN", MmsPdu.pdu_address("+15555550100/TYPE=PLMN"))
        assertEquals("user@example.com", MmsPdu.pdu_address("user@example.com"))
    }

    @Test
    fun huge_generic_header_length_returns_null() {
        val crafted = bytes(0x8C, 0x82, 0xA0, 0x1F, 0x87, 0xFF, 0xFF, 0xFF, 0x7F)
        assertNull(MmsPdu.parse_notification_ind(crafted))
        assertNull(MmsPdu.parse_retrieve_conf(bytes(0x8C, 0x84, 0xA0, 0x1F, 0x87, 0xFF, 0xFF, 0xFF, 0x7F)))
        assertNull(MmsPdu.parse_send_conf(bytes(0x8C, 0x81, 0xA0, 0x1F, 0x87, 0xFF, 0xFF, 0xFF, 0x7F)))
    }

    @Test
    fun skip_and_read_bytes_reject_overflowing_counts() {
        val skip_reader = PduReader(ByteArray(8), 4)
        assertThrows(PduFormatException::class.java) { skip_reader.skip(Int.MAX_VALUE) }
        assertEquals(4, skip_reader.position)
        val read_reader = PduReader(ByteArray(8), 4)
        assertThrows(PduFormatException::class.java) { read_reader.read_bytes(Int.MAX_VALUE) }
    }
}
