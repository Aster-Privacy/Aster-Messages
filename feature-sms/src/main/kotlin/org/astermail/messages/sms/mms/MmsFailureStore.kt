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

package org.astermail.messages.sms.mms

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

class MmsFailureStore(private val context: Context) {
    private val prefs by lazy { context.getSharedPreferences(file_name, Context.MODE_PRIVATE) }
    private val state by lazy { MutableStateFlow(load()) }

    val failures: StateFlow<Map<Long, String>>
        get() = state

    fun put(message_id: Long, code: String) {
        state.update { it + (message_id to code) }
        prefs.edit().putString(message_id.toString(), code).apply()
    }

    fun remove(message_id: Long) {
        state.update { it - message_id }
        prefs.edit().remove(message_id.toString()).apply()
    }

    private fun load(): Map<Long, String> = prefs.all.entries.mapNotNull { (key, value) ->
        val id = key.toLongOrNull()
        if (id != null && value is String) id to value else null
    }.toMap()

    private companion object {
        const val file_name = "aster_mms_failures"
    }
}
