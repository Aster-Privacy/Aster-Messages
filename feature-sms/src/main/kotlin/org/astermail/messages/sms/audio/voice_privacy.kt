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

package org.astermail.messages.sms.audio

import org.astermail.messages.sms.data.pending_delete
import org.astermail.messages.sms.data.pending_message_delete
import org.astermail.messages.sms.data.pending_thread_delete

object VoicePlaybackPrivacy {
    const val part_prefix = "content://mms/part/"

    fun stops_on_screen_off(app_lock_on: Boolean, lock_screen_hides_content: Boolean, playing: Boolean): Boolean =
        app_lock_on || (lock_screen_hides_content && !playing)

    fun stops_on_app_lock(lock_enabled: Boolean, locked: Boolean): Boolean = lock_enabled && locked

    fun keeps_screen_on(setting: Boolean, voice_playing: Boolean): Boolean = setting || voice_playing

    fun removed_by(message_id: Long, thread_id: Long, items: Collection<pending_delete>): Boolean = items.any { item ->
        when (item) {
            is pending_thread_delete -> thread_id > 0L && item.thread_id == thread_id
            is pending_message_delete -> item.is_mms && item.id == message_id
        }
    }
}
