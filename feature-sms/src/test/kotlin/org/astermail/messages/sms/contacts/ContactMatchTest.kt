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

package org.astermail.messages.sms.contacts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactMatchTest {
    private fun matches(name: String, query: String, numbers: List<String> = emptyList()) =
        contact_match.matches(name, numbers, contact_query.parse(query))

    @Test
    fun multi_word_query_matches_word_prefixes_in_any_order() {
        assertTrue(matches("Mary-Jane Smith", "smi mary"))
        assertTrue(matches("Mary-Jane Smith", "jane"))
        assertFalse(matches("Mary-Jane Smith", "mary jones"))
    }

    @Test
    fun accents_and_case_are_folded() {
        assertTrue(matches("Zoë Ångström", "zoe angs"))
        assertTrue(matches("JOSÉ", "jose"))
    }

    @Test
    fun short_terms_need_a_word_prefix() {
        assertFalse(matches("Samantha", "an"))
        assertTrue(matches("Samantha", "man"))
    }

    @Test
    fun formatted_phone_query_matches_digits() {
        val numbers = listOf("+1 (555) 123-4567")
        assertTrue(matches("Bob", "555-123", numbers))
        assertTrue(matches("Bob", "(555) 1234", numbers))
        assertFalse(matches("Bob", "999", numbers))
    }

    @Test
    fun a_copied_number_with_country_code_matches_a_national_contact_number() {
        val numbers = listOf("(555) 123-4567")
        assertTrue(matches("Bob", "‪+1 555-123-4567‬", numbers))
        assertTrue(matches("Bob", "+15551234567", numbers))
        assertFalse(matches("Bob", "+15559876543", numbers))
    }

    @Test
    fun national_trunk_zero_matches_international_number() {
        assertTrue(matches("Alice", "07700 900", listOf("+447700900123")))
    }

    @Test
    fun mixed_query_matches_name_and_number() {
        assertTrue(matches("Bob Lee", "bob 4567", listOf("+15551234567")))
        assertFalse(matches("Bob Lee", "bob 9999", listOf("+15551234567")))
    }

    @Test
    fun blank_query_matches_nothing() {
        assertFalse(matches("Bob", "   "))
        assertFalse(matches("Bob", "5", listOf("555")))
    }

    @Test
    fun full_prefix_ranks_above_word_prefix_and_contains() {
        val query = contact_query.parse("sam")
        val full = contact_match.score("Sam Lee", emptyList(), query)
        val word = contact_match.score("Lee Sampson", emptyList(), query)
        val inner = contact_match.score("Wilsam", emptyList(), query)
        assertTrue(full > word)
        assertTrue(word > inner)
        assertTrue(inner > contact_match.no_match)
        assertEquals(contact_match.no_match, contact_match.score("Bob", emptyList(), query))
    }

    @Test
    fun phone_lookup_row_needs_the_same_full_number() {
        assertTrue(phone_lookup_row_matches("+15551234567", "(555) 123-4567", null))
        assertTrue(phone_lookup_row_matches("5551234567", null, "+15551234567"))
        assertFalse(phone_lookup_row_matches("+15551234567", "+44 5551 234567", "+445551234567"))
        assertFalse(phone_lookup_row_matches("5551234", "212-555-1234", "+12125551234"))
        assertFalse(phone_lookup_row_matches("+15551234567", null, null))
    }

    @Test
    fun sender_names_are_not_looked_up_as_numbers() {
        assertFalse(is_phone_lookup_candidate("AMAZON"))
        assertFalse(is_phone_lookup_candidate("bob@example.com"))
        assertFalse(is_phone_lookup_candidate(""))
        assertTrue(is_phone_lookup_candidate("+1 555 123 4567"))
        assertTrue(is_phone_lookup_candidate("72727"))
    }

    @Test
    fun email_rows_must_carry_the_same_address() {
        assertTrue(email_lookup_row_matches("Bob@Example.com ", "bob@example.com"))
        assertTrue(email_lookup_row_matches("Bob <bob@example.com>", "bob@example.com"))
        assertFalse(email_lookup_row_matches("bob@other.example", "bob@example.com"))
        assertFalse(email_lookup_row_matches("bob@example.com", null))
        assertFalse(email_lookup_row_matches("", ""))
    }
}
