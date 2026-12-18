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

import android.provider.Telephony
import org.junit.Assert.assertEquals
import org.junit.Test

class DeliveryStatusTest {
    @Test
    fun gsm_status_ranges_map_to_provider_status() {
        assertEquals(Telephony.Sms.STATUS_COMPLETE, SmsDeliveredReceiver.map_status(0x00, false))
        assertEquals(Telephony.Sms.STATUS_PENDING, SmsDeliveredReceiver.map_status(0x20, false))
        assertEquals(Telephony.Sms.STATUS_FAILED, SmsDeliveredReceiver.map_status(0x45, false))
    }

    @Test
    fun cdma_error_class_maps_to_provider_status() {
        assertEquals(Telephony.Sms.STATUS_COMPLETE, SmsDeliveredReceiver.map_status(0, true))
        assertEquals(Telephony.Sms.STATUS_PENDING, SmsDeliveredReceiver.map_status(2 shl 24, true))
        assertEquals(Telephony.Sms.STATUS_FAILED, SmsDeliveredReceiver.map_status(3 shl 24, true))
    }
}
