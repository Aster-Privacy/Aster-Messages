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
import org.junit.Test

class SmsSegmentsTest {
    @Test
    fun empty_text_is_one_gsm7_segment() {
        val info = count_segments("")
        assertEquals(1, info.segments)
        assertEquals(160, info.remaining_in_segment)
        assertEquals(SmsEncoding.gsm7, info.encoding)
    }

    @Test
    fun one_hundred_sixty_gsm7_chars_fit_in_one_segment() {
        val info = count_segments("a".repeat(160))
        assertEquals(1, info.segments)
        assertEquals(0, info.remaining_in_segment)
    }

    @Test
    fun one_hundred_sixty_one_gsm7_chars_need_two_segments() {
        val info = count_segments("a".repeat(161))
        assertEquals(2, info.segments)
        assertEquals(306 - 161, info.remaining_in_segment)
    }

    @Test
    fun gsm7_extension_chars_count_double() {
        val info = count_segments("{}".repeat(40))
        assertEquals(SmsEncoding.gsm7, info.encoding)
        assertEquals(160, info.units_used)
        assertEquals(1, info.segments)
        assertEquals(2, count_segments("{}".repeat(40) + "a").segments)
    }

    @Test
    fun emoji_forces_ucs2() {
        val info = count_segments("hi 😀")
        assertEquals(SmsEncoding.ucs2, info.encoding)
        assertEquals(1, info.segments)
    }

    @Test
    fun gsm7_accents_stay_gsm7_but_others_switch_to_ucs2() {
        assertEquals(SmsEncoding.gsm7, count_segments("é".repeat(69) + "ß").encoding)
        val ucs = count_segments("ą".repeat(70))
        assertEquals(SmsEncoding.ucs2, ucs.encoding)
        assertEquals(1, ucs.segments)
        assertEquals(2, count_segments("ą".repeat(71)).segments)
    }

    @Test
    fun long_ucs2_text_splits_at_sixty_seven() {
        assertEquals(2, count_segments("ą".repeat(134)).segments)
        assertEquals(3, count_segments("ą".repeat(135)).segments)
    }
}
