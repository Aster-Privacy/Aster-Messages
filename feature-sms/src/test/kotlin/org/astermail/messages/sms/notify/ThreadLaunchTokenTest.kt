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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadLaunchTokenTest {
    @Test
    fun equal_tokens_match() {
        assertTrue(ThreadLaunchToken.matches("a1b2c3d4", "a1b2c3d4"))
    }

    @Test
    fun different_tokens_do_not_match() {
        assertFalse(ThreadLaunchToken.matches("a1b2c3d4", "a1b2c3d5"))
        assertFalse(ThreadLaunchToken.matches("a1b2c3d4", "a1b2c3"))
    }

    @Test
    fun missing_tokens_never_match() {
        assertFalse(ThreadLaunchToken.matches(null, null))
        assertFalse(ThreadLaunchToken.matches("", ""))
        assertFalse(ThreadLaunchToken.matches("a1b2c3d4", null))
        assertFalse(ThreadLaunchToken.matches(null, "a1b2c3d4"))
        assertFalse(ThreadLaunchToken.matches("a1b2c3d4", ""))
    }
}
