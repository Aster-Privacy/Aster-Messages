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

package org.astermail.messages.sms.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMatchTest {
    private fun score(address: String, query: String): Int {
        val digits = PhoneMatch.query_digits(query) ?: return 0
        return PhoneMatch.score(address, digits)
    }

    @Test
    fun query_digits_accepts_phone_punctuation_only() {
        assertEquals("14155551234", PhoneMatch.query_digits("+1 (415) 555-1234"))
        assertEquals("4155551234", PhoneMatch.query_digits("415.555.1234"))
        assertNull(PhoneMatch.query_digits("call 415"))
        assertNull(PhoneMatch.query_digits("  "))
    }

    @Test
    fun formatting_differences_still_match_exactly() {
        assertEquals(PhoneMatch.exact, score("+1 (415) 555-1234", "14155551234"))
        assertEquals(PhoneMatch.exact, score("415-555-1234", "(415) 555 1234"))
    }

    @Test
    fun country_code_is_optional() {
        assertEquals(PhoneMatch.national, score("+14155551234", "415 555 1234"))
        assertEquals(PhoneMatch.national, score("4155551234", "+1 415-555-1234"))
    }

    @Test
    fun last_seven_digits_match_local_numbers() {
        assertEquals(PhoneMatch.local, score("+1 415 555 1234", "555-1234"))
        assertEquals(PhoneMatch.local, score("555-1234", "+1 415 555 1234"))
    }

    @Test
    fun partial_number_prefix_and_contains() {
        assertEquals(PhoneMatch.prefix, score("+1 415 555 1234", "415"))
        assertEquals(PhoneMatch.prefix, score("+1 415 555 1234", "1415"))
        assertEquals(PhoneMatch.partial, score("+1 415 555 1234", "5512"))
    }

    @Test
    fun short_or_unrelated_queries_do_not_match() {
        assertEquals(0, score("+1 415 555 1234", "41"))
        assertEquals(0, score("+1 415 555 1234", "999"))
        assertEquals(0, score("AMAZON", "262"))
    }

    @Test
    fun ranking_order_is_exact_then_national_then_local_then_partial() {
        assertTrue(PhoneMatch.exact > PhoneMatch.national)
        assertTrue(PhoneMatch.national > PhoneMatch.local)
        assertTrue(PhoneMatch.local > PhoneMatch.prefix)
        assertTrue(PhoneMatch.prefix > PhoneMatch.partial)
    }
}
