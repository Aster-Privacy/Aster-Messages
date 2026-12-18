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
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class RecycleBinBulkTest {

    private class fake_store(initial: Collection<String>) : recycle_entry_store {
        val rows = LinkedHashSet(initial)
        val files = HashSet(initial)
        var delete_calls = 0
        var fail_delete = false
        var fail_ids = false

        override fun ids(): Set<String> {
            if (fail_ids) throw IllegalStateException("db closed")
            return rows.toSet()
        }

        override fun delete_all(ids: Collection<String>) {
            delete_calls++
            if (fail_delete) throw IllegalStateException("disk full")
            rows.removeAll(ids.toSet())
        }

        override fun remove_files(id: String) {
            files.remove(id)
        }
    }

    private fun ids(count: Int): List<String> = List(count) { UUID.randomUUID().toString() }

    @Test
    fun deleting_every_item_removes_all_rows_in_one_write() {
        val all = ids(140)
        val store = fake_store(all)
        val result = recycle_delete_all(store, all)
        assertEquals(1, store.delete_calls)
        assertTrue(store.rows.isEmpty())
        assertTrue(store.files.isEmpty())
        assertEquals(140, result.deleted)
        assertEquals(140, result.gone)
        assertFalse(result.failed)
    }

    @Test
    fun repeated_reopens_after_delete_all_stay_empty() {
        val store = fake_store(ids(120))
        repeat(3) {
            recycle_delete_all(store, store.ids())
            assertEquals(0, store.ids().size)
        }
    }

    @Test
    fun items_that_arrive_after_the_confirmation_are_kept() {
        val shown = ids(100)
        val store = fake_store(shown)
        val late = ids(3)
        store.rows.addAll(late)
        store.files.addAll(late)
        val result = recycle_delete_all(store, shown)
        assertEquals(late.toSet(), store.rows)
        assertEquals(late.toSet(), store.files)
        assertEquals(100, result.deleted)
    }

    @Test
    fun items_already_purged_count_as_gone_and_are_not_deleted_again() {
        val shown = ids(10)
        val store = fake_store(shown)
        val purged = shown.take(4)
        store.rows.removeAll(purged.toSet())
        val result = recycle_delete_all(store, shown)
        assertEquals(6, result.deleted)
        assertEquals(4, result.already_gone)
        assertEquals(10, result.gone)
        assertTrue(store.rows.isEmpty())
    }

    @Test
    fun failed_write_keeps_every_row_and_file() {
        val all = ids(25)
        val store = fake_store(all)
        store.fail_delete = true
        val result = recycle_delete_all(store, all)
        assertTrue(result.failed)
        assertEquals(0, result.gone)
        assertEquals(25, store.rows.size)
        assertEquals(25, store.files.size)
    }

    @Test
    fun unreadable_store_reports_failure() {
        val store = fake_store(ids(5))
        store.fail_ids = true
        assertTrue(recycle_delete_all(store, store.rows.toList()).failed)
    }

    @Test
    fun invalid_ids_are_ignored() {
        val valid = ids(2)
        val store = fake_store(valid)
        val result = recycle_delete_all(store, valid + listOf("../evil", "", "not-a-uuid"))
        assertEquals(2, result.requested)
        assertTrue(store.rows.isEmpty())
    }

    @Test
    fun empty_request_does_not_touch_the_store() {
        val store = fake_store(ids(3))
        val result = recycle_delete_all(store, emptyList())
        assertEquals(0, store.delete_calls)
        assertEquals(0, result.gone)
    }

    @Test
    fun select_all_selects_every_live_item() {
        val live = ids(130)
        assertEquals(live.toSet(), recycle_selection.all(live))
    }

    @Test
    fun select_all_is_offered_only_while_something_is_unselected() {
        val live = ids(4)
        assertTrue(recycle_selection.can_select_all(setOf(live[0]), live))
        assertFalse(recycle_selection.can_select_all(live.toSet(), live))
        assertFalse(recycle_selection.can_select_all(emptySet(), emptyList<String>()))
    }

    @Test
    fun prune_drops_items_that_left_the_list() {
        val live = ids(5)
        val selected = live.toSet() + "gone"
        assertEquals(live.toSet(), recycle_selection.prune(selected, live))
    }

    @Test
    fun prune_keeps_the_selection_while_the_list_is_loading() {
        val selected = ids(3).toSet()
        assertSame(selected, recycle_selection.prune(selected, null))
    }

    @Test
    fun prune_keeps_the_same_set_when_nothing_changed() {
        val live = ids(3)
        val selected = live.toSet()
        assertSame(selected, recycle_selection.prune(selected, live))
    }
}
