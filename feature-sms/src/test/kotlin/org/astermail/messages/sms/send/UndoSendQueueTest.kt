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

package org.astermail.messages.sms.send

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UndoSendQueueTest {
    private val request = OutgoingRequest(recipients = listOf("5550100"), text = "hi", thread_id = 3L)

    @Test
    fun dispatches_after_window() = runTest {
        val sent = mutableListOf<OutgoingRequest>()
        val journal = MemoryUndoJournal()
        val queue = UndoSendQueue(backgroundScope, journal, { testScheduler.currentTime }) {
            sent += it
            SendResult.Queued(1L, 3L)
        }
        val ticket = queue.submit(request, 5_000L)
        testScheduler.runCurrent()
        assertTrue(queue.pending.value.any { it.token == ticket.token })
        assertEquals(1, journal.all().size)
        testScheduler.advanceTimeBy(4_999L)
        assertTrue(sent.isEmpty())
        testScheduler.advanceTimeBy(2L)
        testScheduler.runCurrent()
        assertEquals(1, sent.size)
        assertTrue(ticket.await() is UndoOutcome.Dispatched)
        assertTrue(journal.all().isEmpty())
        assertTrue(queue.pending.value.isEmpty())
    }

    @Test
    fun undo_cancels_and_never_sends() = runTest {
        val sent = mutableListOf<OutgoingRequest>()
        val queue = UndoSendQueue(backgroundScope, MemoryUndoJournal(), { testScheduler.currentTime }) {
            sent += it
            SendResult.Queued(1L, 3L)
        }
        val ticket = queue.submit(request, 5_000L)
        testScheduler.runCurrent()
        assertNotNull(queue.undo(ticket.token))
        assertNull(queue.undo(ticket.token))
        testScheduler.advanceTimeBy(10_000L)
        testScheduler.runCurrent()
        assertTrue(sent.isEmpty())
        assertTrue(ticket.await() is UndoOutcome.Undone)
    }

    @Test
    fun undo_clears_journal_without_waiting_for_window() = runTest {
        val journal = MemoryUndoJournal()
        val queue = UndoSendQueue(backgroundScope, journal, { testScheduler.currentTime }) { SendResult.Queued(1L, 3L) }
        val ticket = queue.submit(request, 5_000L)
        testScheduler.runCurrent()
        assertEquals(1, journal.all().size)
        assertNotNull(queue.undo(ticket.token))
        assertTrue(journal.all().isEmpty())
        testScheduler.runCurrent()
        assertTrue(journal.all().isEmpty())
        assertEquals(0L, testScheduler.currentTime)
    }

    @Test
    fun undo_after_dispatch_is_rejected() = runTest {
        var count = 0
        val queue = UndoSendQueue(backgroundScope, MemoryUndoJournal(), { testScheduler.currentTime }) {
            count++
            SendResult.Queued(1L, 3L)
        }
        val ticket = queue.submit(request, 5_000L)
        testScheduler.advanceTimeBy(5_001L)
        testScheduler.runCurrent()
        assertNull(queue.undo(ticket.token))
        assertEquals(1, count)
    }

    @Test
    fun zero_window_sends_immediately_without_journal() = runTest {
        var count = 0
        val journal = MemoryUndoJournal()
        val queue = UndoSendQueue(backgroundScope, journal, { testScheduler.currentTime }) {
            count++
            SendResult.Queued(1L, 3L)
        }
        val ticket = queue.submit(request, 0L)
        testScheduler.runCurrent()
        assertEquals(1, count)
        assertFalse(queue.pending.value.any { it.token == ticket.token })
        assertTrue(journal.all().isEmpty())
    }

    @Test
    fun recover_hands_back_unsent_entries() = runTest {
        val journal = MemoryUndoJournal()
        journal.put(UndoJournalEntry(42L, 1_000L, request))
        val queue = UndoSendQueue(backgroundScope, journal, { testScheduler.currentTime }) { SendResult.Queued(1L, 3L) }
        val recovered = mutableListOf<UndoJournalEntry>()
        queue.recover {
            recovered += it
            true
        }
        testScheduler.runCurrent()
        assertEquals(listOf(42L), recovered.map { it.token })
        assertTrue(journal.all().isEmpty())
    }

    @Test
    fun recover_keeps_entry_when_handler_declines() = runTest {
        val journal = MemoryUndoJournal()
        val keep = OutgoingRequest(listOf("5550100"), "hi", subject = "s", thread_id = 9L, delivery_report = true)
        journal.put(UndoJournalEntry(7L, 1_000L, keep))
        val queue = UndoSendQueue(backgroundScope, journal, { testScheduler.currentTime }) { SendResult.Queued(1L, 3L) }
        val handed = mutableListOf<OutgoingRequest>()
        queue.recover {
            handed += it.request
            false
        }
        testScheduler.runCurrent()
        assertEquals(listOf(keep), handed)
        assertEquals(listOf(7L), journal.all().map { it.token })
    }

    @Test
    fun dispatch_failure_completes_ticket() = runTest {
        val queue = UndoSendQueue(backgroundScope, MemoryUndoJournal(), { testScheduler.currentTime }) { throw IllegalStateException() }
        val ticket = queue.submit(request, 0L)
        testScheduler.runCurrent()
        val outcome = ticket.await() as UndoOutcome.Dispatched
        assertTrue(outcome.result is SendResult.Failed)
    }

    @Test
    fun undone_message_is_never_recovered() = runTest {
        val journal = object : UndoJournal {
            val kept = MemoryUndoJournal()
            override fun put(entry: UndoJournalEntry) = kept.put(entry)
            override fun remove(token: Long) = Unit
            override fun all(): List<UndoJournalEntry> = kept.all()
        }
        val queue = UndoSendQueue(backgroundScope, journal, { testScheduler.currentTime }) { SendResult.Queued(1L, 3L) }
        val ticket = queue.submit(request, 5_000L)
        testScheduler.runCurrent()
        assertNotNull(queue.undo(ticket.token))
        val recovered = mutableListOf<Long>()
        queue.recover_now {
            recovered += it.token
            true
        }
        assertTrue(recovered.isEmpty())
    }

    @Test
    fun repeated_recovery_sends_each_entry_once() = runTest {
        val journal = MemoryUndoJournal()
        journal.put(UndoJournalEntry(42L, 1_000L, request))
        val queue = UndoSendQueue(backgroundScope, journal, { testScheduler.currentTime }) { SendResult.Queued(1L, 3L) }
        val recovered = mutableListOf<Long>()
        queue.recover {
            recovered += it.token
            true
        }
        queue.recover_now {
            recovered += it.token
            true
        }
        testScheduler.runCurrent()
        assertEquals(listOf(42L), recovered)
    }

    @Test
    fun overdue_text_is_kept_as_draft() {
        val entry = UndoJournalEntry(1L, 1_000L, request)
        assertFalse(UndoRecovery.keep_as_draft(entry, 1_000L + UndoRecovery.overdue_ms))
        assertTrue(UndoRecovery.keep_as_draft(entry, 1_001L + UndoRecovery.overdue_ms))
    }

    @Test
    fun overdue_attachments_are_still_sent() {
        val entry = UndoJournalEntry(1L, 1_000L, request.copy(attachments = listOf("content://a/1")))
        assertFalse(UndoRecovery.keep_as_draft(entry, 1_001L + UndoRecovery.overdue_ms))
    }
}
