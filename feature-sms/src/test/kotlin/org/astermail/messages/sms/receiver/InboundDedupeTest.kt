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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InboundDedupeTest {
    @Test
    fun same_sender_and_timestamp_is_duplicate() {
        assertTrue(InboundDedupe.is_duplicate("+15551234567", 1_000L, "5551234567", 1_000L))
    }

    @Test
    fun missing_timestamp_is_never_duplicate() {
        assertFalse(InboundDedupe.is_duplicate("+15551234567", 0L, "+15551234567", 0L))
        assertFalse(InboundDedupe.is_duplicate("+15551234567", 1_000L, "+15551234567", 0L))
        assertFalse(InboundDedupe.is_duplicate("+15551234567", 0L, "+15551234567", 1_000L))
    }

    @Test
    fun different_timestamp_is_not_duplicate() {
        assertFalse(InboundDedupe.is_duplicate("+15551234567", 1_000L, "+15551234567", 2_000L))
    }

    @Test
    fun different_sender_is_not_duplicate() {
        assertFalse(InboundDedupe.is_duplicate("+15551234567", 1_000L, "+15551234568", 1_000L))
    }
}
