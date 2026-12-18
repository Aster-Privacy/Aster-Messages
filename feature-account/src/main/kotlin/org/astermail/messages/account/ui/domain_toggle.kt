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

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.astermail.android.design.AsterDuration
import org.astermail.android.design.AsterEasing
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_reduce_motion

private val domain_toggle_height = 40.dp
private val domain_toggle_shape = SquircleShape(12.dp)

@Composable
internal fun domain_toggle(
    selected: String,
    on_select: (String) -> Unit,
) {
    val colors = AsterMaterial.colors
    val reduce_motion = aster_reduce_motion()
    val options = listOf("astermail.org", "aster.cx")
    val selected_index = options.indexOf(selected).coerceAtLeast(0)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(domain_toggle_height)
            .background(colors.bg_secondary, domain_toggle_shape)
            .padding(3.dp),
    ) {
        val pill_width = (maxWidth - 6.dp) / options.size
        val pill_offset = animateDpAsState(
            targetValue = pill_width * selected_index,
            animationSpec = if (reduce_motion) snap<Dp>() else tween<Dp>(200),
            label = "domain_pill_offset",
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(pill_offset.value.coerceAtLeast(0.dp).roundToPx(), 0) }
                .width(pill_width)
                .fillMaxHeight()
                .background(colors.accent_blue, SquircleShape(9.dp)),
        )

        Row(modifier = Modifier.fillMaxSize()) {
            options.forEach { opt ->
                val active = selected == opt
                val label_color by animateColorAsState(
                    targetValue = if (active) colors.on_accent else colors.text_muted,
                    animationSpec = if (reduce_motion) {
                        snap<Color>()
                    } else {
                        tween<Color>(durationMillis = AsterDuration.short_4, easing = AsterEasing.standard_enter)
                    },
                    label = "domain_label_color",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { on_select(opt) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "@$opt",
                        color = label_color,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}
