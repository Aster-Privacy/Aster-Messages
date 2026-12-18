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

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.astermail.android.design.components.app_toast
import org.astermail.android.design.components.top_toast_defaults
import org.astermail.messages.sms.ui.ThreadViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpamUndoStateTest {

    private val log = ArrayList<String>()

    @Before
    fun reset() {
        app_toast.queue.clear()
        log.clear()
    }

    @After
    fun tidy() {
        app_toast.queue.clear()
    }

    private fun TestScope.state() = spam_undo_state(
        scope = this,
        commit_scope = this,
        undo_label = "Undo",
        many_label = { count -> "$count changes" },
    )

    private fun spam_undo_state.delete(name: String) = push(
        message = "$name deleted",
        commit = { log.add("commit $name") },
        revert = { log.add("restore $name") },
    )

    @Test
    fun delete_shows_the_shared_top_toast_with_undo() = runTest {
        val undo = state()
        undo.delete("a")
        runCurrent()
        val toast = app_toast.queue.state.value
        assertNotNull(toast)
        assertEquals("a deleted", toast!!.message)
        assertEquals("Undo", toast.action_label)
        assertNotNull(toast.on_action)
        assertNull(toast.duration_ms)
        undo.flush()
    }

    @Test
    fun undo_restores_a_single_delete_without_committing() = runTest {
        val undo = state()
        undo.delete("a")
        runCurrent()
        app_toast.queue.state.value!!.on_action!!.invoke()
        runCurrent()
        advanceTimeBy(top_toast_defaults.undo_ms * 2)
        runCurrent()
        assertEquals(listOf("restore a"), log)
        assertNull(app_toast.queue.state.value)
    }

    @Test
    fun undo_restores_every_bulk_delete_in_reverse_order() = runTest {
        val undo = state()
        undo.delete("a")
        undo.delete("b")
        undo.delete("c")
        runCurrent()
        val toast = app_toast.queue.state.value!!
        assertEquals("3 changes", toast.message)
        toast.on_action!!.invoke()
        runCurrent()
        assertEquals(listOf("restore c", "restore b", "restore a"), log)
        assertNull(app_toast.queue.state.value)
    }

    @Test
    fun deletes_commit_in_order_when_the_window_ends() = runTest {
        val undo = state()
        undo.delete("a")
        undo.delete("b")
        runCurrent()
        advanceTimeBy(top_toast_defaults.undo_ms - 1)
        runCurrent()
        assertTrue(log.isEmpty())
        assertNotNull(app_toast.queue.state.value)
        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf("commit a", "commit b"), log)
        assertNull(app_toast.queue.state.value)
    }

    @Test
    fun closing_the_toast_commits_right_away() = runTest {
        val undo = state()
        undo.delete("a")
        runCurrent()
        app_toast.queue.state.value!!.on_close!!.invoke()
        runCurrent()
        assertEquals(listOf("commit a"), log)
        assertNull(app_toast.queue.state.value)
    }

    @Test
    fun leaving_the_screen_commits_pending_deletes_and_clears_the_toast() = runTest {
        val undo = state()
        undo.delete("a")
        runCurrent()
        undo.flush()
        runCurrent()
        assertEquals(listOf("commit a"), log)
        assertNull(app_toast.queue.state.value)
    }

    @Test
    fun undo_window_matches_the_mail_timing_everywhere() {
        assertEquals(4_500L, top_toast_defaults.undo_ms)
        assertEquals(top_toast_defaults.undo_ms, spam_undo_state.undo_window_ms)
        assertEquals(top_toast_defaults.undo_ms, ThreadViewModel.undo_window_ms)
    }
}
