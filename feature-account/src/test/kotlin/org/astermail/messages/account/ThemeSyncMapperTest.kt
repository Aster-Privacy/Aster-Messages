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

import org.astermail.messages.account.api.UserPreferencesPayload
import org.astermail.messages.account.theme.ThemeSyncValues
import org.astermail.messages.account.theme.color_theme_key
import org.astermail.messages.account.theme.map_theme_sync
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeSyncMapperTest {
    @Test
    fun shared_values_win_when_android_sync_enabled() {
        val payload = UserPreferencesPayload(
            theme = "dark",
            color_theme = "purple",
            theme_sync_enabled_android = true,
            theme_android = "light",
            color_theme_android = "teal",
        )
        assertEquals(ThemeSyncValues("purple", "dark"), map_theme_sync(payload))
    }

    @Test
    fun android_overrides_win_when_sync_disabled() {
        val payload = UserPreferencesPayload(
            theme = "dark",
            color_theme = "purple",
            theme_sync_enabled_android = false,
            theme_android = "light",
            color_theme_android = "teal",
        )
        assertEquals(ThemeSyncValues("teal", "light"), map_theme_sync(payload))
    }

    @Test
    fun blank_android_overrides_fall_back_to_shared() {
        val payload = UserPreferencesPayload(
            theme = "light",
            color_theme = "rose",
            theme_sync_enabled_android = false,
        )
        assertEquals(ThemeSyncValues("rose", "light"), map_theme_sync(payload))
    }

    @Test
    fun unknown_color_theme_maps_to_default() {
        assertEquals("default", color_theme_key("neon"))
        assertEquals("default", color_theme_key(""))
    }

    @Test
    fun custom_color_theme_maps_to_default() {
        assertEquals("default", color_theme_key("custom"))
    }

    @Test
    fun known_color_themes_pass_through() {
        assertEquals("aster_blue", color_theme_key("aster_blue"))
        assertEquals("dynamic", color_theme_key(" Dynamic "))
    }

    @Test
    fun unknown_theme_mode_maps_to_system() {
        val payload = UserPreferencesPayload(theme = "sepia", color_theme = "green")
        assertEquals(ThemeSyncValues("green", "system"), map_theme_sync(payload))
    }
}
