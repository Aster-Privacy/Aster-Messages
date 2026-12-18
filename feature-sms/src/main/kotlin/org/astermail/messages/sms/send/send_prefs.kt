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

package org.astermail.messages.sms.send

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

object MmsConversion {
    const val threshold_carrier = -1
    const val threshold_never = 0

    fun should_convert(segment_count: Int, user_threshold: Int, carrier_threshold: Int): Boolean {
        val effective = if (user_threshold == threshold_carrier) carrier_threshold else user_threshold
        return effective > 0 && segment_count > effective
    }
}

@Immutable
data class SendPrefsState(
    val undo_send: Boolean = false,
    val undo_window_ms: Long = SendPrefs.default_undo_window_ms,
    val mms_threshold: Int = MmsConversion.threshold_carrier,
) {
    val effective_undo_window_ms: Long
        get() = if (undo_send) undo_window_ms.coerceIn(SendPrefs.min_undo_window_ms, SendPrefs.max_undo_window_ms) else 0L
}

private val Context.send_prefs_store: DataStore<Preferences> by preferencesDataStore(name = "send_prefs")

class SendPrefs(private val context: Context) {
    private object Keys {
        val undo_send = booleanPreferencesKey("undo_send")
        val undo_window_ms = longPreferencesKey("undo_window_ms")
        val mms_threshold = intPreferencesKey("mms_threshold")
    }

    val state: Flow<SendPrefsState> = context.send_prefs_store.data.map { prefs ->
        SendPrefsState(
            undo_send = prefs[Keys.undo_send] ?: false,
            undo_window_ms = prefs[Keys.undo_window_ms] ?: default_undo_window_ms,
            mms_threshold = prefs[Keys.mms_threshold] ?: MmsConversion.threshold_carrier,
        )
    }.distinctUntilChanged()

    suspend fun set_undo_send(value: Boolean) {
        context.send_prefs_store.edit { it[Keys.undo_send] = value }
    }

    suspend fun set_mms_threshold(value: Int) {
        context.send_prefs_store.edit { it[Keys.mms_threshold] = value.coerceIn(MmsConversion.threshold_carrier, max_mms_threshold) }
    }

    companion object {
        const val default_undo_window_ms = 3_000L
        const val min_undo_window_ms = 2_000L
        const val max_undo_window_ms = 10_000L
        const val max_mms_threshold = 10
        val mms_threshold_choices: List<Int> = listOf(MmsConversion.threshold_carrier, MmsConversion.threshold_never, 2, 3, 4, 6, 8, 10)
    }
}
