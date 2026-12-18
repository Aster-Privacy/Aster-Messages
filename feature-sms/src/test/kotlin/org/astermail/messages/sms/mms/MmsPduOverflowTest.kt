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


package org.astermail.messages.sms.mms

import org.junit.Assert.assertNull
import org.junit.Test

class MmsPduOverflowTest {
    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

    private val huge_value_length = bytes(0x8C, 0x82, 0xF0, 0x1F, 0x87, 0xFF, 0xFF, 0xFF, 0x7F, 0x00)

    @Test
    fun huge_value_length_on_unknown_header_is_rejected() {
        assertNull(MmsPdu.parse_notification_ind(huge_value_length))
        assertNull(MmsPdu.parse_retrieve_conf(huge_value_length))
        assertNull(MmsPdu.parse_send_conf(huge_value_length))
    }

    @Test
    fun value_length_past_end_is_rejected() {
        val input = bytes(0x8C, 0x82, 0xF0, 0x1F, 0x40, 0x01, 0x02)
        assertNull(MmsPdu.parse_notification_ind(input))
        assertNull(MmsPdu.parse_retrieve_conf(input))
    }
}
