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

package org.astermail.messages.sms.ui.theme_store

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperSizeTest {
    @Test
    fun normal_wallpapers_are_kept() {
        assertTrue(wallpaper_size_ok(1440, 3200, wallpaper_kind.full))
        assertTrue(wallpaper_size_ok(240, 320, wallpaper_kind.thumb))
    }

    @Test
    fun huge_or_extreme_images_are_refused() {
        assertFalse(wallpaper_size_ok(60_000, 60_000, wallpaper_kind.full))
        assertFalse(wallpaper_size_ok(8_000, 8_000, wallpaper_kind.full))
        assertFalse(wallpaper_size_ok(4_000, 4_000, wallpaper_kind.thumb))
        assertFalse(wallpaper_size_ok(8_000, 10, wallpaper_kind.full))
        assertFalse(wallpaper_size_ok(0, 100, wallpaper_kind.full))
    }
}
