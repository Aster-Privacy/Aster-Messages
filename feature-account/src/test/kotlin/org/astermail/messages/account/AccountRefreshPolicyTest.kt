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

package org.astermail.messages.account

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountRefreshPolicyTest {
    @Test
    fun first_foreground_refreshes_even_right_after_boot() {
        assertTrue(refresh_due(now_ms = 5_000L, last_refresh_ms = null, interval_ms = 60_000L))
    }

    @Test
    fun refresh_waits_for_the_interval() {
        assertFalse(refresh_due(now_ms = 70_000L, last_refresh_ms = 20_000L, interval_ms = 60_000L))
        assertTrue(refresh_due(now_ms = 80_000L, last_refresh_ms = 20_000L, interval_ms = 60_000L))
    }
}
