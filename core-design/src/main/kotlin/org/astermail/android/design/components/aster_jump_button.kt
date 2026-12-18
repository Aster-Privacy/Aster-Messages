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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronUp
import java.text.NumberFormat
import org.astermail.android.design.AsterEasing
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.aster_elevation
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.aster_shadow
import org.astermail.android.design.bg_elevated

enum class aster_jump_direction { up, down }

val aster_jump_button_size = 48.dp
val aster_jump_button_shadow_room = 6.dp

private const val jump_enter_ms = 180
private const val jump_exit_ms = 150
private const val jump_hidden_scale = 0.8f
private const val jump_pressed_scale = 0.92f
private const val jump_badge_max = 99
private val jump_icon_size = 24.dp
private val jump_badge_size = 20.dp
private val jump_badge_padding = 6.dp

@Composable
fun aster_jump_button(
    visible: Boolean,
    direction: aster_jump_direction,
    content_description: String,
    on_click: () -> Unit,
    modifier: Modifier = Modifier,
    badge_count: Int = 0,
    badge_overflow_label: String? = null,
    container_color: Color = Color.Unspecified,
    content_color: Color = Color.Unspecified,
) {
    val colors = AsterMaterial.colors
    val reduce_motion = aster_reduce_motion()
    val locale = LocalConfiguration.current.locales[0]
    val badge_label = remember(badge_count, locale, badge_overflow_label) {
        if (badge_count > jump_badge_max && badge_overflow_label != null) {
            badge_overflow_label
        } else {
            NumberFormat.getIntegerInstance(locale).format(badge_count)
        }
    }
    val fill = if (container_color == Color.Unspecified) colors.bg_elevated else container_color
    val tint = if (content_color == Color.Unspecified) colors.text_primary else content_color
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (reduce_motion) {
            EnterTransition.None
        } else {
            fadeIn(tween(jump_enter_ms, easing = AsterEasing.emphasized_enter)) +
                scaleIn(tween(jump_enter_ms, easing = AsterEasing.emphasized_enter), initialScale = jump_hidden_scale)
        },
        exit = if (reduce_motion) {
            ExitTransition.None
        } else {
            fadeOut(tween(jump_exit_ms, easing = AsterEasing.emphasized_exit)) +
                scaleOut(tween(jump_exit_ms, easing = AsterEasing.emphasized_exit), targetScale = jump_hidden_scale)
        },
    ) {
        val interaction = remember { MutableInteractionSource() }
        val press_scale = remember_press_scale(interaction, jump_pressed_scale)
        Box(Modifier.padding(aster_jump_button_shadow_room)) {
            Box(
                modifier = Modifier
                    .size(aster_jump_button_size)
                    .graphicsLayer {
                        scaleX = press_scale.value
                        scaleY = press_scale.value
                    }
                    .aster_shadow(aster_elevation.floating, CircleShape)
                    .clip(CircleShape)
                    .background(fill)
                    .clickable(
                        interactionSource = interaction,
                        indication = ripple(),
                        role = Role.Button,
                        onClick = on_click,
                    )
                    .semantics { contentDescription = content_description },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (direction == aster_jump_direction.up) TablerIcons.ChevronUp else TablerIcons.ChevronDown,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(jump_icon_size),
                )
            }
            if (badge_count > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .height(jump_badge_size)
                        .widthIn(min = jump_badge_size)
                        .clip(CircleShape)
                        .background(colors.accent_blue)
                        .padding(horizontal = jump_badge_padding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = badge_label,
                        color = colors.on_accent,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
