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

import org.astermail.messages.sms.ui.is_typed_address
import org.astermail.messages.sms.ui.typed_address_value
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SendTargetsTest {
    private val copied_us = "‪+1 (555) 123-4567‬"
    private val copied_uk = "⁦+44 7700 900123⁩"

    @Test
    fun a_thread_with_no_loaded_members_falls_back_to_the_picked_number() {
        assertEquals(listOf("+15551234567"), send_targets(42L, emptyList(), "(555) 123-4567", "US"))
    }

    @Test
    fun loaded_thread_members_win_over_the_typed_text() {
        assertEquals(listOf("+15559876543"), send_targets(42L, listOf("+15559876543"), "(555) 123-4567", "US"))
        assertEquals(listOf("+15559876543"), send_targets(42L, listOf("", "+15559876543"), "", "US"))
    }

    @Test
    fun a_thread_with_no_members_and_no_typed_text_has_no_targets() {
        assertNull(send_targets(42L, emptyList(), "", "US"))
        assertNull(send_targets(0L, emptyList(), "  ", "US"))
    }

    @Test
    fun a_copied_number_with_invisible_marks_keeps_its_country_code() {
        assertEquals("+15551234567", normalize_address(copied_us))
        assertEquals("+447700900123", normalize_address(copied_uk))
        assertEquals(listOf("+447700900123"), send_targets(0L, emptyList(), copied_uk, "US"))
        assertEquals(listOf("+447700900123"), send_targets(0L, emptyList(), copied_uk, "GB"))
    }

    @Test
    fun a_copied_number_with_invisible_marks_is_a_typed_address() {
        assertTrue(is_typed_address(copied_us))
        assertTrue(is_typed_address(copied_uk))
        assertTrue(is_typed_address("555‑123‑4567"))
        assertEquals("+15551234567", typed_address_value(copied_us))
    }

    @Test
    fun several_typed_numbers_all_become_targets() {
        assertEquals(
            listOf("+15551234567", "+15559876543"),
            send_targets(0L, emptyList(), "555-123-4567; (555) 987-6543", "US"),
        )
    }

    @Test
    fun an_email_address_is_a_target() {
        assertEquals(listOf("name@example.com"), send_targets(0L, emptyList(), " name@example.com ", "US"))
    }

    @Test
    fun a_contact_name_without_a_number_is_not_a_target() {
        assertNull(send_targets(0L, emptyList(), "Alex Smith", "US"))
        assertNull(send_targets(0L, emptyList(), "555-123-4567, Alex", "US"))
        assertFalse(is_typed_address("Alex Smith"))
    }
}
