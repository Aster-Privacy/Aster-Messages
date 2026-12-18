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

import kotlinx.coroutines.test.runTest
import org.astermail.messages.sms.data.pending_delete_journal
import org.astermail.messages.sms.data.pending_delete_runner
import org.astermail.messages.sms.data.pending_delete_store
import org.astermail.messages.sms.data.pending_delete_target
import org.astermail.messages.sms.data.pending_message_delete
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchSelectionTest {
    private class memory_store : pending_delete_store {
        var lines: List<String> = emptyList()
        override fun read(): List<String> = lines
        override fun write(lines: List<String>) {
            this.lines = lines.toList()
        }
    }

    private class fake_provider(sms: Set<Long>, mms: Set<Long>) : pending_delete_target {
        val sms = sms.toMutableSet()
        val mms = mms.toMutableSet()
        var stuck = emptySet<String>()
        val calls = ArrayList<String>()

        private fun store(is_mms: Boolean) = if (is_mms) mms else sms

        override fun received_since(thread_id: Long, since: Long): Boolean = false
        override fun delete_thread(thread_id: Long): Boolean = false
        override fun thread_has_messages(thread_id: Long): Boolean = false

        override fun delete_message(id: Long, is_mms: Boolean): Boolean {
            val key = if (is_mms) "mms:$id" else "sms:$id"
            calls.add(key)
            if (key in stuck) return false
            return store(is_mms).remove(id)
        }

        override fun message_exists(id: Long, is_mms: Boolean): Boolean = id in store(is_mms)
    }

    private fun hit(id: Long, is_mms: Boolean = false, thread_id: Long = 1L) = MessageHit(
        thread_id = thread_id,
        message_id = id,
        is_mms = is_mms,
        title = "Ana",
        sender = null,
        outgoing = false,
        snippet = "dinner at 8",
        date = 1_000L + id,
        avatar_key = "ana",
        photo_uri = null,
        is_group = false,
        member_names = emptyList(),
        media = media_kind.none,
    )

    private fun page(vararg hits: MessageHit) = MessagePage(hits.toList(), total = hits.size, complete = true)

    @Test
    fun toggle_adds_and_removes_one_key() {
        val first = search_selection.toggle(emptySet(), "sms:1")
        assertEquals(setOf("sms:1"), first)
        assertEquals(emptySet<String>(), search_selection.toggle(first, "sms:1"))
    }

    @Test
    fun select_all_covers_every_result_then_clears_them() {
        val hits = listOf(hit(1), hit(2), hit(2, is_mms = true))
        assertTrue(search_selection.can_select_all(setOf("sms:1"), hits))
        val all = search_selection.toggle_all(setOf("sms:1"), hits)
        assertEquals(setOf("sms:1", "sms:2", "mms:2"), all)
        assertFalse(search_selection.can_select_all(all, hits))
        assertEquals(emptySet<String>(), search_selection.toggle_all(all, hits))
    }

    @Test
    fun sms_and_mms_with_the_same_id_stay_separate() {
        val hits = listOf(hit(7), hit(7, is_mms = true))
        val targets = search_selection.targets(setOf("mms:7"), hits, requested_at = 50L)
        assertEquals(listOf(pending_message_delete(7L, true, 1L, 50L)), targets)
    }

    @Test
    fun prune_drops_results_that_disappeared() {
        val selected = setOf("sms:1", "sms:2", "mms:3")
        assertEquals(setOf("sms:1", "mms:3"), search_selection.prune(selected, page(hit(1), hit(3, is_mms = true))))
    }

    @Test
    fun prune_keeps_selection_while_results_load() {
        val selected = setOf("sms:1")
        assertSame(selected, search_selection.prune(selected, null))
    }

    @Test
    fun visible_hides_deleted_keys_and_lowers_total() {
        val source = MessagePage(listOf(hit(1), hit(2), hit(3)), total = 40, complete = false)
        val shown = search_selection.visible(source, setOf("sms:2"))!!
        assertEquals(listOf("sms:1", "sms:3"), shown.hits.map { it.key })
        assertEquals(39, shown.total)
        assertSame(source, search_selection.visible(source, emptySet()))
        assertNull(search_selection.visible(null, setOf("sms:1")))
    }

    @Test
    fun targets_skip_unselected_and_invalid_ids() {
        val hits = listOf(hit(1), hit(0), hit(2), hit(1))
        val targets = search_selection.targets(setOf("sms:1", "sms:0"), hits, requested_at = 9L)
        assertEquals(listOf(pending_message_delete(1L, false, 1L, 9L)), targets)
    }

    private class harness(sms: Set<Long>, mms: Set<Long>) {
        val store = memory_store()
        val journal = pending_delete_journal(store)
        val provider = fake_provider(sms, mms)
        val runner = pending_delete_runner(journal, provider)
        val forgotten = ArrayList<String>()
        val flow = search_delete_flow(
            stage = { items -> journal.add(items) },
            commit = { items -> runner.settle(items) },
            forget = { keys -> forgotten.addAll(keys) },
        )
    }

    @Test
    fun delete_routes_sms_and_mms_and_forgets_them() = runTest {
        val h = harness(sms = setOf(1L, 2L), mms = setOf(2L))
        val hits = listOf(hit(1), hit(2), hit(2, is_mms = true))
        val targets = search_selection.targets(setOf("sms:1", "mms:2"), hits, requested_at = 10L)
        val result = h.flow.run(targets)
        assertEquals(setOf("sms:1", "mms:2"), result.deleted)
        assertFalse(result.failed)
        assertEquals(setOf(2L), h.provider.sms)
        assertTrue(h.provider.mms.isEmpty())
        assertEquals(setOf("sms:1", "mms:2"), h.forgotten.toSet())
        assertTrue(h.journal.is_empty())
    }

    @Test
    fun result_gone_before_delete_counts_as_deleted() = runTest {
        val h = harness(sms = emptySet(), mms = emptySet())
        val result = h.flow.run(listOf(pending_message_delete(5L, false, 1L, 10L)))
        assertEquals(setOf("sms:5"), result.deleted)
        assertFalse(result.failed)
        assertEquals(listOf("sms:5"), h.forgotten)
    }

    @Test
    fun failed_delete_is_restored_and_not_forgotten() = runTest {
        val h = harness(sms = setOf(1L, 2L), mms = emptySet())
        h.provider.stuck = setOf("sms:2")
        val targets = listOf(pending_message_delete(1L, false, 1L, 10L), pending_message_delete(2L, false, 1L, 10L))
        val result = h.flow.run(targets)
        assertEquals(setOf("sms:1"), result.deleted)
        assertEquals(setOf("sms:2"), result.restored)
        assertTrue(result.failed)
        assertEquals(listOf("sms:1"), h.forgotten)
        assertEquals(setOf(2L), h.provider.sms)
        assertTrue(h.journal.is_empty())
    }

    @Test
    fun staged_entries_survive_a_crash_before_commit() = runTest {
        val h = harness(sms = setOf(1L), mms = emptySet())
        val crashing = search_delete_flow(
            stage = { items -> h.journal.add(items) },
            commit = { throw IllegalStateException("killed") },
            forget = { },
        )
        runCatching { crashing.run(listOf(pending_message_delete(1L, false, 1L, 10L))) }
        assertEquals(setOf("sms:1"), search_selection.pending_keys(pending_delete_journal(h.store).entries()))
        val replayed = h.runner.replay(requested_before = 11L)
        assertEquals(1, replayed.deleted.size)
        assertTrue(h.provider.sms.isEmpty())
    }

    @Test
    fun empty_selection_does_nothing() = runTest {
        val h = harness(sms = setOf(1L), mms = emptySet())
        val result = h.flow.run(emptyList())
        assertTrue(result.deleted.isEmpty())
        assertTrue(h.provider.calls.isEmpty())
        assertTrue(h.journal.is_empty())
    }
}
