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

package org.astermail.messages.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadDataCleanupTest {
    @Test
    fun only_the_deleted_thread_wallpapers_match() {
        assertTrue(is_thread_wallpaper("12_1700000000000", 12))
        assertFalse(is_thread_wallpaper("120_1700000000000", 12))
        assertFalse(is_thread_wallpaper("1_1700000000000", 12))
        assertFalse(is_thread_wallpaper("12", 12))
        assertEquals("wallpapers", thread_wallpaper_dir)
    }
}
