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

package org.astermail.messages.account.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.ChevronDown
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.components.aster_menu
import org.astermail.android.design.components.aster_menu_item
import org.astermail.messages.account.R

internal val sign_in_domains = listOf("astermail.org", "aster.me", "aster.cx")
internal val register_domains = listOf("astermail.org", "aster.cx")

@Composable
internal fun domain_picker(
    selected: String,
    options: List<String>,
    on_select: (String) -> Unit,
    enabled: Boolean = true,
) {
    val colors = AsterMaterial.colors
    var expanded by remember { mutableStateOf(false) }
    val switch_label = stringResource(R.string.account_switch_domain)
    Box {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = enabled, onClickLabel = switch_label, role = Role.DropdownList) { expanded = true }
                .semantics { contentDescription = "$switch_label, @$selected" }
                .padding(start = AsterSpacing.sm, end = AsterSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "@$selected", color = colors.text_secondary, fontSize = 15.sp)
            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = TablerIcons.ChevronDown,
                contentDescription = null,
                tint = colors.text_muted,
                modifier = Modifier.size(16.dp),
            )
        }
        aster_menu(
            expanded = expanded,
            on_dismiss = { expanded = false },
            min_width = 180.dp,
        ) {
            options.forEach { domain ->
                aster_menu_item(
                    label = "@$domain",
                    selected = domain == selected,
                    on_click = {
                        on_select(domain)
                        expanded = false
                    },
                )
            }
        }
    }
}
