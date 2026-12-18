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

import kotlinx.coroutines.test.runTest
import org.astermail.messages.sms.model.message_key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingDeletesTest {
    private class memory_store : pending_delete_store {
        var lines: List<String> = emptyList()
        override fun read(): List<String> = lines
        override fun write(lines: List<String>) {
            this.lines = lines.toList()
        }
    }

    private class process_killed : Error()

    private data class row(val id: Long, val thread_id: Long, val date: Long, val incoming: Boolean = true)

    private class fake_provider(rows: List<row>) : pending_delete_target {
        val rows = rows.toMutableList()
        var budget = Int.MAX_VALUE
        var refuse_threads = emptySet<Long>()

        fun threads(): Set<Long> = rows.mapTo(HashSet()) { it.thread_id }

        private fun spend() {
            if (budget <= 0) throw process_killed()
            budget--
        }

        override fun received_since(thread_id: Long, since: Long): Boolean {
            val newest = rows.filter { it.thread_id == thread_id }.maxByOrNull { it.date } ?: return false
            return newest.incoming && newest.date > since
        }

        override fun delete_thread(thread_id: Long): Boolean {
            spend()
            if (thread_id in refuse_threads) return false
            return rows.removeAll { it.thread_id == thread_id }
        }

        override fun thread_has_messages(thread_id: Long): Boolean = rows.any { it.thread_id == thread_id }

        override fun delete_message(id: Long, is_mms: Boolean): Boolean {
            spend()
            return rows.removeAll { it.id == id }
        }

        override fun message_exists(id: Long, is_mms: Boolean): Boolean = rows.any { it.id == id }
    }

    private fun seed(count: Int, threads: Int): List<row> =
        (1..count).map { i -> row(id = i.toLong(), thread_id = 1L + (i % threads), date = 1_000L + i) }

    private fun visible_threads(provider: fake_provider, journal: pending_delete_journal): Set<Long> =
        provider.threads() - journal.thread_ids()

    @Test
    fun select_all_delete_of_110_messages_survives_a_kill_during_the_commit() = runTest {
        val store = memory_store()
        val provider = fake_provider(seed(110, 12))
        assertEquals(12, provider.threads().size)

        val journal = pending_delete_journal(store)
        val staged = provider.threads().map { pending_thread_delete(it, requested_at = 5_000L) }
        journal.add(staged)
        provider.budget = 5
        runCatching { pending_delete_runner(journal, provider).settle(staged) }
        assertTrue(provider.rows.isNotEmpty())

        provider.budget = Int.MAX_VALUE
        val reopened = pending_delete_journal(store)
        assertTrue(visible_threads(provider, reopened).isEmpty())
        val outcome = pending_delete_runner(reopened, provider).replay(requested_before = 10_000L)

        assertEquals(0, provider.rows.size)
        assertTrue(reopened.is_empty())
        assertTrue(pending_delete_journal(store).is_empty())
        assertTrue(visible_threads(provider, reopened).isEmpty())
        assertTrue(outcome.failed.isEmpty())
    }

    @Test
    fun select_all_delete_of_110_messages_survives_a_kill_inside_the_undo_window() = runTest {
        val store = memory_store()
        val provider = fake_provider(seed(110, 12))
        val staged = provider.threads().map { pending_thread_delete(it, requested_at = 5_000L) }
        pending_delete_journal(store).add(staged)

        val reopened = pending_delete_journal(store)
        assertEquals(12, reopened.thread_ids().size)
        pending_delete_runner(reopened, provider).replay(requested_before = 10_000L)

        assertEquals(0, provider.rows.size)
        assertTrue(pending_delete_journal(store).is_empty())
    }

    @Test
    fun deleting_110_single_messages_survives_a_kill_and_replays_to_zero() = runTest {
        val store = memory_store()
        val provider = fake_provider(seed(110, 12))
        val journal = pending_delete_journal(store)
        val staged = provider.rows.map { pending_message_delete(it.id, false, it.thread_id, requested_at = 5_000L) }
        journal.add(staged)
        provider.budget = 40
        runCatching { pending_delete_runner(journal, provider).settle(staged) }
        assertEquals(70, provider.rows.size)

        provider.budget = Int.MAX_VALUE
        val reopened = pending_delete_journal(store)
        pending_delete_runner(reopened, provider).replay(requested_before = 10_000L)

        assertEquals(0, provider.rows.size)
        assertTrue(pending_delete_journal(store).is_empty())
    }

    @Test
    fun undo_removes_entries_so_nothing_is_replayed() = runTest {
        val store = memory_store()
        val provider = fake_provider(seed(20, 4))
        val journal = pending_delete_journal(store)
        val staged = provider.threads().map { pending_thread_delete(it, requested_at = 5_000L) }
        journal.add(staged)
        journal.remove(staged)

        pending_delete_runner(pending_delete_journal(store), provider).replay(requested_before = 10_000L)

        assertEquals(20, provider.rows.size)
    }

    @Test
    fun replay_skips_entries_requested_after_the_cutoff() = runTest {
        val store = memory_store()
        val provider = fake_provider(seed(20, 4))
        val journal = pending_delete_journal(store)
        journal.add(listOf(pending_thread_delete(1L, requested_at = 5_000L), pending_thread_delete(2L, requested_at = 20_000L)))

        pending_delete_runner(journal, provider).replay(requested_before = 10_000L)

        assertFalse(1L in provider.threads())
        assertTrue(2L in provider.threads())
        assertEquals(setOf(2L), journal.thread_ids())
    }

    @Test
    fun a_role_change_replays_everything_outside_the_undo_window() = runTest {
        assertEquals(5_000L, PendingDeleteWorker.settled_before(process_started_at = 5_000L, now = 20_000L))
        assertEquals(940_000L, PendingDeleteWorker.settled_before(process_started_at = 5_000L, now = 1_000_000L))
    }

    @Test
    fun a_thread_that_is_already_gone_counts_as_deleted() = runTest {
        val provider = fake_provider(seed(10, 2))
        val journal = pending_delete_journal(memory_store())
        val staged = listOf(pending_thread_delete(99L, requested_at = 5_000L))
        journal.add(staged)

        val outcome = pending_delete_runner(journal, provider).settle(staged)

        assertEquals(setOf(99L), outcome.deleted_threads)
        assertTrue(outcome.failed.isEmpty())
        assertTrue(journal.is_empty())
    }

    @Test
    fun a_thread_with_a_new_incoming_message_is_kept() = runTest {
        val provider = fake_provider(seed(10, 2) + row(id = 500L, thread_id = 1L, date = 9_000L))
        val journal = pending_delete_journal(memory_store())
        val staged = listOf(pending_thread_delete(1L, requested_at = 5_000L), pending_thread_delete(2L, requested_at = 5_000L))
        journal.add(staged)

        val outcome = pending_delete_runner(journal, provider).settle(staged)

        assertEquals(setOf(1L), outcome.kept_threads)
        assertEquals(setOf(2L), outcome.deleted_threads)
        assertEquals(setOf(1L), provider.threads())
        assertTrue(journal.is_empty())
    }

    @Test
    fun a_refused_delete_retries_then_reports_failure() = runTest {
        val provider = fake_provider(seed(10, 2))
        provider.refuse_threads = setOf(1L)
        val journal = pending_delete_journal(memory_store())
        val staged = provider.threads().map { pending_thread_delete(it, requested_at = 5_000L) }
        journal.add(staged)

        val outcome = pending_delete_runner(journal, provider).settle(staged)

        assertEquals(setOf(1L), outcome.failed_threads)
        assertEquals(setOf(2L), outcome.deleted_threads)
        assertTrue(outcome.retrying.isEmpty())
        assertTrue(journal.is_empty())
    }

    @Test
    fun entries_round_trip_through_the_codec() {
        val entries = listOf(
            pending_thread_delete(42L, 1_700_000_000_000L, 2),
            pending_message_delete(7L, true, 42L, 1_700_000_000_001L),
            pending_message_delete(8L, false, 43L, 1_700_000_000_002L, 1),
        )
        val decoded = entries.map(::encode_pending_delete).map(::decode_pending_delete)
        assertEquals(entries, decoded)
        assertEquals(null, decode_pending_delete("t,abc,1,0"))
        assertEquals(null, decode_pending_delete("x,1,2,3"))
    }

    @Test
    fun only_deleted_messages_are_reported_as_deleted_keys() {
        val outcome = pending_delete_outcome(
            deleted = listOf(pending_message_delete(1L, false, 9L, 5L), pending_message_delete(2L, true, 9L, 5L), pending_thread_delete(7L, requested_at = 5L)),
            kept = listOf(pending_message_delete(3L, false, 9L, 5L)),
            failed = listOf(pending_message_delete(4L, false, 9L, 5L)),
            retrying = listOf(pending_message_delete(5L, false, 9L, 5L)),
        )
        assertEquals(setOf(message_key(1L, false), message_key(2L, true)), outcome.deleted_message_keys)
    }
}
