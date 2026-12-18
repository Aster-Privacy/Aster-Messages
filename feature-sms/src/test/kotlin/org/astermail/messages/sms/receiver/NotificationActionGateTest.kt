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

package org.astermail.messages.sms.receiver

import org.astermail.messages.sms.receiver.NotificationActionReceiver.Companion.action_allowed
import org.astermail.messages.sms.receiver.NotificationActionReceiver.Companion.action_delete
import org.astermail.messages.sms.receiver.NotificationActionReceiver.Companion.action_dismissed
import org.astermail.messages.sms.receiver.NotificationActionReceiver.Companion.action_mark_read
import org.astermail.messages.sms.receiver.NotificationActionReceiver.Companion.action_reply
import org.astermail.messages.sms.receiver.NotificationActionReceiver.Companion.action_retry_scheduled
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationActionGateTest {
    @Test
    fun app_lock_stops_notification_actions_on_an_unlocked_phone() {
        listOf(action_reply, action_mark_read, action_delete, action_retry_scheduled).forEach {
            assertFalse(action_allowed(it, app_lock_on = true) { false })
        }
        assertTrue(action_allowed(action_dismissed, app_lock_on = true) { true })
    }

    @Test
    fun without_app_lock_only_delete_needs_an_unlocked_phone() {
        assertTrue(action_allowed(action_reply, app_lock_on = false) { true })
        assertFalse(action_allowed(action_delete, app_lock_on = false) { true })
        assertTrue(action_allowed(action_delete, app_lock_on = false) { false })
    }
}
