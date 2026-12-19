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

package org.astermail.messages.sms.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CopyNoticeTest {
    @Test
    fun older_systems_get_a_copy_notice() {
        assertTrue(copy_needs_notice(29))
        assertTrue(copy_needs_notice(32))
    }

    @Test
    fun android_13_and_later_rely_on_the_system_clipboard_confirmation() {
        assertFalse(copy_needs_notice(33))
        assertFalse(copy_needs_notice(36))
    }
}
