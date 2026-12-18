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

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.model.ThreadPrefs

data class ThreadTheme(val background: String? = null, val color: String? = null)

class ThreadPrefsRepository(private val dao: ThreadPrefDao) {
    private val write_lock = Mutex()

    fun theme_flow(thread_id: Long): Flow<ThreadTheme> = dao.flow(thread_id).map { ThreadTheme(it?.theme_background, it?.theme_color) }

    suspend fun set_theme_background(thread_id: Long, background: String?) = update(thread_id) { it.copy(theme_background = background) }

    suspend fun set_theme_color(thread_id: Long, color: String?) = update(thread_id) { it.copy(theme_color = color) }

    fun flow(thread_id: Long): Flow<ThreadPrefs> = dao.flow(thread_id).map { it?.to_model() ?: ThreadPrefs(thread_id) }

    fun all(): Flow<Map<Long, ThreadPrefs>> = dao.all().map { rows -> rows.associate { it.thread_id to it.to_model() } }

    suspend fun get(thread_id: Long): ThreadPrefs = dao.get(thread_id)?.to_model() ?: ThreadPrefs(thread_id)

    suspend fun is_muted(thread_id: Long): Boolean = dao.get(thread_id)?.muted == true

    suspend fun set_pinned(thread_id: Long, pinned: Boolean) = update(thread_id) { it.copy(pinned = pinned) }

    suspend fun set_muted(thread_id: Long, muted: Boolean) = update(thread_id) { it.copy(muted = muted) }

    suspend fun set_sub_id(thread_id: Long, sub_id: Int) = update(thread_id) { it.copy(sub_id = sub_id) }

    suspend fun set_wallpaper(thread_id: Long, wallpaper_uri: String?) = update(thread_id) { it.copy(wallpaper_uri = wallpaper_uri) }

    suspend fun set_custom_title(thread_id: Long, title: String?) = update(thread_id) {
        it.copy(custom_title = title?.trim()?.takeIf { trimmed -> trimmed.isNotEmpty() })
    }

    suspend fun custom_title(thread_id: Long): String? = dao.get(thread_id)?.custom_title

    fun custom_titles_blocking(): Map<Long, String> = runBlocking {
        dao.all().first().mapNotNull { row -> row.custom_title?.let { row.thread_id to it } }.toMap()
    }

    suspend fun clear(thread_id: Long) = dao.delete(thread_id)

    private suspend fun update(thread_id: Long, change: (ThreadPrefEntity) -> ThreadPrefEntity) {
        if (thread_id <= 0) return
        withContext(NonCancellable) {
            write_lock.withLock {
                val current = dao.get(thread_id) ?: ThreadPrefEntity(thread_id)
                dao.upsert(change(current).copy(updated_at = System.currentTimeMillis()))
            }
        }
    }

    private fun ThreadPrefEntity.to_model() = ThreadPrefs(
        thread_id = thread_id,
        pinned = pinned,
        muted = muted,
        sub_id = sub_id,
        wallpaper_uri = wallpaper_uri,
        custom_title = custom_title,
    )
}
