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

package org.astermail.messages.account.theme

import org.astermail.android.design.ColorThemeId
import org.astermail.messages.account.api.UserPreferencesPayload
import java.util.Locale

data class ThemeSyncValues(
    val color_theme: String,
    val theme_mode: String,
)

private val theme_modes = setOf("light", "dark", "system")

fun read_theme_mode(value: String): String? {
    val cleaned = value.trim().lowercase(Locale.ROOT)
    return if (cleaned in theme_modes) cleaned else null
}

fun color_theme_key(raw: String): String {
    val id = ColorThemeId.from_key(raw.trim().lowercase(Locale.ROOT))
    return if (id == ColorThemeId.custom) ColorThemeId.default.name else id.name
}

fun map_theme_sync(preferences: UserPreferencesPayload): ThemeSyncValues {
    val shared_mode = read_theme_mode(preferences.theme) ?: "system"
    val shared_color = preferences.color_theme.ifBlank { ColorThemeId.default.name }
    if (preferences.theme_sync_enabled_android) {
        return ThemeSyncValues(color_theme = color_theme_key(shared_color), theme_mode = shared_mode)
    }
    val mode = read_theme_mode(preferences.theme_android) ?: shared_mode
    val color = preferences.color_theme_android.ifBlank { shared_color }
    return ThemeSyncValues(color_theme = color_theme_key(color), theme_mode = mode)
}
