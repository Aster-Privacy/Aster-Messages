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

package org.astermail.messages.sms.spam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockPatternsTest {
    @Test
    fun clean_strips_formatting_and_keeps_leading_plus() {
        assertEquals("+1800", BlockPatterns.clean(" +1 (800) "))
        assertEquals("800", BlockPatterns.clean("8-0-0"))
    }

    @Test
    fun clean_rejects_too_short_patterns() {
        assertNull(BlockPatterns.clean("1"))
        assertNull(BlockPatterns.clean("  "))
    }

    @Test
    fun international_pattern_matches_international_number() {
        assertTrue(BlockPatterns.matches("+1800", "+18005551234"))
        assertFalse(BlockPatterns.matches("+1800", "+18885551234"))
    }

    @Test
    fun national_pattern_matches_north_american_number_in_e164() {
        assertTrue(BlockPatterns.matches("800", "+18005551234"))
        assertTrue(BlockPatterns.matches("800", "(800) 555-1234"))
    }

    @Test
    fun national_pattern_does_not_leak_into_other_countries() {
        assertFalse(BlockPatterns.matches("800", "+447800123456"))
    }

    @Test
    fun trunk_prefix_pattern_matches_international_form() {
        assertTrue(BlockPatterns.matches("0800", "+44800123456"))
    }

    @Test
    fun trunk_prefix_pattern_stays_in_home_country() {
        assertTrue(BlockPatterns.matches("0161", "+441612345678", "GB"))
        assertFalse(BlockPatterns.matches("0161", "+31612345678", "GB"))
        assertFalse(BlockPatterns.matches("0161", "+31612345678"))
        assertFalse(BlockPatterns.matches("020", "+12025551234", "GB"))
        assertFalse(BlockPatterns.matches("020", "+12025551234"))
    }

    @Test
    fun national_pattern_ignores_matching_country_code() {
        assertTrue(BlockPatterns.matches("202", "+12025551234", "US"))
        assertFalse(BlockPatterns.matches("202", "+20212345678", "US"))
        assertFalse(BlockPatterns.matches("202", "+20212345678"))
        assertTrue(BlockPatterns.matches("1800", "+18005551234", "US"))
    }

    @Test
    fun international_pattern_matches_national_address() {
        assertTrue(BlockPatterns.matches("+44770", "07700900123", "GB"))
        assertFalse(BlockPatterns.matches("+44770", "07700900123", "FR"))
    }

    @Test
    fun sender_name_pattern_matches_case_insensitively() {
        assertTrue(BlockPatterns.matches("promo", "PROMO-SHOP"))
        assertFalse(BlockPatterns.matches("promo", "+15551234567"))
        assertFalse(BlockPatterns.matches("555", "PROMO555"))
    }

    @Test
    fun matches_any_checks_every_pattern() {
        assertTrue(BlockPatterns.matches_any(listOf("+44", "900"), "9005551234"))
        assertFalse(BlockPatterns.matches_any(emptyList(), "9005551234"))
    }
}
