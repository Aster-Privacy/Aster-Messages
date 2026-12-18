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

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class LocalThreadState(context: Context) {
    private val prefs: SharedPreferences by lazy {
        context.applicationContext.getSharedPreferences(file_name, Context.MODE_PRIVATE)
    }
    private val lock = Any()
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    @Volatile
    private var unread_cache: Set<Long>? = null

    fun marked_unread(): Set<Long> {
        unread_cache?.let { return it }
        synchronized(lock) {
            unread_cache?.let { return it }
            val loaded = read_unread()
            unread_cache = loaded
            return loaded
        }
    }

    fun set_marked_unread(thread_id: Long, unread: Boolean) {
        synchronized(lock) {
            val current = marked_unread()
            val next = if (unread) current + thread_id else current - thread_id
            if (next == current) return
            unread_cache = next
            safe_edit { putStringSet(key_unread, next.map { it.toString() }.toSet()) }
        }
        bump()
    }

    fun draft(thread_id: Long): String? = try {
        prefs.getString(draft_key(thread_id), null)?.takeIf { it.isNotBlank() }
    } catch (e: RuntimeException) {
        null
    }

    fun draft_threads(): Map<Long, String> = try {
        prefs.all.mapNotNull { (key, value) ->
            if (!key.startsWith(draft_prefix)) return@mapNotNull null
            val id = key.removePrefix(draft_prefix).toLongOrNull() ?: return@mapNotNull null
            val body = (value as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            id to body
        }.toMap()
    } catch (e: RuntimeException) {
        emptyMap()
    }

    fun set_draft(thread_id: Long, body: String?) {
        val text = body?.takeIf { it.isNotBlank() }
        if (draft(thread_id) == text) return
        safe_edit { if (text == null) remove(draft_key(thread_id)) else putString(draft_key(thread_id), text) }
        bump()
    }

    fun restored_dates(): Map<Long, Pair<Long, Long>> = try {
        prefs.all.mapNotNull { (key, value) ->
            if (!key.startsWith(restored_date_prefix)) return@mapNotNull null
            val id = key.removePrefix(restored_date_prefix).toLongOrNull() ?: return@mapNotNull null
            val parts = (value as? String)?.split(',') ?: return@mapNotNull null
            if (parts.size != 2) return@mapNotNull null
            val listed = parts[0].toLongOrNull() ?: return@mapNotNull null
            val actual = parts[1].toLongOrNull() ?: return@mapNotNull null
            id to (listed to actual)
        }.toMap()
    } catch (e: RuntimeException) {
        emptyMap()
    }

    fun set_restored_date(thread_id: Long, listed_date: Long, actual_date: Long) {
        safe_edit { putString(restored_date_key(thread_id), "$listed_date,$actual_date") }
        bump()
    }

    fun clear_restored_date(thread_id: Long) {
        val key = restored_date_key(thread_id)
        val known = try {
            prefs.contains(key)
        } catch (e: RuntimeException) {
            false
        }
        if (!known) return
        safe_edit { remove(key) }
        bump()
    }

    fun forget(thread_id: Long) {
        set_marked_unread(thread_id, false)
        set_draft(thread_id, null)
        clear_restored_date(thread_id)
    }

    private fun read_unread(): Set<Long> = try {
        prefs.getStringSet(key_unread, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
    } catch (e: RuntimeException) {
        emptySet()
    }

    private inline fun safe_edit(block: SharedPreferences.Editor.() -> Unit) {
        try {
            prefs.edit().apply(block).apply()
        } catch (e: RuntimeException) {
            unread_cache = null
        }
    }

    private fun bump() {
        _version.value = _version.value + 1
    }

    private fun draft_key(thread_id: Long): String = "$draft_prefix$thread_id"

    private fun restored_date_key(thread_id: Long): String = "$restored_date_prefix$thread_id"

    companion object {
        private const val file_name = "local_thread_state"
        private const val key_unread = "marked_unread"
        private const val draft_prefix = "draft_"
        private const val restored_date_prefix = "restored_date_"
    }
}
