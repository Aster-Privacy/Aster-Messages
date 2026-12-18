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

package org.astermail.messages.sms.ui.components

import java.time.LocalTime
import java.util.regex.Pattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadLinkScanTest {
    private fun date_link(start: Int, end: Int, body: String) = thread_link(start, end, thread_link_kind.date, body.substring(start, end))

    private fun icu_like(regex: Regex): Pattern = Pattern.compile(regex.pattern, Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CHARACTER_CLASS)

    @Test
    fun adjacent_dates_still_merge() {
        val body = "Meet Friday at 3pm please"
        val friday = body.indexOf("Friday")
        val three = body.indexOf("3pm")
        val merged = merge_date_time(body, listOf(date_link(friday, friday + 6, body), date_link(three, three + 3, body)))
        assertEquals(1, merged.size)
        assertEquals("Friday at 3pm", merged[0].value)
    }

    @Test(timeout = 5_000)
    fun long_date_chain_merges_quickly() {
        val body = "mon ".repeat(100_000)
        val links = (0 until 100_000).map { date_link(it * 4, it * 4 + 3, body) }
        val merged = merge_date_time(body, links)
        assertEquals(1, merged.size)
        assertEquals(body.length - 1, merged[0].end)
    }

    @Test(timeout = 5_000)
    fun wide_gap_is_not_merged_and_finishes_quickly() {
        val body = "mon" + " ".repeat(200_000) + "x tue"
        val tue = body.length - 3
        val merged = merge_date_time(body, listOf(date_link(0, 3, body), date_link(tue, tue + 3, body)))
        assertEquals(2, merged.size)
    }

    @Test(timeout = 5_000)
    fun occupancy_handles_many_links_quickly() {
        val taken = link_occupancy(400_000)
        var claimed = 0
        for (start in 0 until 400_000 step 4) {
            if (taken.claim(start, start + 3)) claimed++
        }
        for (start in 0 until 400_000 step 4) {
            if (taken.claim(start + 1, start + 2)) claimed++
        }
        assertEquals(100_000, claimed)
        assertTrue(taken.is_free(3, 4))
        assertFalse(taken.is_free(2, 5))
    }

    @Test
    fun scan_text_is_bounded_at_a_word_edge() {
        assertEquals("short", bounded_scan_text("short"))
        val bounded = bounded_scan_text("a ".repeat(4_000) + "b".repeat(10_000))
        assertTrue(bounded.length <= 8_192)
        assertFalse(bounded.endsWith("b"))
    }

    @Test
    fun date_patterns_ignore_non_ascii_digits() {
        val wide_hour = "\uD835\uDFD7:30 pm"
        val wide_date = "\uD835\uDFCF\uD835\uDFD0/\uD835\uDFCF\uD835\uDFD0"
        assertFalse(icu_like(time_pattern).matcher(wide_hour).find())
        assertFalse(icu_like(clock_regex).matcher(wide_hour).find())
        assertFalse(icu_like(date_pattern).matcher(wide_date).find())
        assertFalse(icu_like(slash_regex).matcher(wide_date).find())
        assertFalse(icu_like(iso_regex).matcher("\uD835\uDFD0\uD835\uDFD0\uD835\uDFD0\uD835\uDFD0-12-12").find())
        assertFalse(icu_like(month_day_regex).matcher("jan \uD835\uDFCF\uD835\uDFD0").find())
        assertFalse(icu_like(day_month_regex).matcher("\uD835\uDFCF\uD835\uDFD0 jan").find())
        assertTrue(icu_like(time_pattern).matcher("12:30 pm").find())
    }

    @Test
    fun clock_text_parses() {
        assertEquals(LocalTime.of(12, 30), parse_time("12:30 pm"))
        assertEquals(LocalTime.of(15, 0), parse_time("3pm"))
        assertEquals(LocalTime.NOON, parse_time("noon"))
        assertNull(parse_time("nothing"))
    }

    @Test
    fun flags_lookalike_symbols_and_letters() {
        assertTrue(host_needs_review("bank.example\u2215login.evil.test"))
        assertTrue(host_needs_review("bank.example\u3002test"))
        assertTrue(host_needs_review("\u0261oogle.com"))
        assertTrue(host_needs_review("bank\uFF0Eexample.com"))
        assertTrue(host_needs_review("ex\u0661mple.com"))
        assertTrue(host_needs_review("m\u00fcnchen.de"))
        assertFalse(host_needs_review("example.com"))
        assertTrue(host_needs_review("ti\u1ebfng.vn"))
    }
}
