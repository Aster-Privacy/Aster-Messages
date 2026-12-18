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

package org.astermail.messages.sms.channel

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import compose.icons.TablerIcons
import compose.icons.tablericons.BellOff
import compose.icons.tablericons.Check
import org.astermail.android.design.AsterDuration
import org.astermail.android.design.AsterEasing
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.aster_reduce_motion
import org.astermail.messages.sms.R
import org.astermail.messages.sms.ui.components.aster_channel_avatar
import org.astermail.messages.sms.ui.components.conversation_card_padding
import org.astermail.messages.sms.ui.components.format_list_time
import org.astermail.messages.sms.ui.components.inbox_avatar_size
import org.astermail.messages.sms.ui.components.inbox_avatar_text_gap
import org.astermail.messages.sms.ui.components.inbox_card_color
import org.astermail.messages.sms.ui.components.inbox_card_content_padding
import org.astermail.messages.sms.ui.components.inbox_card_pressed_color
import org.astermail.messages.sms.ui.components.inbox_group_shape
import org.astermail.messages.sms.ui.components.inbox_line_gap
import org.astermail.messages.sms.ui.components.inbox_row_min_height
import org.astermail.messages.sms.ui.components.inbox_row_vertical_padding
import org.astermail.messages.sms.ui.components.inbox_unread_dot
import org.astermail.messages.sms.ui.components.pin_icon_filled
import org.astermail.messages.sms.ui.components.verified_badge
import org.astermail.messages.sms.ui.components.verified_badge_gap
import org.astermail.android.design.unread_accent

private val trailing_glyph_size = 14.dp
private val pin_glyph_size = 16.dp
private val trailing_gap = 8.dp
private val mute_time_gap = 4.dp
private val check_glyph_size = 32.dp
private val check_mark_size = 20.dp
private const val avatar_shrink = 0.4f
private const val check_ms = 150

@Composable
fun remember_aster_channel_state(): ChannelState {
    val context = LocalContext.current
    val channel = remember { AsterChannel.get(context) }
    val state by channel.state.collectAsStateWithLifecycle(initialValue = channel.last_state ?: ChannelState.initial)
    return state
}

@Composable
fun aster_channel_row(
    state: ChannelState,
    on_click: () -> Unit,
    modifier: Modifier = Modifier,
    on_long_click: () -> Unit = {},
    on_long_click_label: String? = null,
    is_first: Boolean = true,
    is_last: Boolean = true,
    selected: Boolean = false,
    select_mode: Boolean = false,
) {
    val colors = AsterMaterial.colors
    val context = LocalContext.current
    val resources = LocalResources.current
    val reduce_motion = aster_reduce_motion()
    val latest = state.latest
    val unread = state.unread_count > 0
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val card_color = remember(colors) { inbox_card_color(colors) }
    val pressed_color = remember(colors) { inbox_card_pressed_color(colors) }
    val shape = remember(is_first, is_last) { inbox_group_shape(is_first, is_last) }
    val bg_target = when {
        selected -> colors.bg_selected
        pressed && !select_mode -> pressed_color
        else -> card_color
    }
    val bg = animateColorAsState(
        bg_target,
        tween(
            when {
                reduce_motion -> AsterDuration.instant
                pressed -> AsterDuration.tap_down
                else -> AsterDuration.tap_up
            },
        ),
        label = "aster_channel_row_bg",
    )
    val check_progress = animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (reduce_motion) tween(AsterDuration.instant) else tween(check_ms, easing = AsterEasing.emphasized_enter),
        label = "aster_channel_row_check",
    )
    val show_check = select_mode || selected
    val time_label = remember(latest?.posted_at) { latest?.let { format_list_time(context, it.posted_at) }.orEmpty() }
    val snippet = latest?.let { resources.getString(it.title_res) }.orEmpty()
    val unread_state = if (unread) {
        resources.getQuantityString(R.plurals.channel_unread_posts, state.unread_count, state.unread_count)
    } else {
        null
    }
    val name = resources.getString(R.string.channel_name)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(conversation_card_padding(is_last))
            .clip(shape)
            .drawBehind { drawRect(bg.value) }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = on_click,
                onLongClick = on_long_click,
                onLongClickLabel = on_long_click_label,
                hapticFeedbackEnabled = true,
            )
            .semantics { if (unread_state != null) stateDescription = unread_state }
            .defaultMinSize(minHeight = inbox_row_min_height)
            .padding(horizontal = inbox_card_content_padding, vertical = inbox_row_vertical_padding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(inbox_avatar_size), contentAlignment = Alignment.Center) {
            val avatar_modifier = if (show_check) {
                Modifier.graphicsLayer {
                    val progress = check_progress.value.coerceIn(0f, 1f)
                    val avatar_scale = 1f - progress * avatar_shrink
                    scaleX = avatar_scale
                    scaleY = avatar_scale
                    alpha = 1f - progress
                }
            } else {
                Modifier
            }
            aster_channel_avatar(size = inbox_avatar_size, modifier = avatar_modifier)
            if (show_check) {
                Box(
                    modifier = Modifier
                        .size(check_glyph_size)
                        .graphicsLayer {
                            val progress = check_progress.value
                            scaleX = progress
                            scaleY = progress
                            alpha = progress.coerceIn(0f, 1f)
                        }
                        .background(colors.accent_blue, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = TablerIcons.Check,
                        contentDescription = null,
                        tint = colors.on_accent,
                        modifier = Modifier.size(check_mark_size),
                    )
                }
            }
        }
        Spacer(Modifier.width(inbox_avatar_text_gap))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = name,
                        color = colors.text_primary,
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                        fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(verified_badge_gap))
                    verified_badge(text_size = 16.sp)
                }
                if (state.muted) {
                    Icon(
                        imageVector = TablerIcons.BellOff,
                        contentDescription = resources.getString(R.string.channel_muted_state),
                        tint = colors.text_muted,
                        modifier = Modifier
                            .padding(start = trailing_gap, end = mute_time_gap)
                            .size(trailing_glyph_size),
                    )
                }
                Text(
                    text = time_label,
                    color = if (unread) colors.text_secondary else colors.text_tertiary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    modifier = Modifier.padding(start = if (state.muted) 0.dp else trailing_gap),
                )
            }
            Spacer(Modifier.height(inbox_line_gap))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = snippet,
                    color = if (unread) colors.text_secondary else colors.text_tertiary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = if (unread) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (unread) {
                    Box(
                        modifier = Modifier
                            .padding(start = trailing_gap)
                            .size(inbox_unread_dot)
                            .background(if (state.muted) colors.text_muted else colors.unread_accent, CircleShape),
                    )
                } else if (state.pinned) {
                    Icon(
                        imageVector = pin_icon_filled,
                        contentDescription = resources.getString(R.string.channel_pinned_state),
                        tint = colors.text_tertiary,
                        modifier = Modifier.padding(start = trailing_gap).size(pin_glyph_size),
                    )
                }
            }
        }
    }
}
