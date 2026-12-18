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


package org.astermail.messages.sms.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParityPrefsTest {
    @Test
    fun ascii_text_is_unchanged() {
        assertEquals("Hello there", simple_characters.apply("Hello there"))
    }

    @Test
    fun accents_are_stripped() {
        assertEquals("Cafe creme a Sao Paulo", simple_characters.apply("Café crème à São Paulo"))
    }

    @Test
    fun special_letters_are_spelled_out() {
        assertEquals("Strasse oeuvre", simple_characters.apply("Straße œuvre"))
    }

    @Test
    fun smart_punctuation_becomes_plain() {
        val input = "${Char(0x201C)}ok${Char(0x201D)} it${Char(0x2019)}s${Char(0x2026)}"
        assertEquals("\"ok\" it's...", simple_characters.apply(input))
    }

    @Test
    fun non_latin_scripts_are_kept() {
        assertEquals("Привет مرحبا 你好", simple_characters.apply("Привет مرحبا 你好"))
    }

    @Test
    fun emoji_are_kept() {
        val input = "Done \uD83D\uDC4D"
        assertEquals(input, simple_characters.apply(input))
    }

    @Test
    fun keyword_matching_ignores_case_and_accents() {
        assertTrue(keyword_matcher.matches(listOf("prize"), "You won a PRIZE today"))
        assertTrue(keyword_matcher.matches(listOf("cafe"), "Free café offer"))
        assertTrue(keyword_matcher.matches(listOf("free  gift"), "Claim your free\ngift"))
    }

    @Test
    fun keyword_matching_needs_a_hit() {
        assertFalse(keyword_matcher.matches(listOf("loan"), "See you at lunch"))
        assertFalse(keyword_matcher.matches(emptyList(), "anything"))
        assertFalse(keyword_matcher.matches(listOf("loan"), "   "))
    }

    @Test
    fun keyword_clean_rejects_blank_and_long_values() {
        assertNull(keyword_matcher.clean("   "))
        assertNull(keyword_matcher.clean("a".repeat(keyword_matcher.max_length + 1)))
        assertEquals("free gift", keyword_matcher.clean("  free   gift "))
    }

    @Test
    fun blocked_words_survive_hidden_and_lookalike_characters() {
        assertTrue(keyword_matcher.matches(listOf("prize"), "You won a pr\u200Bize"))
        assertTrue(keyword_matcher.matches(listOf("prize"), "You won a pri\u00ADze"))
        assertTrue(keyword_matcher.matches(listOf("prize"), "You won a \uFF30\uFF32\uFF29\uFF3A\uFF25"))
        assertTrue(keyword_matcher.matches(listOf("prize"), "You won a \u0440riz\u0435"))
        assertTrue(keyword_matcher.matches(listOf("free gift"), "free\u00A0gift"))
        assertFalse(keyword_matcher.matches(listOf("prize"), "You won a price"))
    }

    @Test
    fun one_letter_blocked_words_are_refused() {
        assertNull(keyword_matcher.clean("a"))
        assertNull(keyword_matcher.clean("\u200Ba\u200B"))
        assertNull(keyword_matcher.clean("\u200B\u2060"))
        assertFalse(keyword_matcher.matches(listOf("a"), "a cat sat"))
        assertFalse(keyword_matcher.matches(listOf("\u200Ba"), "a cat sat"))
    }

    @Test
    fun one_character_blocked_words_are_kept_in_ideographic_scripts() {
        assertEquals("賭", keyword_matcher.clean("賭"))
        assertEquals("한", keyword_matcher.clean("한"))
        assertTrue(keyword_matcher.matches(listOf("賭"), "今天賭博"))
        assertTrue(keyword_matcher.matches(listOf("カ"), "カジノ"))
        assertNull(keyword_matcher.clean("1"))
    }

    @Test
    fun blocked_words_drop_hidden_characters_when_saved() {
        assertEquals("prize", keyword_matcher.clean("pr\u200Bi\u2060ze"))
        assertTrue(keyword_matcher.matches(listOf("pr\u200Bize"), "You won a prize"))
    }
}
