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

import org.astermail.messages.account.lock.lock_timeout_ms
import org.astermail.messages.account.lock.should_lock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockTimeoutTest {
    @Test
    fun never_backgrounded_does_not_lock() {
        assertFalse(should_lock(null, 100_000L))
    }

    @Test
    fun short_background_does_not_lock() {
        assertFalse(should_lock(1_000L, 1_000L + lock_timeout_ms - 1))
    }

    @Test
    fun exact_timeout_locks() {
        assertTrue(should_lock(1_000L, 1_000L + lock_timeout_ms))
    }

    @Test
    fun long_background_locks() {
        assertTrue(should_lock(0L, 10 * 60 * 1000L))
    }

    @Test
    fun custom_timeout_is_respected() {
        assertTrue(should_lock(0L, 5_000L, timeout_ms = 5_000L))
        assertFalse(should_lock(0L, 4_999L, timeout_ms = 5_000L))
    }

    @Test
    fun default_timeout_is_thirty_seconds() {
        assertEquals(30_000L, lock_timeout_ms)
    }
}
