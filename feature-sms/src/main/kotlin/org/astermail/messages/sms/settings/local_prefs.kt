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

package org.astermail.messages.sms.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LockScreenLevel { sender_and_message, sender_only, nothing }

enum class PhotoSendSize(val long_edge: Int) {
    original(4096),
    large(1600),
    medium(1024),
    small(640),
}

object LocalPrefs {
    private const val file_name = "aster_local_prefs"
    private const val key_recycle_bin = "recycle_bin_enabled"
    private const val key_lock_screen = "lock_screen_level"
    private const val key_keep_archived = "keep_archived"
    private const val key_photo_size = "photo_send_size"

    @Volatile
    private var prefs: SharedPreferences? = null

    private val recycle_state = MutableStateFlow(true)
    private val lock_state = MutableStateFlow(LockScreenLevel.nothing)
    private val archived_state = MutableStateFlow(false)
    private val photo_state = MutableStateFlow(PhotoSendSize.large)

    val recycle_bin_enabled: StateFlow<Boolean> = recycle_state.asStateFlow()
    val lock_screen_level: StateFlow<LockScreenLevel> = lock_state.asStateFlow()
    val keep_archived: StateFlow<Boolean> = archived_state.asStateFlow()
    val photo_send_size: StateFlow<PhotoSendSize> = photo_state.asStateFlow()

    fun load(context: Context): SharedPreferences {
        prefs?.let { return it }
        synchronized(this) {
            prefs?.let { return it }
            val created = context.applicationContext.getSharedPreferences(file_name, Context.MODE_PRIVATE)
            recycle_state.value = created.getBoolean(key_recycle_bin, true)
            lock_state.value = parse_lock_level(created.getString(key_lock_screen, null))
            archived_state.value = created.getBoolean(key_keep_archived, false)
            photo_state.value = parse_photo_size(created.getString(key_photo_size, null))
            prefs = created
            return created
        }
    }

    fun recycle_bin_enabled(context: Context): Boolean {
        load(context)
        return recycle_state.value
    }

    fun lock_screen_level(context: Context): LockScreenLevel {
        load(context)
        return lock_state.value
    }

    fun keep_archived(context: Context): Boolean {
        load(context)
        return archived_state.value
    }

    fun photo_send_size(context: Context): PhotoSendSize {
        load(context)
        return photo_state.value
    }

    fun set_recycle_bin_enabled(context: Context, value: Boolean) {
        recycle_state.value = value
        load(context).edit().putBoolean(key_recycle_bin, value).apply()
    }

    fun set_lock_screen_level(context: Context, value: LockScreenLevel) {
        lock_state.value = value
        load(context).edit().putString(key_lock_screen, value.name).apply()
    }

    fun set_keep_archived(context: Context, value: Boolean) {
        archived_state.value = value
        load(context).edit().putBoolean(key_keep_archived, value).apply()
    }

    fun set_photo_send_size(context: Context, value: PhotoSendSize) {
        photo_state.value = value
        load(context).edit().putString(key_photo_size, value.name).apply()
    }

    fun parse_lock_level(raw: String?): LockScreenLevel =
        LockScreenLevel.entries.firstOrNull { it.name == raw } ?: LockScreenLevel.nothing

    fun parse_photo_size(raw: String?): PhotoSendSize =
        PhotoSendSize.entries.firstOrNull { it.name == raw } ?: PhotoSendSize.large
}
