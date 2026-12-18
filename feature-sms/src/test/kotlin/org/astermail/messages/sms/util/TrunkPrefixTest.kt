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
import org.junit.Assert.assertTrue
import org.junit.Test

class TrunkPrefixTest {
    @Test
    fun a_national_number_that_starts_like_the_country_code_keeps_its_area_code() {
        assertEquals("+4949411234567", to_e164("04941 1234567", "DE"))
        assertTrue(addresses_match("04941 1234567", "+4949411234567", "DE"))
    }

    @Test
    fun hungarian_and_russian_trunk_prefixes_are_dropped() {
        assertEquals("+36301234567", to_e164("06301234567", "HU"))
        assertEquals("+79161234567", to_e164("89161234567", "RU"))
        assertTrue(addresses_match("06 30 123 4567", "+36301234567", "HU"))
        assertTrue(addresses_match("8 916 123-45-67", "+79161234567", "RU"))
    }

    @Test
    fun numbers_written_with_the_country_code_and_no_plus_still_convert() {
        assertEquals("+79161234567", to_e164("79161234567", "RU"))
        assertEquals("+36301234567", to_e164("36301234567", "HU"))
        assertEquals("+447700900123", to_e164("07700 900123", "GB"))
    }

    @Test
    fun countries_without_a_trunk_prefix_show_the_plain_national_number() {
        assertEquals("612345678", national_dial_string("+34612345678", "ES"))
        assertEquals("501234567", national_dial_string("+48501234567", "PL"))
        assertEquals("06301234567", national_dial_string("+36301234567", "HU"))
        assertEquals("89161234567", national_dial_string("+79161234567", "RU"))
        assertEquals("07700900123", national_dial_string("+447700900123", "GB"))
    }

    @Test
    fun only_countries_that_dial_a_zero_use_it_for_block_patterns() {
        assertTrue(calling_code_uses_trunk_zero("44"))
        assertFalse(calling_code_uses_trunk_zero("34"))
        assertFalse(calling_code_uses_trunk_zero("48"))
    }
}
