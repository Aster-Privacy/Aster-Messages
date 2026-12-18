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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.X
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.components.AsterDivider
import org.astermail.android.design.components.AsterIconButton

data class select_action(
    val label: String,
    val icon: ImageVector,
    val on_click: () -> Unit,
    val destructive: Boolean = false,
)

@Composable
fun select_mode_top_bar(
    count_label: String,
    close_label: String,
    on_close: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    inset_status_bar: Boolean = true,
    height: Dp = 56.dp,
) {
    val colors = AsterMaterial.colors
    Surface(modifier = modifier.fillMaxWidth(), color = colors.bg_primary) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (inset_status_bar) Modifier.statusBarsPadding() else Modifier)
                .height(height)
                .padding(horizontal = AsterSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsterIconButton(
                icon = TablerIcons.X,
                content_description = close_label,
                onClick = on_close,
                tint = colors.text_primary,
                icon_size = 24,
            )
            Text(
                text = count_label,
                color = colors.text_primary,
                style = TextStyle(
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    lineHeightStyle = LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.Both,
                    ),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = AsterSpacing.sm),
            )
            if (trailing != null) trailing()
        }
    }
}

@Composable
fun select_mode_bottom_bar(
    actions: List<select_action>,
    modifier: Modifier = Modifier,
) {
    val colors = AsterMaterial.colors
    Surface(modifier = modifier.fillMaxWidth(), color = colors.bg_primary) {
        Column {
            AsterDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(vertical = AsterSpacing.sm, horizontal = AsterSpacing.xs),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                actions.forEach { action ->
                    bottom_select_action(action, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun bottom_select_action(action: select_action, modifier: Modifier) {
    val colors = AsterMaterial.colors
    val tint: Color = if (action.destructive) colors.danger else colors.text_primary
    Column(
        modifier = modifier
            .clip(SquircleShape(18.dp))
            .clickable(role = Role.Button, onClick = action.on_click)
            .widthIn(min = 56.dp)
            .padding(vertical = AsterSpacing.sm, horizontal = AsterSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = action.icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = action.label,
            color = tint,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
