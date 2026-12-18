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

package org.astermail.messages.sms.search

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class RecentSearches(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(prefs_name, Context.MODE_PRIVATE)
    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<String>> = _entries

    fun record(query: String) {
        val text = clean(query)
        if (text.length < min_length) return
        val key = SearchText.fold(text)
        val updated = listOf(text) + _entries.value.filterNot { SearchText.fold(it) == key }
        persist(updated.take(limit))
    }

    fun remove(query: String) {
        val key = SearchText.fold(query.trim())
        persist(_entries.value.filterNot { SearchText.fold(it) == key })
    }

    fun clear() {
        persist(emptyList())
    }

    private fun clean(query: String): String =
        query.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim()

    private fun load(): List<String> {
        val raw = prefs.getString(key_entries, null).orEmpty()
        if (raw.isEmpty()) return emptyList()
        return raw.split(separator).filter { it.isNotBlank() }.distinctBy { SearchText.fold(it) }.take(limit)
    }

    private fun persist(list: List<String>) {
        _entries.value = list
        prefs.edit().putString(key_entries, list.joinToString(separator)).apply()
    }

    companion object {
        const val limit = 10
        private const val min_length = 2
        private const val prefs_name = "aster_recent_searches"
        private const val key_entries = "entries"
        private const val separator = "\u0001"
    }
}
