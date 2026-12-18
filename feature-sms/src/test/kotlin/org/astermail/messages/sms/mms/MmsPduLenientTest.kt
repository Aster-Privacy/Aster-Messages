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
import org.junit.Test

class MmsPduLenientTest {
    private val body = "hello".toByteArray(Charsets.UTF_8)

    private fun conf_with_part(headers: ByteArray): ByteArray = PduWriter()
        .byte(MmsPduConstants.header_message_type).byte(MmsPduConstants.message_type_retrieve_conf)
        .byte(MmsPduConstants.header_content_type).content_type(PduContentType(MmsPduConstants.mime_multipart_mixed))
        .uintvar(1L)
        .uintvar(headers.size.toLong())
        .uintvar(body.size.toLong())
        .raw(headers)
        .raw(body)
        .bytes()

    private fun general_type(params: ByteArray): ByteArray {
        val inner = PduWriter().short_int(0x03).raw(params).bytes()
        return PduWriter().value_length(inner.size).raw(inner).bytes()
    }

    private fun assert_text_part(bytes: ByteArray): PduPart {
        val part = MmsPdu.parse_retrieve_conf(bytes)!!.parts.single()
        assertEquals("text/plain", part.mime)
        assertArrayEquals(body, part.data)
        return part
    }

    @Test
    fun charset_given_by_name_is_understood() {
        val params = PduWriter().short_int(MmsPduConstants.param_charset).text_string("utf-16").bytes()
        val part = MmsPdu.parse_retrieve_conf(conf_with_part(general_type(params)))!!.parts.single()
        assertEquals(MmsPduConstants.charset_utf16, part.content_type.charset)
    }

    @Test
    fun untyped_parameter_with_a_long_value_does_not_reject_the_message() {
        val params = PduWriter().text_string("x-size").byte(2).byte(1).byte(2).bytes()
        assert_text_part(conf_with_part(general_type(params)))
    }

    @Test
    fun parameter_cut_short_does_not_reject_the_message() {
        val params = PduWriter().short_int(MmsPduConstants.param_charset).byte(5).byte(1).bytes()
        assert_text_part(conf_with_part(general_type(params)))
    }

    @Test
    fun unreadable_trailing_part_header_keeps_the_headers_before_it() {
        val headers = PduWriter()
            .short_int(0x03)
            .short_int(MmsPduConstants.part_header_content_location)
            .text_string("note.txt")
            .byte(0x05)
            .bytes()
        val part = assert_text_part(conf_with_part(headers))
        assertEquals("note.txt", part.content_location)
    }
}
