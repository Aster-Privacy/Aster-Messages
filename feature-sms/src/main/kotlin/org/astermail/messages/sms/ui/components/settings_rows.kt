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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

@Composable
fun settings_section_header(label: String, modifier: Modifier = Modifier) {
    settings_section_label(text = label, modifier = modifier)
}

@Composable
fun settings_group(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth(), content = content)
}

@Composable
fun settings_row(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    on_click: (() -> Unit)? = null,
    show_chevron: Boolean = on_click != null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    settings_panel_row(
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        icon = icon,
        on_click = on_click,
        enabled = enabled,
        show_chevron = show_chevron,
        trailing = trailing,
    )
}

@Composable
fun settings_switch_row(
    title: String,
    checked: Boolean,
    on_checked_change: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    settings_toggle_row(
        title = title,
        checked = checked,
        on_checked_change = on_checked_change,
        modifier = modifier,
        subtitle = subtitle,
        icon = icon,
        enabled = enabled,
    )
}
