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

package org.astermail.messages.sms.emoji

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class recent_emoji private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(prefs_name, Context.MODE_PRIVATE)
    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<String>> = _entries

    fun record(glyph: String) {
        if (glyph.isEmpty()) return
        val updated = listOf(glyph) + _entries.value.filterNot { it == glyph }
        persist(updated.take(limit))
    }

    fun clear() {
        persist(emptyList())
    }

    private fun load(): List<String> {
        val raw = prefs.getString(key_entries, null).orEmpty()
        if (raw.isEmpty()) return emptyList()
        return raw.split(separator).filter { it.isNotEmpty() }.take(limit)
    }

    private fun persist(list: List<String>) {
        _entries.value = list
        prefs.edit().putString(key_entries, list.joinToString(separator)).apply()
    }

    companion object {
        const val limit = 32
        private const val prefs_name = "aster_recent_emoji"
        private const val key_entries = "entries"
        private const val separator = ""

        @Volatile
        private var instance: recent_emoji? = null

        fun get(context: Context): recent_emoji = instance ?: synchronized(this) {
            instance ?: recent_emoji(context).also { instance = it }
        }
    }
}
