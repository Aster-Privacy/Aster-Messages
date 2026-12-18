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

import org.astermail.messages.sms.settings.keyword_matcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockListFileTest {
    @Test
    fun round_trips_every_kind() {
        val contents = block_list_contents(
            numbers = listOf("+15551234567", "SHOPCO"),
            patterns = listOf("+1800*"),
            keywords = listOf("free prize"),
        )
        assertEquals(contents, block_list_file.decode(block_list_file.encode(contents)))
    }

    @Test
    fun caps_patterns_and_keywords_at_store_limits() {
        val text = buildString {
            repeat(SpamStore.max_patterns + 50) { append("pattern:+1$it*\n") }
            repeat(keyword_matcher.max_keywords + 50) { append("keyword:word$it\n") }
        }
        val decoded = block_list_file.decode(text)
        assertEquals(SpamStore.max_patterns, decoded.patterns.size)
        assertEquals(keyword_matcher.max_keywords, decoded.keywords.size)
    }

    @Test
    fun reads_comma_separated_numbers_and_crlf() {
        val decoded = block_list_file.decode("+15550001,+15550002;+15550003\r\n+15550004\r\n")
        assertEquals(listOf("+15550001", "+15550002", "+15550003", "+15550004"), decoded.numbers)
    }

    @Test
    fun drops_duplicates_blanks_and_oversized_lines() {
        val long_line = "1".repeat(block_list_file.max_entry_chars + 1)
        val decoded = block_list_file.decode("+15550001\n\n+15550001\n$long_line\nkeyword:\npattern:  \n")
        assertEquals(listOf("+15550001"), decoded.numbers)
        assertTrue(decoded.patterns.isEmpty())
        assertTrue(decoded.keywords.isEmpty())
    }

    @Test
    fun ignores_lines_with_control_characters() {
        val decoded = block_list_file.decode("+1555\u00000001\n+15550002\n")
        assertEquals(listOf("+15550002"), decoded.numbers)
    }

    @Test
    fun caps_number_count() {
        val text = (1..block_list_file.max_numbers + 10).joinToString("\n") { "+1555$it" }
        assertEquals(block_list_file.max_numbers, block_list_file.decode(text).numbers.size)
    }

    @Test
    fun sender_names_that_look_like_rules_stay_senders_after_a_round_trip() {
        val original = block_list_contents(numbers = listOf("keyword:a", "Pattern:+1", "Shop,Co", "+15555550100", "bad\nkeyword:x"))
        val decoded = block_list_file.decode(block_list_file.encode(original))
        assertEquals(listOf("keyword:a", "Pattern:+1", "Shop,Co", "+15555550100"), decoded.numbers)
        assertEquals(emptyList<String>(), decoded.patterns)
        assertEquals(emptyList<String>(), decoded.keywords)
    }
}
