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

package org.astermail.android.design.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpring
import org.astermail.android.design.aster_elevation
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.aster_shadow
import org.astermail.android.design.aster_sheet_container_color

private val sheet_shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val sheet_row_height = 56.dp
private val sheet_icon_size = 24.dp
private val sheet_icon_gap = 16.dp
private val sheet_horizontal_padding = 24.dp
private val sheet_title_bottom = 8.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AsterBottomSheet(
    on_dismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    header: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AsterMaterial.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val appearance = remember_host_bar_appearance()
    ModalBottomSheet(
        onDismissRequest = on_dismiss,
        modifier = modifier.aster_shadow(aster_elevation.floating, sheet_shape),
        sheetState = state,
        shape = sheet_shape,
        containerColor = aster_sheet_container_color(colors),
        contentColor = colors.text_primary,
        tonalElevation = 0.dp,
        scrimColor = Color.Transparent,
        dragHandle = { AsterDragHandle() },
        contentWindowInsets = { BottomSheetDefaults.windowInsets },
        properties = ModalBottomSheetProperties(
            isAppearanceLightStatusBars = appearance.light_status,
            isAppearanceLightNavigationBars = appearance.light_navigation,
        ),
    ) {
        AsterEdgeToEdgeDialogWindow(appearance)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 8.dp),
        ) {
            if (header != null) {
                header()
            }
            if (title != null) {
                Column(modifier = Modifier.padding(start = sheet_horizontal_padding, end = sheet_horizontal_padding, bottom = sheet_title_bottom)) {
                    Text(
                        text = title,
                        color = colors.text_primary,
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            color = colors.text_tertiary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
            content()
        }
    }
}

@Composable
fun AsterSheetRow(
    label: String,
    icon: ImageVector,
    on_click: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    destructive: Boolean = false,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = AsterMaterial.colors
    val reduce_motion = aster_reduce_motion()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressed_fill = animateColorAsState(
        targetValue = if (pressed && enabled) colors.dropdown_hover else colors.dropdown_hover.copy(alpha = 0f),
        animationSpec = if (reduce_motion) snap() else AsterSpring.fast_effects(),
        label = "sheet_row_pressed",
    )
    val tint = when {
        !enabled -> colors.text_muted
        destructive -> colors.danger
        else -> colors.text_primary
    }
    val icon_tint = when {
        !enabled -> colors.text_muted
        destructive -> colors.danger
        else -> colors.text_secondary
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sheet_row_height)
            .drawBehind { drawRect(pressed_fill.value) }
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = on_click,
            )
            .padding(horizontal = sheet_horizontal_padding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = icon_tint,
            modifier = Modifier.size(sheet_icon_size),
        )
        Spacer(Modifier.width(sheet_icon_gap))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = tint,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Medium,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = colors.text_tertiary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
fun AsterSheetSpacer() {
    Spacer(Modifier.height(4.dp))
}
