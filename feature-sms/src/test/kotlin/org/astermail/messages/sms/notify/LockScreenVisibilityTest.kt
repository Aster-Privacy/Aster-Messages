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
import org.junit.Assert.assertEquals
import org.junit.Test

class LockScreenVisibilityTest {
    @Test
    fun only_sender_only_depends_on_the_phone_setting() {
        assertEquals(true, LockScreenPrivacy.depends_on_system_setting(LockScreenLevel.sender_only))
        assertEquals(false, LockScreenPrivacy.depends_on_system_setting(LockScreenLevel.sender_and_message))
        assertEquals(false, LockScreenPrivacy.depends_on_system_setting(LockScreenLevel.nothing))
    }

    @Test
    fun nothing_keeps_the_notification_off_the_lock_screen() {
        assertEquals(NotificationCompat.VISIBILITY_SECRET, LockScreenPrivacy.visibility(LockScreenLevel.nothing))
    }

    @Test
    fun app_lock_keeps_the_notification_off_the_lock_screen() {
        val level = LockScreenPrivacy.effective(LockScreenLevel.sender_and_message, NotificationContentMode.hide_all, false)
        assertEquals(NotificationCompat.VISIBILITY_SECRET, LockScreenPrivacy.visibility(level))
    }

    @Test
    fun other_levels_use_the_public_version() {
        assertEquals(NotificationCompat.VISIBILITY_PRIVATE, LockScreenPrivacy.visibility(LockScreenLevel.sender_only))
        assertEquals(NotificationCompat.VISIBILITY_PRIVATE, LockScreenPrivacy.visibility(LockScreenLevel.sender_and_message))
    }
}
