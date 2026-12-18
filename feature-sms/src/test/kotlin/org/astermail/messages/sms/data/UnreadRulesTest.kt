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

package org.astermail.messages.sms.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnreadRulesTest {
    @Test
    fun reply_after_incoming_clears_thread() {
        val incoming = listOf(UnreadRow(7, 1_000), UnreadRow(7, 2_000))
        assertTrue(unread_after_reply(incoming, mapOf(7L to 3_000L)).isEmpty())
    }

    @Test
    fun incoming_after_reply_still_counts() {
        val incoming = listOf(UnreadRow(7, 1_000), UnreadRow(7, 4_000), UnreadRow(9, 500))
        val counts = unread_after_reply(incoming, mapOf(7L to 3_000L))
        assertEquals(1, counts[7L])
        assertEquals(1, counts[9L])
    }

    @Test
    fun unread_after_reply_drops_invalid_threads() {
        val counts = unread_after_reply(listOf(UnreadRow(0, 10), UnreadRow(-3, 10)), emptyMap())
        assertTrue(counts.isEmpty())
    }

    @Test
    fun sms_before_selection_uses_date_then_id() {
        val (selection, args) = sms_before_selection(5_000L, 42L)
        assertEquals("(date<? OR (date=? AND _id<?))", selection)
        assertEquals(listOf("5000", "5000", "42"), args.toList())
    }

    @Test
    fun mms_before_selection_converts_to_seconds() {
        val (exact, exact_args) = mms_before_selection(5_000L, 42L)
        assertEquals("(date<? OR (date=? AND _id<?))", exact)
        assertEquals(listOf("5", "5", "42"), exact_args.toList())
        val (partial, partial_args) = mms_before_selection(5_250L, 42L)
        assertEquals("date<=?", partial)
        assertEquals(listOf("5"), partial_args.toList())
    }
    @Test
    fun unread_inbox_sms_counts() {
        assertTrue(sms_counts_as_unread(read = 0, type = sms_type_inbox))
    }

    @Test
    fun read_or_outgoing_sms_does_not_count() {
        assertFalse(sms_counts_as_unread(read = 1, type = sms_type_inbox))
        assertFalse(sms_counts_as_unread(read = 0, type = 2))
        assertFalse(sms_counts_as_unread(read = 0, type = 4))
        assertFalse(sms_counts_as_unread(read = 0, type = 5))
    }

    @Test
    fun unread_inbox_mms_counts_for_visible_types_only() {
        assertTrue(mms_counts_as_unread(read = 0, box = mms_box_inbox, m_type = mms_type_retrieve_conf))
        assertTrue(mms_counts_as_unread(read = 0, box = mms_box_inbox, m_type = mms_type_notification_ind))
        assertFalse(mms_counts_as_unread(read = 0, box = mms_box_inbox, m_type = 134))
        assertFalse(mms_counts_as_unread(read = 0, box = mms_box_inbox, m_type = 136))
        assertFalse(mms_counts_as_unread(read = 1, box = mms_box_inbox, m_type = mms_type_retrieve_conf))
        assertFalse(mms_counts_as_unread(read = 0, box = 2, m_type = mms_type_retrieve_conf))
    }

    @Test
    fun unread_mms_selection_lists_visible_types() {
        assertEquals("130,132", unread_mms_types)
    }

    @Test
    fun tally_groups_by_thread_and_skips_orphans() {
        val counts = tally_unread(listOf(5L, 5L, 7L, 0L, -1L, 5L))
        assertEquals(mapOf(5L to 3, 7L to 1), counts)
    }

    @Test
    fun retrieved_mms_keeps_placeholder_thread_for_direct_messages() {
        var looked_up = false
        val thread = retrieved_mms_thread(placeholder_thread = 42L, other_recipient_count = 0) {
            looked_up = true
            99L
        }
        assertEquals(42L, thread)
        assertFalse(looked_up)
    }

    @Test
    fun retrieved_mms_resolves_group_thread_from_participants() {
        val thread = retrieved_mms_thread(placeholder_thread = 42L, other_recipient_count = 3) { 99L }
        assertEquals(99L, thread)
    }

    @Test
    fun retrieved_mms_with_one_other_recipient_uses_the_group_thread() {
        assertEquals(99L, retrieved_mms_thread(placeholder_thread = 42L, other_recipient_count = 1) { 99L })
    }

    @Test
    fun a_single_to_address_is_kept_when_self_is_in_cc() {
        val others = inbound_mms_others(listOf("+15550002222"), listOf("+15550001111"), setOf("+15550001111"), "+15550003333")
        assertEquals(listOf("+15550002222"), others)
        assertEquals(emptyList<String>(), inbound_mms_others(listOf("+15550001111"), emptyList(), emptySet(), "+15550003333"))
        assertEquals(emptyList<String>(), inbound_mms_others(listOf("+15550001111"), emptyList(), setOf("+15550009999"), "+15550003333"))
    }

    @Test
    fun retrieved_mms_falls_back_to_placeholder_when_lookup_fails() {
        assertEquals(42L, retrieved_mms_thread(placeholder_thread = 42L, other_recipient_count = 3) { null })
        assertEquals(99L, retrieved_mms_thread(placeholder_thread = null, other_recipient_count = 1) { 99L })
        assertEquals(null, retrieved_mms_thread(placeholder_thread = 0L, other_recipient_count = 1) { null })
    }

    @Test
    fun single_to_address_is_treated_as_self() {
        assertEquals(emptyList<String>(), inbound_mms_others(listOf("+15550001111"), emptyList()))
        assertEquals(listOf("+15550002222"), inbound_mms_others(listOf("+15550001111"), listOf("+15550002222")))
        assertEquals(
            listOf("+15550001111", "+15550002222"),
            inbound_mms_others(listOf("+15550001111", "+15550002222"), emptyList()),
        )
        assertEquals(listOf("+15550002222"), inbound_mms_others(listOf("+15550002222", "5550002222"), emptyList()).take(1))
    }

    @Test
    fun group_mms_drops_known_self_and_sender_from_others() {
        val others = inbound_mms_others(
            to = listOf("+15550001111", "+15550002222", "+15550003333"),
            cc = emptyList(),
            self_numbers = setOf("5550001111"),
            from = "+15550003333",
        )
        assertEquals(listOf("+15550002222"), others)
    }

    @Test
    fun group_mms_keeps_everyone_when_self_is_unknown() {
        val others = inbound_mms_others(listOf("+15550001111", "+15550002222"), emptyList(), emptySet(), "+15559999999")
        assertEquals(listOf("+15550001111", "+15550002222"), others)
    }
}
