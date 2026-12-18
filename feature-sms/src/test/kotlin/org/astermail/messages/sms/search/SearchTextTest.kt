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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTextTest {
    @Test
    fun escape_like_escapes_percent_underscore_and_backslash() {
        assertEquals("100\\% done", SearchText.escape_like("100% done"))
        assertEquals("a\\_b", SearchText.escape_like("a_b"))
        assertEquals("c:\\\\path", SearchText.escape_like("c:\\path"))
        assertEquals("plain", SearchText.escape_like("plain"))
    }

    @Test
    fun like_pattern_wraps_and_trims() {
        assertEquals("%hi\\_there%", SearchText.like_pattern("  hi_there "))
    }

    @Test
    fun snippet_centers_on_match_with_ellipses() {
        val body = "a".repeat(100) + " needle " + "b".repeat(100)
        val snippet = SearchText.snippet_around(body, "needle", radius = 10)
        assertTrue(snippet.startsWith("…"))
        assertTrue(snippet.endsWith("…"))
        assertTrue(snippet.contains("needle"))
        assertTrue(snippet.length < 40)
    }

    @Test
    fun snippet_never_splits_an_emoji() {
        val head = SearchText.snippet_around("a".repeat(9) + "😀" + "b".repeat(20), "zzz", radius = 5)
        assertTrue(head.contains("😀"))
        val around = SearchText.snippet_around("x".repeat(20) + "😀" + "abcdeneedle", "needle", radius = 6)
        assertEquals("…😀abcdeneedle", around)
    }

    @Test
    fun snippet_without_match_returns_head() {
        assertEquals("short body", SearchText.snippet_around("short body", "zzz"))
        val long = "x".repeat(200)
        val snippet = SearchText.snippet_around(long, "zzz", radius = 10)
        assertEquals(21, snippet.length)
    }

    @Test
    fun matches_is_case_insensitive_and_ignores_blank_query() {
        assertTrue(SearchText.matches("Hello World", "world"))
        assertFalse(SearchText.matches("Hello World", "   "))
    }

    @Test
    fun fold_strips_case_and_diacritics() {
        assertEquals("cafe creme", SearchText.fold("Café Crème"))
        assertEquals("strasse", SearchText.fold("Straße"))
        assertEquals("plain text", SearchText.fold("plain text"))
    }

    @Test
    fun matches_requires_all_terms_in_any_order() {
        assertTrue(SearchText.matches("See you at the café", "cafe see"))
        assertFalse(SearchText.matches("See you at the café", "cafe tomorrow"))
    }

    @Test
    fun match_ranges_map_back_to_original_text() {
        val text = "Meet at Café Noir"
        val ranges = SearchText.match_ranges(text, SearchText.terms("cafe"))
        assertEquals(1, ranges.size)
        assertEquals("Café", text.substring(ranges[0].first, ranges[0].last + 1))
    }

    @Test
    fun match_ranges_merge_overlaps() {
        assertEquals(listOf(1..5), SearchText.match_ranges("banana", listOf("ana", "na")))
    }

    @Test
    fun snippet_centers_on_later_match() {
        val body = "word ".repeat(40) + "needle " + "tail ".repeat(40)
        val snippet = SearchText.snippet_for_terms(body, listOf("needle"), 20)
        assertTrue(snippet.startsWith("…"))
        assertTrue(snippet.endsWith("…"))
        assertTrue(snippet.contains("needle"))
    }

    @Test
    fun snippet_drops_direction_overrides() {
        assertEquals("pay gpj.exe", SearchText.snippet_for_terms("pay \u202egpj.exe", listOf("pay")))
    }
}
