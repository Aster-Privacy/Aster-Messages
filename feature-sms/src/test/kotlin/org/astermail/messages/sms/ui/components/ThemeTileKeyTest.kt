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

import org.astermail.messages.sms.ui.theme_store.wallpaper_store
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTileKeyTest {
    @Test
    fun catalog_slugs_never_reuse_a_fixed_tile_key() {
        listOf("none", "photo", "header", "a").forEach { slug ->
            assertTrue(wallpaper_store.is_valid_slug(slug))
            assertFalse(remote_tile_key(slug) in fixed_tile_keys())
            assertFalse(remote_tile_key(slug).startsWith("header:"))
        }
    }
}
