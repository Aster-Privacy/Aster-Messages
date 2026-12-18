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

import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.notify.MessageNotifier
import org.astermail.messages.sms.schedule.ScheduledSendManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadDeleteTest {
    private val repository = mockk<SmsRepository>(relaxed = true)
    private val notifier = mockk<MessageNotifier>(relaxed = true)
    private val scheduled = mockk<ScheduledSendManager>(relaxed = true)
    private val graph = mockk<SmsGraph>(relaxed = true).also {
        every { it.repository } returns repository
        every { it.notifier } returns notifier
        every { it.scheduled } returns scheduled
    }

    @Test
    fun a_failed_delete_keeps_the_settings_of_the_conversation() = runTest {
        every { repository.delete_thread(7L) } returns false
        every { repository.thread_has_messages(7L) } returns true
        assertFalse(graph.delete_thread_now(7L))
        verify(exactly = 0) { notifier.forget_thread(any()) }
        coVerify(exactly = 0) { scheduled.cancel_thread(any()) }
    }

    @Test
    fun a_finished_delete_forgets_the_conversation() = runTest {
        every { repository.delete_thread(7L) } returns true
        assertTrue(graph.delete_thread_now(7L))
        verify(exactly = 1) { notifier.forget_thread(7L) }
        coVerify(exactly = 1) { scheduled.cancel_thread(7L) }
    }

    @Test
    fun an_already_empty_conversation_counts_as_deleted() = runTest {
        every { repository.delete_thread(7L) } returns false
        every { repository.thread_has_messages(7L) } returns false
        assertTrue(graph.delete_thread_now(7L))
        verify(exactly = 1) { notifier.forget_thread(7L) }
    }
}
