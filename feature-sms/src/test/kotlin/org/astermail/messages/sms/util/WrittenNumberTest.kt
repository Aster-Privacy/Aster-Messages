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
import org.junit.Assert.assertTrue
import org.junit.Test

class WrittenNumberTest {
    @Test
    fun a_plus_inside_brackets_is_kept() {
        assertEquals("+447911123456", normalize_address("(+44) 7911 123456"))
        assertEquals("+447911123456", to_e164("(+44) 7911 123456", "US"))
    }

    @Test
    fun a_bracketed_trunk_zero_after_the_country_code_is_dropped() {
        assertEquals("+491701234567", normalize_address("+49 (0)170 1234567"))
        assertEquals("+442079460000", normalize_address("+44 (0)20 7946 0000"))
        assertTrue(addresses_match("+49 (0)170 1234567", "+491701234567", "DE"))
    }

    @Test
    fun the_italian_leading_zero_is_kept() {
        assertEquals("+3901234567", normalize_address("+39 (0)1234567"))
        assertEquals("+39061234567", normalize_address("+39 (0)6 1234567"))
    }

    @Test
    fun other_numbers_are_unchanged() {
        assertEquals("+15551234567", normalize_address("+1 (555) 123-4567"))
        assertEquals("5551234567", normalize_address("(555) 123-4567"))
        assertEquals("01701234567", normalize_address("(0)170 1234567"))
        assertEquals("+4412", normalize_address("+44 + 12"))
    }
}
