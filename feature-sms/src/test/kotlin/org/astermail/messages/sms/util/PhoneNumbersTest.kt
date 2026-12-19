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

package org.astermail.messages.sms.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumbersTest {
    @Test
    fun us_number_with_formatting_becomes_e164() {
        assertEquals("+15551234567", to_e164("(555) 123-4567"))
    }

    @Test
    fun ten_digit_us_number_becomes_e164() {
        assertEquals("+15551234567", to_e164("5551234567"))
    }

    @Test
    fun eleven_digit_us_number_with_leading_one_becomes_e164() {
        assertEquals("+15551234567", to_e164("15551234567"))
    }

    @Test
    fun already_e164_is_preserved() {
        assertEquals("+447700900123", to_e164("+44 7700 900123"))
    }

    @Test
    fun uk_national_prefix_zero_is_dropped() {
        assertEquals("+447700900123", to_e164("07700 900123", "GB"))
    }

    @Test
    fun international_dialing_prefix_is_converted() {
        assertEquals("+447700900123", to_e164("011447700900123"))
        assertEquals("+447700900123", to_e164("00447700900123", "DE"))
    }

    @Test
    fun short_code_is_not_e164() {
        assertNull(to_e164("482193"))
        assertTrue(is_short_code("482193"))
    }

    @Test
    fun alphanumeric_sender_is_not_e164() {
        assertNull(to_e164("GOOGLE"))
        assertTrue(is_short_code("GOOGLE"))
    }

    @Test
    fun empty_input_is_null() {
        assertNull(to_e164(""))
        assertNull(to_e164("   "))
    }

    @Test
    fun formatted_and_raw_versions_match() {
        assertTrue(addresses_match("+1 (555) 123-4567", "5551234567"))
        assertTrue(addresses_match("15551234567", "+15551234567"))
    }

    @Test
    fun different_numbers_do_not_match() {
        assertFalse(addresses_match("+15551234567", "+15551234568"))
    }

    @Test
    fun international_numbers_in_different_countries_do_not_match() {
        assertFalse(addresses_match("+447700900123", "+33700900123"))
        assertTrue(addresses_match("+44 7700 900123", "+447700900123"))
    }

    @Test
    fun local_number_does_not_match_foreign_number_with_same_tail() {
        assertFalse(addresses_match("1234567", "+4915551234567"))
        assertFalse(addresses_match("5551234", "+12125551234"))
    }

    @Test
    fun local_number_does_not_match_a_number_with_an_area_code() {
        assertFalse(addresses_match("5551234", "2125551234"))
    }

    @Test
    fun numbers_sharing_the_last_nine_digits_do_not_match() {
        assertFalse(addresses_match("+15551234567", "+445551234567"))
        assertFalse(addresses_match("2025551234", "3025551234"))
        assertFalse(addresses_match("+491715551234", "+331715551234"))
        assertFalse(comparison_key("+15551234567") == comparison_key("+445551234567"))
    }

    @Test
    fun comparison_key_uses_the_full_number() {
        assertEquals("+15551234567", comparison_key("(555) 123-4567", "US"))
        assertEquals("+447700900123", comparison_key("07700 900123", "GB"))
        assertEquals("+447700900123", comparison_key("+44 7700 900123", "US"))
        assertTrue(addresses_match("07700 900123", "+447700900123", "GB"))
    }

    @Test
    fun alphanumeric_keys_strip_line_breaks() {
        assertEquals("bank alerts", comparison_key("Bank\nAlerts"))
        assertFalse(comparison_key("ACME\nother").contains('\n'))
    }

    @Test
    fun empty_addresses_never_match() {
        assertFalse(addresses_match("", ""))
        assertFalse(addresses_match("+", "+"))
    }

    @Test
    fun short_number_with_too_many_extra_digits_does_not_match() {
        assertFalse(addresses_match("5551234", "99992125551234"))
    }

    @Test
    fun short_codes_require_exact_match() {
        assertTrue(addresses_match("72727", "72727"))
        assertFalse(addresses_match("72727", "172727"))
    }

    @Test
    fun display_formats_north_american_numbers() {
        assertEquals("(555) 123-4567", format_for_display("5551234567"))
        assertEquals("+1 (800) 555-0199", format_for_display("18005550199"))
        assertEquals("+1 (800) 555-0199", format_for_display("+18005550199"))
        assertEquals("5556", format_for_display("5556"))
    }

    @Test
    fun display_keeps_country_code_together_for_international_numbers() {
        install_display_formatter(null)
        assertEquals("+44 7700900123", format_for_display("+447700900123"))
        assertEquals("+353 871234567", format_for_display("+353871234567"))
        assertEquals("+49 15112345678", format_for_display("+4915112345678"))
        assertEquals("+999123456789", format_for_display("+999123456789"))
    }

    @Test
    fun display_uses_platform_grouping_when_digits_match() {
        try {
            install_display_formatter { if (it == "+447700900123") "+44 7700 900123" else "+1 000" }
            assertEquals("+44 7700 900123", format_for_display("+447700900123"))
            assertEquals("+49 15112345678", format_for_display("+4915112345678"))
        } finally {
            install_display_formatter(null)
        }
    }

    @Test
    fun alphanumeric_sender_detection() {
        assertTrue(is_alphanumeric_sender("AMAZON"))
        assertTrue(is_alphanumeric_sender("Verizon Alert"))
        assertTrue(is_alphanumeric_sender("AD-HDFCBK"))
        assertFalse(is_alphanumeric_sender("+15551234567"))
        assertFalse(is_alphanumeric_sender("5556"))
        assertFalse(is_alphanumeric_sender("user@example.com"))
        assertFalse(is_alphanumeric_sender(""))
    }

    @Test
    fun short_codes_and_vanity_numbers_stay_repliable() {
        assertFalse(is_alphanumeric_sender("22000"))
        assertFalse(is_alphanumeric_sender("482193"))
        assertFalse(is_alphanumeric_sender("1-800-FLOWERS"))
        assertFalse(is_alphanumeric_sender("+1 800 FLOWERS"))
        assertTrue(is_alphanumeric_sender("Bank123"))
    }

    @Test
    fun all_alphanumeric_senders_needs_every_target() {
        assertTrue(all_alphanumeric_senders(listOf("AMAZON")))
        assertTrue(all_alphanumeric_senders(listOf("AMAZON", "GOOGLE")))
        assertFalse(all_alphanumeric_senders(listOf("AMAZON", "+15551234567")))
        assertFalse(all_alphanumeric_senders(listOf("22000")))
        assertFalse(all_alphanumeric_senders(emptyList()))
    }

    @Test
    fun sender_names_are_shown_without_direction_overrides() {
        assertEquals("My Bank", format_for_display("\u202eMy Bank\u202c"))
    }

    @Test
    fun contact_numbers_lose_the_dialed_extension() {
        assertEquals("+1 555 123 4567", dialable_part("+1 555 123 4567,,99"))
        assertEquals("+15551234567", dialable_part("+15551234567;99"))
        assertEquals("555-123-4567", dialable_part("555-123-4567 w 12#"))
    }

    @Test
    fun other_contact_numbers_are_unchanged() {
        listOf("a@b.com", "+1 (555) 123-4567", "1800 power", "22000", "*100#", "").forEach { assertEquals(it, dialable_part(it)) }
    }
}
