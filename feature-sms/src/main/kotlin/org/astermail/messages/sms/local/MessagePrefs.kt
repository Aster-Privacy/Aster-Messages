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

class MessagePrefs(context: Context) {
    private val prefs: SharedPreferences by lazy {
        context.applicationContext.getSharedPreferences(file_name, Context.MODE_PRIVATE)
    }
    private val _auto_delete_otp = MutableStateFlow(false)
    val auto_delete_otp: StateFlow<Boolean> = _auto_delete_otp.asStateFlow()

    @Volatile
    private var loaded = false

    fun load() {
        if (loaded) return
        loaded = true
        _auto_delete_otp.value = try {
            prefs.getBoolean(key_auto_delete_otp, false)
        } catch (e: RuntimeException) {
            false
        }
    }

    fun set_auto_delete_otp(enabled: Boolean) {
        load()
        val was_enabled = _auto_delete_otp.value
        _auto_delete_otp.value = enabled
        try {
            prefs.edit().putBoolean(key_auto_delete_otp, enabled).apply {
                if (enabled && (!was_enabled || !prefs.contains(key_otp_watermark))) putLong(key_otp_watermark, System.currentTimeMillis())
            }.apply()
        } catch (e: RuntimeException) {
            return
        }
    }

    fun otp_enabled_since(): Long = try {
        prefs.getLong(key_otp_watermark, 0L)
    } catch (e: RuntimeException) {
        0L
    }

    companion object {
        private const val file_name = "message_prefs"
        private const val key_auto_delete_otp = "auto_delete_otp"
        private const val key_otp_watermark = "auto_delete_otp_since"
    }
}
