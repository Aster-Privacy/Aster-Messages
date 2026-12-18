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

import org.astermail.messages.sms.receiver.NotificationActionReceiver
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduledRetryActionTest {
    @Test
    fun retry_is_offered_only_when_it_can_run() {
        assertTrue(NotificationPrivacy.offers_scheduled_retry(missing_attachment = false, app_lock_on = false))
        assertFalse(NotificationPrivacy.offers_scheduled_retry(missing_attachment = false, app_lock_on = true))
        assertFalse(NotificationPrivacy.offers_scheduled_retry(missing_attachment = true, app_lock_on = false))
    }

    @Test
    fun an_offered_retry_is_accepted_by_the_receiver() {
        listOf(false, true).forEach { lock_on ->
            listOf(false, true).forEach { device_locked ->
                if (NotificationPrivacy.offers_scheduled_retry(false, lock_on)) {
                    assertTrue(NotificationActionReceiver.action_allowed(NotificationActionReceiver.action_retry_scheduled, lock_on) { device_locked })
                }
            }
        }
    }
}
