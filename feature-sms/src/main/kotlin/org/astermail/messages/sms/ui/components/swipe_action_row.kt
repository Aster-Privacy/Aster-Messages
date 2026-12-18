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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.launch
import org.astermail.android.design.AsterEasing
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.aster_reduce_motion

private const val swipe_dominance_ratio = 1.5f
private const val swipe_commit_fraction = 0.38f
private const val swipe_fling_min_fraction = 0.08f
private val swipe_fling_velocity = 900.dp
private const val swipe_exit_ms = 150
private const val swipe_return_ms = 180
private const val swipe_icon_min_scale = 0.7f
private const val swipe_icon_min_alpha = 0.4f
private const val swipe_label_armed_scale = 1.08f

@Composable
fun swipe_action_row(
    start_label: String,
    end_label: String,
    start_icon: ImageVector,
    end_icon: ImageVector,
    start_color: Color,
    end_color: Color,
    start_content_color: Color = Color.White,
    end_content_color: Color = Color.White,
    on_swipe_start: () -> Unit,
    on_swipe_end: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    background_shape: Shape? = null,
    background_padding: PaddingValues = PaddingValues(0.dp),
    list_scrolling: () -> Boolean = { false },
    reset_token: Int = 0,
    start_enabled: Boolean = true,
    end_enabled: Boolean = true,
    start_removes: Boolean = true,
    end_removes: Boolean = true,
    content: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val reduce_motion = aster_reduce_motion()
    val scope = rememberCoroutineScope()
    var is_dismissed by remember { mutableStateOf(false) }
    val offset_x = remember { Animatable(0f) }
    val exit_spec: AnimationSpec<Float> = if (reduce_motion) snap() else tween(swipe_exit_ms, easing = AsterEasing.emphasized_exit)
    val return_spec: AnimationSpec<Float> = if (reduce_motion) snap() else tween(swipe_return_ms, easing = AsterEasing.emphasized_enter)
    val row_width = remember { mutableIntStateOf(0) }
    val direction by remember { derivedStateOf { sign(offset_x.value) } }
    val current_on_swipe_start by rememberUpdatedState(on_swipe_start)
    val current_on_swipe_end by rememberUpdatedState(on_swipe_end)
    val current_list_scrolling by rememberUpdatedState(list_scrolling)
    val current_start_removes by rememberUpdatedState(start_removes)
    val current_end_removes by rememberUpdatedState(end_removes)
    val current_exit_spec by rememberUpdatedState(exit_spec)
    val current_return_spec by rememberUpdatedState(return_spec)

    LaunchedEffect(reset_token) {
        if (reset_token == 0) return@LaunchedEffect
        if (!is_dismissed && offset_x.value == 0f) return@LaunchedEffect
        is_dismissed = false
        offset_x.animateTo(0f, return_spec)
    }

    LaunchedEffect(enabled) {
        if (!enabled && !is_dismissed && offset_x.value != 0f) offset_x.snapTo(0f)
    }

    Box(
        modifier = modifier
            .onSizeChanged { row_width.intValue = it.width }
            .pointerInput(enabled, start_enabled, end_enabled) {
                if (!enabled || (!start_enabled && !end_enabled)) return@pointerInput
                val slop = viewConfiguration.touchSlop
                val fling_velocity = swipe_fling_velocity.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (is_dismissed || current_list_scrolling()) return@awaitEachGesture
                    val limit = size.width.toFloat()
                    if (limit <= 0f) return@awaitEachGesture
                    val min_offset = if (end_enabled) -limit else 0f
                    val max_offset = if (start_enabled) limit else 0f
                    val commit_distance = limit * swipe_commit_fraction
                    val base = offset_x.value
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var dx = 0f
                    var dy = 0f
                    var claimed = base != 0f
                    var armed = abs(base) >= commit_distance
                    var target = base
                    if (claimed) {
                        down.consume()
                        scope.launch { offset_x.stop() }
                    }
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        tracker.addPosition(change.uptimeMillis, change.position)
                        if (!change.pressed) {
                            if (claimed) change.consume()
                            break
                        }
                        if (!claimed && change.isConsumed) return@awaitEachGesture
                        val delta = change.positionChange()
                        dx += delta.x
                        dy += delta.y
                        if (!claimed) {
                            if (current_list_scrolling()) return@awaitEachGesture
                            val ax = abs(dx)
                            val ay = abs(dy)
                            if (ay > slop && ax <= ay * swipe_dominance_ratio) return@awaitEachGesture
                            if (ax <= slop || ax <= ay * swipe_dominance_ratio) continue
                            if ((dx > 0f && !start_enabled) || (dx < 0f && !end_enabled)) return@awaitEachGesture
                            claimed = true
                        }
                        change.consume()
                        val next = (base + dx).coerceIn(min_offset, max_offset)
                        if (next != target) {
                            target = next
                            scope.launch { offset_x.snapTo(next) }
                        }
                        val past = abs(next) >= commit_distance
                        if (past != armed) {
                            armed = past
                            haptics.performHapticFeedback(
                                if (past) HapticFeedbackType.GestureThresholdActivate else HapticFeedbackType.SegmentTick,
                            )
                        }
                    }
                    if (!claimed) return@awaitEachGesture
                    val travelled = target
                    val velocity = tracker.calculateVelocity().x
                    val with_motion = velocity != 0f && sign(velocity) == sign(travelled)
                    val against_fling = !with_motion && abs(velocity) >= fling_velocity
                    val flung = with_motion && abs(velocity) >= fling_velocity && abs(travelled) >= limit * swipe_fling_min_fraction
                    val commit = travelled != 0f && !against_fling && (abs(travelled) >= commit_distance || flung)
                    if (!commit) {
                        scope.launch { offset_x.animateTo(0f, current_return_spec) }
                        return@awaitEachGesture
                    }
                    val toward_start = travelled > 0f
                    if (!armed) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    val removes = if (toward_start) current_start_removes else current_end_removes
                    val action = if (toward_start) current_on_swipe_start else current_on_swipe_end
                    if (removes) {
                        is_dismissed = true
                        scope.launch {
                            offset_x.animateTo(sign(travelled) * limit, current_exit_spec)
                            action()
                        }
                    } else {
                        action()
                        scope.launch { offset_x.animateTo(0f, current_return_spec) }
                    }
                }
            },
    ) {
        if (direction != 0f) {
            val towards_start = direction > 0f
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(background_padding)
                    .let { if (background_shape != null) it.clip(background_shape) else it }
                    .background(if (towards_start) start_color else end_color)
                    .padding(horizontal = AsterSpacing.xl),
                contentAlignment = if (towards_start) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.graphicsLayer {
                        val commit = row_width.intValue * swipe_commit_fraction
                        val progress = if (commit > 0f) (abs(offset_x.value) / commit).coerceIn(0f, 1f) else 1f
                        val icon_scale = if (progress >= 1f) {
                            swipe_label_armed_scale
                        } else {
                            swipe_icon_min_scale + (1f - swipe_icon_min_scale) * progress
                        }
                        scaleX = icon_scale
                        scaleY = icon_scale
                        alpha = swipe_icon_min_alpha + (1f - swipe_icon_min_alpha) * progress
                        transformOrigin = TransformOrigin(if (towards_start) 0f else 1f, 0.5f)
                    },
                ) {
                    Icon(
                        imageVector = if (towards_start) start_icon else end_icon,
                        contentDescription = if (towards_start) start_label else end_label,
                        tint = if (towards_start) start_content_color else end_content_color,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(AsterSpacing.sm))
                    Text(
                        text = if (towards_start) start_label else end_label,
                        color = if (towards_start) start_content_color else end_content_color,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
        Box(modifier = Modifier.absoluteOffset { IntOffset(offset_x.value.roundToInt(), 0) }) {
            content()
        }
    }
}
