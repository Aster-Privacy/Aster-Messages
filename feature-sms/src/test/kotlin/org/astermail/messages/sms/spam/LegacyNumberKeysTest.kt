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

import org.astermail.messages.sms.local.UnknownDecisionEntity
import org.astermail.messages.sms.util.comparison_key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyNumberKeysTest {
    private fun key(address: String) = comparison_key(address, "US")

    private val recipients = listOf("+15551234567", "+445551234567", "+15559870001", "ACME")

    private val index = LegacyNumberKeys.index(recipients, ::key)

    @Test
    fun old_tail_key_moves_to_the_full_number() {
        assertEquals(listOf("+15559870001"), LegacyNumberKeys.rewrite(listOf("559870001"), index))
    }

    @Test
    fun old_tail_key_with_no_known_number_is_dropped() {
        assertEquals(emptyList<String>(), LegacyNumberKeys.rewrite(listOf("111222333"), index))
    }

    @Test
    fun shared_tail_keeps_each_full_number_apart() {
        val out = LegacyNumberKeys.rewrite(listOf("551234567"), index)
        assertEquals(setOf("+15551234567", "+445551234567"), out.toSet())
        assertTrue(key("+15551234567") != key("+445551234567"))
    }

    @Test
    fun full_and_text_keys_are_kept() {
        assertEquals(listOf("+15559870001", "acme"), LegacyNumberKeys.rewrite(listOf("+15559870001", "acme"), index))
    }

    @Test
    fun running_twice_gives_the_same_keys() {
        val once = LegacyNumberKeys.rewrite(listOf("559870001", "551234567", "acme", "111222333"), index)
        assertEquals(once, LegacyNumberKeys.rewrite(once, index))
    }

    @Test
    fun saved_choices_follow_the_old_key() {
        val rows = listOf(
            UnknownDecisionEntity("559870001", marked_known = true, updated_at = 5L),
            UnknownDecisionEntity("111222333", marked_known = true, updated_at = 5L),
        )
        val once = LegacyNumberKeys.rewrite_decisions(rows, index)
        assertEquals(listOf(UnknownDecisionEntity("+15559870001", marked_known = true, updated_at = 5L)), once)
        assertEquals(once, LegacyNumberKeys.rewrite_decisions(once, index))
    }

    @Test
    fun newer_choice_wins_over_a_migrated_one() {
        val rows = listOf(
            UnknownDecisionEntity("+15559870001", marked_known = false, updated_at = 9L),
            UnknownDecisionEntity("559870001", marked_known = true, updated_at = 5L),
        )
        assertEquals(
            listOf(UnknownDecisionEntity("+15559870001", marked_known = false, updated_at = 9L)),
            LegacyNumberKeys.rewrite_decisions(rows, index),
        )
    }

    @Test
    fun a_number_in_both_lists_after_migration_stays_not_spam() {
        val index = LegacyNumberKeys.index(listOf("+15551234567", "+447551234567")) { it }
        val allowed = LegacyNumberKeys.rewrite(listOf("551234567"), index)
        val flagged = LegacyNumberKeys.rewrite(listOf("+447551234567"), index)
        val (kept, spam) = LegacyNumberKeys.resolve_lists(allowed, flagged)
        assertTrue("+447551234567" in kept)
        assertFalse("+447551234567" in spam)
    }
}
