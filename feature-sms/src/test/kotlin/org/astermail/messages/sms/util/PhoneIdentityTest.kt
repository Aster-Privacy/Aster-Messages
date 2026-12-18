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

class PhoneIdentityTest {
    @Test
    fun us_national_and_international_forms_share_identity() {
        assertEquals("+14155550123", phone_identity("(415) 555-0123", "US"))
        assertEquals("+14155550123", phone_identity("+1 415 555 0123", "US"))
        assertEquals("+14155550123", phone_identity("+1 415 555 0123", "GB"))
    }

    @Test
    fun trunk_zero_is_dropped_for_zero_prefix_countries() {
        assertEquals("+447700900123", phone_identity("07700 900123", "GB"))
        assertEquals("+447700900123", phone_identity("+44 7700 900123", "US"))
        assertEquals("+49301234567", phone_identity("030 1234567", "DE"))
        assertEquals("+33612345678", phone_identity("06 12 34 56 78", "FR"))
    }

    @Test
    fun italian_numbers_keep_the_leading_zero() {
        assertEquals("+390612345678", phone_identity("06 1234 5678", "IT"))
        assertEquals("+390612345678", phone_identity("+39 06 1234 5678", "US"))
    }

    @Test
    fun alphanumeric_and_short_codes_stay_distinct() {
        assertEquals("amazon", phone_identity("AMAZON", "US"))
        assertEquals("12345", phone_identity("12345", "US"))
        assertEquals("", phone_identity("  ", "US"))
    }

    @Test
    fun national_dial_string_uses_local_form_for_home_country() {
        assertEquals("4155550123", national_dial_string("+14155550123", "US"))
        assertEquals("07700900123", national_dial_string("+447700900123", "GB"))
        assertEquals("0612345678", national_dial_string("+33612345678", "FR"))
        assertEquals("0612345678", national_dial_string("+390612345678", "IT"))
    }

    @Test
    fun national_dial_string_keeps_foreign_numbers_international() {
        assertEquals("+447700900123", national_dial_string("+447700900123", "US"))
        assertEquals("AMAZON", national_dial_string("AMAZON", "US"))
    }

    @Test
    fun readable_address_strips_schemes_and_hides_hashes() {
        assertEquals("+14155550123", readable_address("tel:+14155550123"))
        assertEquals("+14155550123", readable_address("+1 415 555 0123@rcs.google.com"))
        assertEquals("bot@rbm.goog", readable_address("bot@rbm.goog"))
        assertEquals("AMAZON", readable_address("AMAZON"))
        assertNull(readable_address("a3f9c2e1b7d84f0e9a1c"))
        assertNull(readable_address("   "))
    }

    @Test
    fun readable_address_keeps_long_mobile_mail_addresses() {
        assertEquals("taro.yamada.1985@mobile.example.jp", readable_address("taro.yamada.1985@mobile.example.jp"))
        assertEquals("hanako-0123456789_abc@mobile.example.jp", readable_address("hanako-0123456789_abc@mobile.example.jp"))
        assertNull(readable_address("a3f9c2e1b7d84f0e9a1c@relay.example.com"))
    }

    @Test
    fun readable_address_strips_type_suffix_in_any_case() {
        assertEquals("+819012345678", readable_address("+819012345678/type=plmn"))
        assertEquals("09012345678", readable_address("09012345678/TYPE=PLMN"))
    }

    @Test
    fun readable_address_uses_the_mailbox_of_a_display_name_address() {
        assertEquals("yamada@mobile.example.jp", readable_address("\"Yamada\" <yamada@mobile.example.jp>"))
    }

    @Test
    fun only_a_closing_mailbox_outside_quotes_replaces_the_whole_address() {
        val quoted = "\"<+18005551234>\"@evil.example"
        assertEquals(quoted, plain_mms_address(quoted))
        assertEquals("<+18005551234>@evil.example", plain_mms_address("<+18005551234>@evil.example"))
        assertEquals("\"<+18005551234>", plain_mms_address("\"<+18005551234>"))
        assertEquals("+18005551234", plain_mms_address("\"Shop\" <+18005551234>"))
        assertEquals("+18005551234", plain_mms_address("Shop <+18005551234/TYPE=PLMN>"))
        assertEquals("+18005551234", plain_mms_address("Shop <+18005551234>/TYPE=PLMN"))
    }

    @Test
    fun only_known_network_domains_reduce_an_address_to_its_number() {
        assertEquals("8004321000@rcs.evil.example", readable_address("8004321000@rcs.evil.example"))
        assertEquals("8004321000@ims.evil.example", readable_address("8004321000@ims.evil.example"))
        assertEquals("8004321000@rcs.google.com.evil.example", readable_address("8004321000@rcs.google.com.evil.example"))
        assertEquals("+18004321000", readable_address("+18004321000@ims.mnc260.mcc310.3gppnetwork.org"))
    }

    @Test
    fun opaque_ids_need_length_and_digits() {
        assertTrue(is_opaque_id("a3f9c2e1b7d84f0e9a1c"))
        assertFalse(is_opaque_id("Google Verify"))
        assertFalse(is_opaque_id("BANKALERTS"))
    }

    @Test
    fun numeric_mailboxes_outside_network_domains_stay_email_addresses() {
        assertEquals("12125551234@evil.example", readable_address("12125551234@evil.example"))
        assertEquals("22000@any-domain.example", readable_address("22000@any-domain.example"))
        assertEquals("+14155550123", readable_address("sip:+14155550123@ims.mnc001.mcc310.3gppnetwork.org"))
    }

    @Test
    fun type_marker_inside_an_email_address_is_kept() {
        assertEquals("+15551234567/TYPE=PLMN@evil.example", plain_mms_address("+15551234567/TYPE=PLMN@evil.example"))
        assertEquals("+15551234567", plain_mms_address("+15551234567/TYPE=PLMN"))
        assertEquals("10.0.0.1/TYPE=IPv4".substringBefore('/'), plain_mms_address("10.0.0.1/TYPE=IPv4"))
    }

    @Test
    fun numbers_typed_with_other_digit_scripts_match_ascii_numbers() {
        assertEquals("+15551234567", normalize_address("+\u0661\u0665\u0665\u0665\u0661\u0662\u0663\u0664\u0665\u0666\u0667"))
        assertEquals("09121234567", normalize_address("\u06F0\u06F9\u06F1\u06F2\u06F1\u06F2\u06F3\u06F4\u06F5\u06F6\u06F7"))
        assertTrue(org.astermail.messages.sms.spam.BlockPatterns.matches("\u0661\u0668\u0660\u0660", "18005551234"))
    }
}
