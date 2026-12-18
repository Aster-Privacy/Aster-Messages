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

package org.astermail.messages.sms.recycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecycleRulesTest {
    private val now = 1_800_000_000_000L
    private val day = RecycleRules.day_ms

    @Test
    fun entry_younger_than_thirty_days_is_kept() {
        assertFalse(RecycleRules.is_expired(now - 29 * day, now))
        assertFalse(RecycleRules.is_expired(now, now))
    }

    @Test
    fun entry_thirty_days_old_is_purged() {
        assertTrue(RecycleRules.is_expired(now - 30 * day, now))
        assertTrue(RecycleRules.is_expired(now - 45 * day, now))
    }

    @Test
    fun purge_cutoff_matches_expiry() {
        val cutoff = RecycleRules.purge_before(now)
        assertTrue(RecycleRules.is_expired(cutoff, now))
        assertFalse(RecycleRules.is_expired(cutoff + 1, now))
    }

    @Test
    fun days_left_counts_partial_days_up() {
        assertEquals(30, RecycleRules.days_left(now, now))
        assertEquals(30, RecycleRules.days_left(now - 1, now))
        assertEquals(29, RecycleRules.days_left(now - day, now))
        assertEquals(1, RecycleRules.days_left(now - 30 * day + 1, now))
    }

    @Test
    fun days_left_is_zero_once_expired() {
        assertEquals(0, RecycleRules.days_left(now - 30 * day, now))
        assertEquals(0, RecycleRules.days_left(now - 90 * day, now))
    }

    @Test
    fun days_left_clamps_future_timestamps() {
        assertEquals(30, RecycleRules.days_left(now + 10 * day, now))
    }

    @Test
    fun settle_discards_when_nothing_was_deleted() {
        assertEquals(SettleAction.discard, RecycleRules.settle_action(5, 0))
        assertEquals(SettleAction.discard, RecycleRules.settle_action(0, 0))
    }

    @Test
    fun settle_marks_partial_delete() {
        assertEquals(SettleAction.partial, RecycleRules.settle_action(5, 3))
    }

    @Test
    fun settle_keeps_full_delete() {
        assertEquals(SettleAction.keep, RecycleRules.settle_action(5, 5))
        assertEquals(SettleAction.keep, RecycleRules.settle_action(5, 7))
    }

    @Test
    fun restore_plan_orders_by_date() {
        val plan = RecycleRules.restore_plan(listOf(300L, 100L), listOf(200L))
        assertEquals(listOf(RestoreStep(false, 1), RestoreStep(true, 0), RestoreStep(false, 0)), plan)
    }

    @Test
    fun restore_plan_puts_sms_before_mms_on_tie() {
        val plan = RecycleRules.restore_plan(listOf(100L), listOf(100L))
        assertEquals(listOf(RestoreStep(false, 0), RestoreStep(true, 0)), plan)
    }

    @Test
    fun restore_plan_keeps_index_order_for_equal_dates() {
        val plan = RecycleRules.restore_plan(listOf(100L, 100L, 100L), emptyList())
        assertEquals(listOf(0, 1, 2), plan.map { it.index })
    }

    @Test
    fun restore_plan_covers_every_message() {
        val plan = RecycleRules.restore_plan(listOf(5L, 1L, 9L), listOf(3L, 7L))
        assertEquals(5, plan.size)
        assertEquals(3, plan.count { !it.is_mms })
        assertEquals(2, plan.count { it.is_mms })
    }

    @Test
    fun restore_plan_handles_empty_snapshot() {
        assertTrue(RecycleRules.restore_plan(emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun existing_sms_is_skipped_on_restore() {
        assertTrue(RecycleRules.should_skip_sms(true))
        assertFalse(RecycleRules.should_skip_sms(false))
    }

    @Test
    fun mms_is_skipped_only_for_partial_entries() {
        assertTrue(RecycleRules.should_skip_mms(partial = true, exists = true))
        assertFalse(RecycleRules.should_skip_mms(partial = false, exists = true))
        assertFalse(RecycleRules.should_skip_mms(partial = true, exists = false))
    }

    @Test
    fun only_uuid_ids_are_valid() {
        assertTrue(RecycleRules.is_valid_id("123e4567-e89b-12d3-a456-426614174000"))
        assertFalse(RecycleRules.is_valid_id("../123e4567-e89b-12d3-a456-426614174000"))
        assertFalse(RecycleRules.is_valid_id(""))
        assertFalse(RecycleRules.is_valid_id("123E4567-E89B-12D3-A456-426614174000"))
    }

    @Test
    fun only_generated_part_names_are_valid() {
        assertTrue(RecycleRules.is_valid_part_file(RecycleRules.part_file_name(42L)))
        assertFalse(RecycleRules.is_valid_part_file("../p_42"))
        assertFalse(RecycleRules.is_valid_part_file("p_"))
        assertFalse(RecycleRules.is_valid_part_file("snapshot.json"))
    }

    @Test
    fun snippet_collapses_whitespace_and_truncates() {
        assertEquals("a b c", RecycleRules.snippet("  a\n\nb\tc  "))
        assertEquals(RecycleRules.snippet_max, RecycleRules.snippet("x".repeat(500)).length)
    }

    @Test
    fun addresses_round_trip() {
        val joined = RecycleRules.join_addresses(listOf("+15550001", " +15550002 ", "+15550001", ""))
        assertEquals("+15550001~+15550002", joined)
        assertEquals(listOf("+15550001", "+15550002"), RecycleRules.split_addresses(joined))
    }

    @Test
    fun address_list_is_capped() {
        val many = (1..50).map { "+1555000$it" }
        assertEquals(RecycleRules.address_max, RecycleRules.split_addresses(RecycleRules.join_addresses(many)).size)
    }

    @Test
    fun orphan_folders_need_age_and_no_entry() {
        val folders = mapOf(
            "known" to now - 2 * RecycleRules.orphan_age_ms,
            "old" to now - 2 * RecycleRules.orphan_age_ms,
            "fresh" to now - 1000L,
        )
        assertEquals(listOf("old"), RecycleRules.orphan_folders(folders, setOf("known"), now))
    }

    @Test
    fun expired_entries_are_hidden_before_the_purge_runs() {
        val now = 100L * RecycleRules.day_ms
        val kept = RecycleRules.live(listOf(now - RecycleRules.retention_ms, now - RecycleRules.day_ms), now) { it }
        assertEquals(listOf(now - RecycleRules.day_ms), kept)
    }

    @Test
    fun snippet_drops_direction_overrides() {
        assertEquals("pay gpj.exe", RecycleRules.snippet("pay \u2066\u202egpj.exe\u2069"))
    }
}
