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

package org.astermail.messages.sms.channel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerifiedSenderTest {
    @Test
    fun a_message_thread_using_the_channel_address_is_not_verified() {
        assertFalse(is_verified_sender(42L, aster_channel_address))
        assertFalse(is_verified_sender(0L, aster_channel_address))
        assertFalse(is_verified_sender(42L, "+15555550100"))
    }

    @Test
    fun only_the_in_app_channel_is_verified() {
        assertTrue(is_verified_sender(aster_channel_thread_id, aster_channel_address))
        assertFalse(is_verified_sender(aster_channel_thread_id, "+15555550100"))
    }
}
