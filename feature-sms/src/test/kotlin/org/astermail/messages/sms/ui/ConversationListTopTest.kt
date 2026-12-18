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

package org.astermail.messages.sms.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ConversationListTopTest {
    @get:Rule
    val rule = createComposeRule()

    @Composable
    private fun inbox(state: LazyListState, rows: List<Long>, anchor: list_top_anchor) {
        keep_newest_visible(state, rows.firstOrNull(), anchor)
        LazyColumn(state = state, modifier = Modifier.height(300.dp)) {
            items(rows, key = { it }) { Box(Modifier.fillMaxWidth().height(60.dp)) }
        }
    }

    private class inbox_host(rows: List<Long>) {
        val state = LazyListState()
        val anchor = list_top_anchor()
        var shown by mutableStateOf(true)
        var rows by mutableStateOf(rows)
    }

    private fun start(host: inbox_host) {
        rule.setContent { if (host.shown) inbox(host.state, host.rows, host.anchor) }
        rule.waitForIdle()
    }

    private fun first_visible_key(host: inbox_host): Any? =
        host.state.layoutInfo.visibleItemsInfo.firstOrNull()?.key

    @Test
    fun new_conversation_shows_at_the_top_after_returning_to_the_list() {
        val host = inbox_host((1L..30L).toList())
        start(host)
        host.shown = false
        rule.waitForIdle()
        host.rows = listOf(100L) + host.rows
        rule.waitForIdle()
        host.shown = true
        rule.waitForIdle()
        assertEquals(0, host.state.firstVisibleItemIndex)
        assertEquals(100L, first_visible_key(host))
    }

    @Test
    fun new_conversation_shows_at_the_top_while_the_list_is_open() {
        val host = inbox_host((1L..30L).toList())
        start(host)
        host.rows = listOf(100L) + host.rows
        rule.waitForIdle()
        assertEquals(0, host.state.firstVisibleItemIndex)
        assertEquals(100L, first_visible_key(host))
    }

    @Test
    fun conversation_moving_to_the_top_shows_after_returning_to_the_list() {
        val host = inbox_host((1L..30L).toList())
        start(host)
        host.shown = false
        rule.waitForIdle()
        host.rows = listOf(7L) + host.rows.filter { it != 7L }
        rule.waitForIdle()
        host.shown = true
        rule.waitForIdle()
        assertEquals(7L, first_visible_key(host))
    }

    @Test
    fun scrolled_list_keeps_its_place_when_a_new_conversation_arrives() {
        val host = inbox_host((1L..30L).toList())
        start(host)
        rule.runOnIdle { host.state.requestScrollToItem(10) }
        rule.waitForIdle()
        host.shown = false
        rule.waitForIdle()
        host.rows = listOf(100L) + host.rows
        rule.waitForIdle()
        host.shown = true
        rule.waitForIdle()
        assertEquals(11L, first_visible_key(host))
    }

    @Test
    fun anchor_jumps_only_when_the_top_changes_at_the_top() {
        val anchor = list_top_anchor()
        assertFalse(anchor.should_jump(1L, true))
        assertFalse(anchor.should_jump(1L, true))
        assertTrue(anchor.should_jump(2L, true))
        assertFalse(anchor.should_jump(3L, false))
        assertFalse(anchor.should_jump(null, true))
        assertTrue(anchor.should_jump(4L, true))
    }
}
