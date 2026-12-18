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

import org.astermail.messages.sms.util.normalize_address
import org.astermail.messages.sms.util.readable_address
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.charset.Charset

class MmsPduJapanSenderTest {
    private val location = "http://mms.example.jp/get?id=AB12CD34"

    private fun notification(from_field: ByteArray?): ByteArray {
        val w = PduWriter()
            .byte(0x8C).byte(0x82)
            .byte(0x98).text_string("T-jp-1")
            .byte(0x8D).byte(0x92)
        if (from_field != null) w.byte(0x89).raw(from_field)
        w.byte(0x8A).byte(0x80)
            .byte(0x8E).long_int(120_000L)
            .byte(0x88).raw(relative_expiry(259_200L))
            .byte(0x83).text_string(location)
        return w.bytes()
    }

    private fun relative_expiry(seconds: Long): ByteArray {
        val inner = PduWriter().byte(0x81).long_int(seconds).bytes()
        return PduWriter().value_length(inner.size).raw(inner).bytes()
    }

    private fun present_text(text: String): ByteArray {
        val value = text.toByteArray(Charsets.US_ASCII) + 0
        return PduWriter().value_length(value.size + 1).byte(0x80).raw(value).bytes()
    }

    private fun present_charset(text: String, mib: Int, charset: String): ByteArray {
        val raw = text.toByteArray(Charset.forName(charset))
        val quoted = if (raw.isNotEmpty() && (raw[0].toInt() and 0xFF) >= 0x80) byteArrayOf(0x7F) + raw else raw
        val encoded = PduWriter().short_int(mib).raw(quoted).byte(0).bytes()
        val string = PduWriter().value_length(encoded.size).raw(encoded).bytes()
        return PduWriter().value_length(string.size + 1).byte(0x80).raw(string).bytes()
    }

    private fun parsed_from(from_field: ByteArray?): String? {
        val ind = MmsPdu.parse_notification_ind(notification(from_field))
        assertNotNull(ind)
        assertEquals(location, ind?.content_location)
        return ind?.from
    }

    private fun shown(from_field: ByteArray): String? =
        parsed_from(from_field)?.let { normalize_address(it) }?.let { readable_address(it) }

    @Test
    fun uppercase_plmn_suffix_is_removed() {
        assertEquals("09012345678", parsed_from(present_text("09012345678/TYPE=PLMN")))
    }

    @Test
    fun lowercase_plmn_suffix_is_removed() {
        assertEquals("+819012345678", parsed_from(present_text("+819012345678/type=plmn")))
        assertEquals("+819012345678", shown(present_text("+819012345678/type=plmn")))
    }

    @Test
    fun mixed_case_plmn_suffix_is_removed() {
        assertEquals("09012345678", parsed_from(present_text("09012345678/Type=Plmn")))
    }

    @Test
    fun utf8_international_number_with_separators_is_readable() {
        assertEquals("+819012345678", shown(present_charset("+81 90-1234-5678/TYPE=PLMN", 106, "UTF-8")))
    }

    @Test
    fun shift_jis_mobile_mail_address_is_readable() {
        val address = "taro.yamada.1985@mobile.example.jp"
        assertEquals(address, parsed_from(present_charset(address, 17, "Shift_JIS")))
        assertEquals(address, shown(present_charset(address, 17, "Shift_JIS")))
    }

    @Test
    fun long_mobile_mail_local_part_is_readable() {
        val address = "hanako-0123456789_abc@mobile.example.jp"
        assertEquals(address, shown(present_text(address)))
    }

    @Test
    fun iso_2022_jp_display_name_address_keeps_the_mailbox() {
        val field = present_charset("\"山田太郎\" <yamada.taro@mobile.example.jp>", 39, "ISO-2022-JP")
        assertEquals("yamada.taro@mobile.example.jp", parsed_from(field))
        assertEquals("yamada.taro@mobile.example.jp", shown(field))
    }

    @Test
    fun shift_jis_display_name_address_keeps_the_mailbox() {
        val field = present_charset("山田 <yamada@mobile.example.jp>", 17, "Shift_JIS")
        assertEquals("yamada@mobile.example.jp", parsed_from(field))
    }

    @Test
    fun insert_address_token_has_no_sender() {
        assertNull(parsed_from(byteArrayOf(0x01, 0x81.toByte())))
    }

    @Test
    fun missing_from_has_no_sender() {
        assertNull(parsed_from(null))
    }

    @Test
    fun outgoing_address_with_lowercase_suffix_is_not_suffixed_twice() {
        assertEquals("09012345678/type=plmn", MmsPdu.pdu_address("09012345678/type=plmn"))
    }
}
