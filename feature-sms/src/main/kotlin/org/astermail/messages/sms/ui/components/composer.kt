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

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Plus
import compose.icons.tablericons.Send
import org.astermail.android.design.AsterEasing
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.remember_press_scale
import org.astermail.android.design.mirror_in_rtl

private val message_composer_hit = 48.dp
private val message_composer_plus_visual = 40.dp
private val message_composer_field_shape = SquircleShape(24.dp)
private const val message_composer_press_scale = 0.88f
private const val message_composer_swap_ms = 150

@Composable
fun message_composer(
    draft: String,
    on_draft_change: (String) -> Unit,
    on_send: () -> Unit,
    placeholder: String,
    send_label: String,
    attach_label: String,
    modifier: Modifier = Modifier,
    sending: Boolean = false,
    can_send: Boolean = draft.isNotBlank(),
    segments: Int = 1,
    segments_label: String? = null,
    sim_label: String? = null,
    on_sim_click: (() -> Unit)? = null,
    on_attach: (() -> Unit)? = null,
) {
    val colors = AsterMaterial.colors
    val reduce_motion = aster_reduce_motion()
    val field_bg = search_field_bg_color(colors)
    val show_segments = segments > 1 && segments_label != null
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.bg_primary)
            .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
    ) {
        if (show_segments || sim_label != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = message_composer_hit + 12.dp, end = 0.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (sim_label != null) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = if (on_sim_click != null) message_composer_hit else 32.dp)
                            .let { if (on_sim_click != null) it.clickable(role = Role.Button, onClick = on_sim_click) else it },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = sim_label,
                            color = colors.text_secondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(field_bg)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (show_segments && segments_label != null) {
                    Text(
                        text = segments_label,
                        color = colors.text_secondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.width(message_composer_hit),
                        maxLines = 1,
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            if (on_attach != null) {
                val interaction = remember { MutableInteractionSource() }
                val press = remember_press_scale(interaction, message_composer_press_scale)
                Box(
                    modifier = Modifier
                        .size(message_composer_hit)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Button,
                            onClick = on_attach,
                        )
                        .semantics { contentDescription = attach_label },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(message_composer_plus_visual)
                            .graphicsLayer {
                                scaleX = press.value
                                scaleY = press.value
                            }
                            .clip(CircleShape)
                            .background(field_bg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = TablerIcons.Plus,
                            contentDescription = null,
                            tint = colors.text_secondary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = message_composer_hit)
                    .clip(message_composer_field_shape)
                    .background(field_bg)
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (draft.isEmpty()) {
                    Text(
                        text = placeholder,
                        color = colors.text_tertiary,
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = draft,
                    onValueChange = on_draft_change,
                    textStyle = TextStyle(color = colors.text_primary, fontSize = 16.sp, lineHeight = 22.sp),
                    cursorBrush = SolidColor(colors.text_primary),
                    maxLines = 6,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        keyboardType = KeyboardType.Text,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.width(4.dp))
            val send_enabled = can_send && !sending
            val interaction = remember { MutableInteractionSource() }
            val press = remember_press_scale(interaction, message_composer_press_scale)
            val active = animateFloatAsState(
                targetValue = if (can_send) 1f else 0f,
                animationSpec = if (reduce_motion) snap() else tween(message_composer_swap_ms, easing = AsterEasing.standard_in_out),
                label = "message_composer_active",
            )
            val send_bg = animateColorAsState(
                targetValue = if (can_send) colors.accent_blue else field_bg,
                animationSpec = if (reduce_motion) snap() else tween(message_composer_swap_ms, easing = AsterEasing.standard_in_out),
                label = "message_composer_send_bg",
            )
            val send_tint by animateColorAsState(
                targetValue = if (can_send) colors.on_accent else colors.text_muted,
                animationSpec = if (reduce_motion) snap() else tween(message_composer_swap_ms, easing = AsterEasing.standard_in_out),
                label = "message_composer_send_tint",
            )
            Box(
                modifier = Modifier
                    .size(message_composer_hit)
                    .graphicsLayer {
                        scaleX = press.value
                        scaleY = press.value
                    }
                    .drawBehind { drawCircle(color = send_bg.value) }
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = send_enabled,
                        role = Role.Button,
                        onClick = on_send,
                    )
                    .semantics { contentDescription = send_label },
                contentAlignment = Alignment.Center,
            ) {
                if (sending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = send_tint,
                    )
                } else {
                    Icon(
                        imageVector = TablerIcons.Send,
                        contentDescription = null,
                        tint = send_tint,
                        modifier = Modifier
                            .size(20.dp)
                            .mirror_in_rtl()
                            .graphicsLayer {
                                val t = active.value
                                val s = 0.85f + 0.15f * t
                                scaleX = s
                                scaleY = s
                                rotationZ = 45f * (1f - t)
                            },
                    )
                }
            }
        }
    }
}
