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

package org.astermail.messages.sms.send

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsConversionTest {
    @Test
    fun user_threshold_converts_above_limit() {
        assertFalse(MmsConversion.should_convert(3, 3, 0))
        assertTrue(MmsConversion.should_convert(4, 3, 0))
    }

    @Test
    fun carrier_threshold_applies_when_user_defers() {
        assertTrue(MmsConversion.should_convert(5, MmsConversion.threshold_carrier, 4))
        assertFalse(MmsConversion.should_convert(5, MmsConversion.threshold_carrier, 0))
    }

    @Test
    fun never_keeps_sms() {
        assertFalse(MmsConversion.should_convert(50, MmsConversion.threshold_never, 2))
    }

    @Test
    fun routing_skips_attachments_and_empty_text() {
        assertFalse(SendRouting.use_mms_for_length(1, "a".repeat(400), 1, 2, 0))
        assertFalse(SendRouting.use_mms_for_length(1, "", 0, 2, 0))
        assertTrue(SendRouting.use_mms_for_length(1, "a".repeat(400), 0, 2, 0))
    }
}
