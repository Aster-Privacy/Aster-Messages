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

package org.astermail.messages.sms.notify

import androidx.core.app.NotificationCompat
import org.astermail.messages.sms.settings.LockScreenLevel

object LockScreenPrivacy {
    fun effective(level: LockScreenLevel, mode: NotificationContentMode, is_code: Boolean): LockScreenLevel = when {
        mode == NotificationContentMode.hide_all -> LockScreenLevel.nothing
        level == LockScreenLevel.nothing -> LockScreenLevel.nothing
        level == LockScreenLevel.sender_and_message && (is_code || !NotificationPrivacy.shows_body(mode)) -> LockScreenLevel.sender_only
        else -> level
    }

    fun shows_sender(level: LockScreenLevel): Boolean = level != LockScreenLevel.nothing

    fun shows_body(level: LockScreenLevel): Boolean = level == LockScreenLevel.sender_and_message

    fun depends_on_system_setting(level: LockScreenLevel): Boolean = level == LockScreenLevel.sender_only

    fun visibility(level: LockScreenLevel): Int =
        if (level == LockScreenLevel.nothing) NotificationCompat.VISIBILITY_SECRET else NotificationCompat.VISIBILITY_PRIVATE
}
