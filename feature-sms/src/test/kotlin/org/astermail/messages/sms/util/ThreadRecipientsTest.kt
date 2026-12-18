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

class ThreadRecipientsTest {
    private val self = listOf("+15550001111", "5550002222")

    @Test
    fun self_number_is_removed_from_group() {
        val result = recipients_without_self(listOf("+15551234567", "+15550001111"), self)
        assertEquals(listOf("+15551234567"), result)
    }

    @Test
    fun self_number_in_national_format_is_removed() {
        val result = recipients_without_self(listOf("(555) 000-2222", "+15559876543"), self)
        assertEquals(listOf("+15559876543"), result)
    }

    @Test
    fun message_to_self_keeps_self_so_thread_id_is_never_empty() {
        val result = recipients_without_self(listOf("+15550001111"), self)
        assertEquals(listOf("+15550001111"), result)
    }

    @Test
    fun duplicates_in_different_formats_collapse() {
        val result = recipients_without_self(listOf("+15551234567", "555-123-4567", " 15551234567 "), self)
        assertEquals(1, result.size)
    }

    @Test
    fun blank_entries_are_dropped() {
        val result = recipients_without_self(listOf("", "  ", "+15551234567"), self)
        assertEquals(listOf("+15551234567"), result)
    }

    @Test
    fun no_self_numbers_leaves_list_unchanged() {
        val result = recipients_without_self(listOf("+15551234567", "+15559876543"), emptyList())
        assertEquals(listOf("+15551234567", "+15559876543"), result)
    }

    @Test
    fun lookalike_tail_numbers_do_not_share_a_thread() {
        assertFalse(is_thread_for_address("+445551234567", listOf("+15551234567")))
        assertFalse(is_thread_for_address("3025551234", listOf("2025551234")))
        assertTrue(is_thread_for_address("(555) 123-4567", listOf("+15551234567")))
        assertFalse(is_thread_for_address("+15551234567", listOf("+15551234567", "+15559876543")))
        assertFalse(is_thread_for_address("", listOf("")))
    }

    @Test
    fun lookalike_members_are_both_kept() {
        val result = recipients_without_self(listOf("+15551234567", "+445551234567"), self)
        assertEquals(listOf("+15551234567", "+445551234567"), result)
    }
}
