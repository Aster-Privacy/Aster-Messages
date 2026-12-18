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

package org.astermail.messages.sms.local

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadPrefsRepositoryTest {
    private class FakeDao(private val read_delay_ms: Long = 0L) : ThreadPrefDao {
        val rows = MutableStateFlow<Map<Long, ThreadPrefEntity>>(emptyMap())

        override fun flow(thread_id: Long): Flow<ThreadPrefEntity?> = rows.map { it[thread_id] }

        override fun all(): Flow<List<ThreadPrefEntity>> = rows.map { it.values.toList() }

        override suspend fun get(thread_id: Long): ThreadPrefEntity? {
            if (read_delay_ms > 0) delay(read_delay_ms)
            return rows.value[thread_id]
        }

        override suspend fun upsert(entity: ThreadPrefEntity) {
            rows.value = rows.value + (entity.thread_id to entity)
        }

        override suspend fun delete(thread_id: Long) {
            rows.value = rows.value - thread_id
        }
    }

    @Test
    fun mute_persists_and_is_visible_through_every_read_path() = runBlocking {
        val dao = FakeDao()
        val repo = ThreadPrefsRepository(dao)
        repo.set_muted(7L, true)
        assertTrue(repo.is_muted(7L))
        assertTrue(repo.get(7L).muted)
        assertTrue(repo.flow(7L).first().muted)
        assertTrue(repo.all().first().getValue(7L).muted)
        repo.set_muted(7L, false)
        assertFalse(repo.is_muted(7L))
        assertFalse(repo.all().first().getValue(7L).muted)
    }

    @Test
    fun pin_and_mute_do_not_overwrite_each_other() = runBlocking {
        val dao = FakeDao(read_delay_ms = 20L)
        val repo = ThreadPrefsRepository(dao)
        val first = launch { repo.set_pinned(3L, true) }
        val second = launch { repo.set_muted(3L, true) }
        first.join()
        second.join()
        val stored = repo.get(3L)
        assertTrue(stored.pinned)
        assertTrue(stored.muted)
    }

    @Test
    fun theme_and_toggles_share_one_row() = runBlocking {
        val dao = FakeDao()
        val repo = ThreadPrefsRepository(dao)
        repo.set_pinned(9L, true)
        repo.set_theme_color(9L, "#112233")
        repo.set_sub_id(9L, 2)
        val row = dao.get(9L)
        assertTrue(row?.pinned == true)
        assertEquals("#112233", row?.theme_color)
        assertEquals(2, row?.sub_id)
        assertEquals(ThreadTheme(color = "#112233"), repo.theme_flow(9L).first())
    }

    @Test
    fun write_survives_cancellation_of_the_calling_scope() = runBlocking {
        val dao = FakeDao(read_delay_ms = 50L)
        val repo = ThreadPrefsRepository(dao)
        val scope = CoroutineScope(Dispatchers.Default)
        val job = scope.launch { repo.set_muted(11L, true) }
        yield()
        delay(10L)
        scope.cancel()
        job.join()
        assertTrue(repo.is_muted(11L))
    }

    @Test
    fun invalid_thread_ids_are_ignored() = runBlocking {
        val dao = FakeDao()
        val repo = ThreadPrefsRepository(dao)
        repo.set_pinned(0L, true)
        repo.set_muted(-1L, true)
        assertNull(dao.get(0L))
        assertNull(dao.get(-1L))
        assertTrue(repo.all().first().isEmpty())
    }

    @Test
    fun clear_removes_the_row() = runBlocking {
        val dao = FakeDao()
        val repo = ThreadPrefsRepository(dao)
        repo.set_muted(5L, true)
        repo.clear(5L)
        assertFalse(repo.is_muted(5L))
        assertNull(dao.get(5L))
    }
}
