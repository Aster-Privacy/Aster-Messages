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
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.AlertCircle
import compose.icons.tablericons.BellOff
import compose.icons.tablericons.Check
import compose.icons.tablericons.Clock
import java.text.NumberFormat
import org.astermail.android.design.AsterDuration
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterEasing
import org.astermail.android.design.aster_reduce_motion
import org.astermail.messages.sms.R
import org.astermail.android.design.unread_accent
import org.astermail.android.design.on_unread_accent

enum class row_status { none, draft, sending, sent, delivered, failed }

private val trailing_glyph_size = 14.dp
private val status_glyph_size = 15.dp
private val status_glyph_gap = 5.dp
private val check_glyph_size = 32.dp
private val check_mark_size = 20.dp
private val mute_time_gap = 4.dp
private val snippet_trailing_gap = 8.dp
private val badge_text_padding = 6.dp
private val snippet_line_height = 20.dp
private const val snippet_max_lines = 1
private val pin_glyph_size = 16.dp
const val avatar_initial_ratio = 20f / 52f
private const val badge_cap = 99
private const val avatar_shrink = 0.4f

fun unread_badge_label(count: Int): String =
    if (count > badge_cap) "$badge_cap+" else NumberFormat.getIntegerInstance().format(count)

@Composable
fun conversation_row(
    title: String,
    snippet: String,
    time_label: String,
    avatar_key: String,
    modifier: Modifier = Modifier,
    photo_uri: String? = null,
    is_group: Boolean = false,
    member_names: List<String> = emptyList(),
    unread: Boolean = false,
    status: row_status = row_status.none,
    pinned: Boolean = false,
    muted: Boolean = false,
    selected: Boolean = false,
    select_mode: Boolean = false,
    is_first: Boolean = true,
    is_last: Boolean = true,
    on_avatar_click: (() -> Unit)? = null,
    avatar_description: String? = null,
    on_click: () -> Unit,
    on_long_click: () -> Unit,
    on_long_click_label: String? = null,
    on_press: () -> Unit = {},
    unread_count: Int = if (unread) 1 else 0,
    snippet_prefix: String? = null,
    snippet_prefix_alert: Boolean = true,
) {
    val colors = AsterMaterial.colors
    val resources = LocalResources.current
    val reduce_motion = aster_reduce_motion()
    val interaction = remember { MutableInteractionSource() }
    var pressed by remember { mutableStateOf(false) }
    val current_on_press = rememberUpdatedState(on_press)
    LaunchedEffect(interaction) {
        interaction.interactions.collect {
            when (it) {
                is PressInteraction.Press -> {
                    pressed = true
                    current_on_press.value()
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
            }
        }
    }
    LaunchedEffect(selected, select_mode) { pressed = false }
    val card_color = remember(colors) { inbox_card_color(colors) }
    val pressed_color = remember(colors) { inbox_card_pressed_color(colors) }
    val shape = remember(is_first, is_last) { inbox_group_shape(is_first, is_last) }
    val bg_target = when {
        selected -> colors.bg_selected
        pressed -> pressed_color
        else -> card_color
    }
    val bg_spec: AnimationSpec<Color> = tween(
        when {
            reduce_motion -> AsterDuration.instant
            pressed -> AsterDuration.tap_down
            else -> AsterDuration.tap_up
        },
    )
    val bg = animateColorAsState(bg_target, bg_spec, label = "conversation_row_bg")
    val time_color = if (unread) colors.text_secondary else colors.text_tertiary
    val dot_color = colors.unread_accent
    val snippet_color = when {
        status == row_status.failed -> colors.danger
        unread -> colors.text_secondary
        else -> colors.text_tertiary
    }
    val check_progress = animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (reduce_motion) tween(AsterDuration.instant) else tween(150, easing = AsterEasing.emphasized_enter),
        label = "conversation_row_check",
    )
    val unread_state = remember(unread_count, resources) {
        if (unread_count > 0) resources.getQuantityString(R.plurals.inbox_unread_state, unread_count, unread_count) else null
    }
    val show_check = select_mode || selected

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
            Box(modifier = avatar_modifier) {
                ContactAvatar(
                    title = title,
                    key = avatar_key,
                    size = inbox_avatar_size,
                    photo_uri = photo_uri,
                    is_group = is_group,
                    member_names = member_names,
                    ring_color = bg_target,
                    on_click = if (select_mode) null else on_avatar_click,
                    on_long_click = on_long_click,
                    on_long_click_label = on_long_click_label,
                    content_description = avatar_description,
                    initial_weight = FontWeight.SemiBold,
                    initial_scale = avatar_initial_ratio,
                )
            }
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
                Text(
                    text = title,
                    color = colors.text_primary,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (muted) {
                    Icon(
                        imageVector = TablerIcons.BellOff,
                        contentDescription = null,
                        tint = colors.text_muted,
                        modifier = Modifier
                            .padding(start = snippet_trailing_gap, end = mute_time_gap)
                            .size(trailing_glyph_size),
                    )
                }
                Text(
                    text = time_label,
                    color = time_color,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    modifier = Modifier.padding(start = if (muted) 0.dp else snippet_trailing_gap),
                )
            }
            Spacer(Modifier.height(inbox_line_gap))
            Row(verticalAlignment = Alignment.Top) {
                val status_icon = status_glyph(status)
                if (status_icon != null) {
                    Box(modifier = Modifier.height(snippet_line_height), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = status_icon,
                            contentDescription = null,
                            tint = if (status == row_status.failed) colors.danger else colors.text_muted,
                            modifier = Modifier.size(status_glyph_size),
                        )
                    }
                    Spacer(Modifier.width(status_glyph_gap))
                }
                val prefix_color = if (snippet_prefix_alert) colors.danger else colors.text_secondary
                val styled = remember(snippet, snippet_prefix, prefix_color) {
                    buildAnnotatedString {
                        if (!snippet_prefix.isNullOrEmpty()) {
                            withStyle(SpanStyle(color = prefix_color, fontWeight = FontWeight.Medium)) {
                                append(snippet_prefix)
                            }
                            append(" ")
                        }
                        append(snippet)
                    }
                }
                Text(
                    text = styled,
                    color = snippet_color,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = if (unread) FontWeight.Medium else FontWeight.Normal,
                    maxLines = snippet_max_lines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (unread_count > 0) {
                    Box(
                        modifier = Modifier
                            .padding(start = snippet_trailing_gap)
                            .height(snippet_line_height),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = inbox_badge_min, minHeight = inbox_badge_min)
                                .background(colors.unread_accent, CircleShape)
                                .padding(horizontal = badge_text_padding),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = unread_badge_label(unread_count),
                                color = colors.on_unread_accent,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                } else if (unread) {
                    Box(
                        modifier = Modifier
                            .padding(start = snippet_trailing_gap)
                            .height(snippet_line_height),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(inbox_unread_dot)
                                .background(dot_color, CircleShape),
                        )
                    }
                } else if (pinned) {
                    Box(
                        modifier = Modifier
                            .padding(start = snippet_trailing_gap)
                            .height(snippet_line_height),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = pin_icon_filled,
                            contentDescription = null,
                            tint = colors.text_tertiary,
                            modifier = Modifier.size(pin_glyph_size),
                        )
                    }
                }
            }
        }
    }
}

private fun status_glyph(status: row_status): ImageVector? = when (status) {
    row_status.none, row_status.draft, row_status.sent, row_status.delivered -> null
    row_status.sending -> TablerIcons.Clock
    row_status.failed -> TablerIcons.AlertCircle
}
