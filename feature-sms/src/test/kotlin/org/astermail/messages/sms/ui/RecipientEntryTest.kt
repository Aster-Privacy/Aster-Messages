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


package org.astermail.messages.sms.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class RecipientEntryTest {
    @Test
    fun a_separator_commits_the_typed_number() {
        assertEquals(recipient_entry(listOf("555"), "", "555,"), parse_recipient_entry("555,", "555", ""))
        assertEquals(recipient_entry(listOf("5551234567"), "", "(555) 123-4567;"), parse_recipient_entry("(555) 123-4567;", "(555) 123-4567", ""))
        assertEquals(recipient_entry(listOf("a@b.co"), "", "a@b.co,"), parse_recipient_entry("a@b.co,", "a@b.co", ""))
    }

    @Test
    fun text_without_a_separator_stays_a_query() {
        assertEquals(recipient_entry(emptyList(), "555", ""), parse_recipient_entry("555", "55", ""))
        assertEquals(recipient_entry(emptyList(), "5551234567", ""), parse_recipient_entry("5551234567", "", ""))
        assertEquals(recipient_entry(emptyList(), "", ""), parse_recipient_entry("", "5", ""))
    }

    @Test
    fun a_stale_consumed_prefix_never_commits_partial_numbers() {
        val consumed = "555,"
        listOf("5", "55", "555", "5551", "55512", "5551234").forEach { typed ->
            assertEquals(recipient_entry(emptyList(), typed, consumed), parse_recipient_entry(consumed + typed, typed.dropLast(1), consumed))
        }
        assertEquals(recipient_entry(listOf("5551234"), "", "555,5551234,"), parse_recipient_entry("555,5551234,", "5551234", consumed))
        assertEquals(recipient_entry(emptyList(), "66", consumed), parse_recipient_entry("555, 66", "6", consumed))
    }

    @Test
    fun the_consumed_prefix_is_dropped_once_the_field_catches_up() {
        assertEquals(recipient_entry(emptyList(), "5", ""), parse_recipient_entry("5", "", "555,"))
        assertEquals(recipient_entry(listOf("777"), "", "777,"), parse_recipient_entry("777,", "777", "555,"))
    }

    @Test
    fun a_paste_commits_every_number() {
        val pasted = "5551234567, 5559876543"
        assertEquals(recipient_entry(listOf("5551234567", "5559876543"), "", pasted), parse_recipient_entry(pasted, "", ""))
        val mixed = "5551234567;555-987-6543\n+15555550100"
        assertEquals(recipient_entry(listOf("5551234567", "5559876543", "+15555550100"), "", mixed), parse_recipient_entry(mixed, "", ""))
        assertEquals(recipient_entry(listOf("5551234567", "5559876543"), "", "5551234567,5559876543,"), parse_recipient_entry("5551234567,5559876543,", "", ""))
    }

    @Test
    fun a_trailing_partial_segment_stays_a_query() {
        assertEquals(recipient_entry(listOf("5551234567"), "ab", "5551234567,"), parse_recipient_entry("5551234567,ab", "", ""))
        assertEquals(recipient_entry(listOf("5551234567"), "55", "5551234567,"), parse_recipient_entry("5551234567, 55", "", ""))
    }

    @Test
    fun names_with_separators_stay_a_query() {
        assertEquals(recipient_entry(emptyList(), "Smith, John", ""), parse_recipient_entry("Smith, John", "", ""))
        assertEquals(recipient_entry(emptyList(), "Smith,", ""), parse_recipient_entry("Smith,", "Smith", ""))
    }

    @Test
    fun a_lone_separator_is_swallowed() {
        assertEquals(recipient_entry(emptyList(), "", ","), parse_recipient_entry(",", "", ""))
    }

    @Test
    fun pasted_addresses_needs_a_separator_and_only_addresses() {
        assertEquals(listOf("5551234567", "5559876543"), pasted_addresses("5551234567, 5559876543"))
        assertEquals(listOf("5551234567", "a@b.co"), pasted_addresses("(555) 123-4567;a@b.co\n"))
        assertEquals(emptyList<String>(), pasted_addresses("5551234567"))
        assertEquals(emptyList<String>(), pasted_addresses("Smith, John"))
        assertEquals(emptyList<String>(), pasted_addresses("5551234567, 55"))
    }
}
