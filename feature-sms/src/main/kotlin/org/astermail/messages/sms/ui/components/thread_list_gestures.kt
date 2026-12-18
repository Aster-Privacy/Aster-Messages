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
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.astermail.android.design.AsterSpring

private val reveal_edge_zone = 72.dp
private val reveal_max_speed = 18.dp
private const val reveal_overshoot_resistance = 0.25f
private val reply_edge_guard = 24.dp
private val reply_trigger = 64.dp
private val reply_resistance = 160.dp

fun thread_drag_selection(
    base: Set<String>,
    ordered: List<String>,
    anchor: String,
    current: String,
    adding: Boolean,
): Set<String> {
    val from = ordered.indexOf(anchor)
    val to = ordered.indexOf(current)
    if (from < 0 || to < 0) return base
    val range = ordered.subList(minOf(from, to), maxOf(from, to) + 1)
    return if (adding) base + range else base - range.toSet()
}

class thread_drag_select_session {
    var anchor: String? = null
    var last: String? = null
    var base: Set<String>? = null
    var adding: Boolean = true

    fun start(key: String) {
        anchor = key
        last = key
        base = null
        adding = true
    }

    fun move(key: String, selected: Set<String>, ordered: List<String>): Set<String>? {
        val origin = anchor ?: return null
        if (key == last) return null
        last = key
        val start = base ?: selected.also {
            base = it
            adding = origin in it
        }
        return thread_drag_selection(start, ordered, origin, key, adding)
    }

    fun end() {
        anchor = null
        last = null
        base = null
    }
}

@Composable
fun Modifier.thread_list_gestures(
    reveal: Animatable<Float, AnimationVector1D>,
    reveal_max_px: Float,
    rtl: Boolean,
    reduce_motion: Boolean,
    reveal_enabled: Boolean,
    key_at: (Float) -> String?,
    can_drag_select: (String) -> Boolean,
    on_select_start: (String) -> Unit,
    on_select_move: (String) -> Unit,
    on_select_end: () -> Unit,
    scroll_by: suspend (Float) -> Unit,
    reply_offset: Animatable<Float, AnimationVector1D>? = null,
    reply_enabled: Boolean = false,
    on_reply_start: (String) -> Unit = {},
    on_reply_armed: () -> Unit = {},
    on_reply: (String) -> Unit = {},
): Modifier {
    val density = LocalDensity.current
    val edge_px = with(density) { reveal_edge_zone.toPx() }
    val speed_px = with(density) { reveal_max_speed.toPx() }
    val reply_guard_px = with(density) { reply_edge_guard.toPx() }
    val reply_trigger_px = with(density) { reply_trigger.toPx() }
    val reply_resistance_px = with(density) { reply_resistance.toPx() }
    val current_reply_enabled by rememberUpdatedState(reply_enabled)
    val current_reply_start by rememberUpdatedState(on_reply_start)
    val current_reply_armed by rememberUpdatedState(on_reply_armed)
    val current_reply by rememberUpdatedState(on_reply)
    val reply_settle = remember(reduce_motion) { if (reduce_motion) null else thread_motion.size<Float>() }
    val current_key_at by rememberUpdatedState(key_at)
    val current_can_select by rememberUpdatedState(can_drag_select)
    val current_start by rememberUpdatedState(on_select_start)
    val current_move by rememberUpdatedState(on_select_move)
    val current_end by rememberUpdatedState(on_select_end)
    val current_scroll by rememberUpdatedState(scroll_by)
    val current_reveal_enabled by rememberUpdatedState(reveal_enabled)
    val settle = remember(reduce_motion) { if (reduce_motion) null else AsterSpring.spatial_default<Float>() }
    return this.pointerInput(reveal_max_px, rtl, edge_px, speed_px, reply_offset) {
        coroutineScope {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val pointer: PointerId = down.id
                val slop = viewConfiguration.touchSlop
                var total = Offset.Zero
                val pending = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    var result = 0
                    while (result == 0) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointer }
                        if (change == null || !change.pressed || change.isConsumed) {
                            result = 3
                        } else {
                            total += change.positionChange()
                            if (total.getDistance() > slop) {
                                val leading = if (rtl) total.x > 0f else total.x < 0f
                                val horizontal = abs(total.x) > abs(total.y) * 1.5f
                                val clear_of_edges = down.position.x > reply_guard_px && down.position.x < size.width - reply_guard_px
                                result = when {
                                    horizontal && leading && current_reveal_enabled -> 1
                                    horizontal && !leading && clear_of_edges && reply_offset != null && current_reply_enabled -> 4
                                    else -> 3
                                }
                            }
                        }
                    }
                    result
                }
                when (pending ?: 2) {
                    1 -> {
                        var raw = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointer } ?: break
                            if (!change.pressed) break
                            val dx = change.positionChange().x
                            raw += if (rtl) dx else -dx
                            change.consume()
                            val clamped = raw.coerceAtLeast(0f)
                            val shown = if (clamped > reveal_max_px) {
                                reveal_max_px + (clamped - reveal_max_px) * reveal_overshoot_resistance
                            } else {
                                clamped
                            }
                            launch { reveal.snapTo(shown) }
                        }
                        launch {
                            if (settle == null) reveal.snapTo(0f) else reveal.animateTo(0f, settle)
                        }
                    }
                    2 -> {
                        val anchor = current_key_at(down.position.y)
                        var engaged = false
                        if (anchor != null) {
                            var moved = Offset.Zero
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == pointer } ?: break
                                if (!change.pressed) break
                                moved += change.positionChangeIgnoreConsumed()
                                if (moved.getDistance() > slop) {
                                    engaged = current_can_select(anchor)
                                    if (engaged) change.consume()
                                    break
                                }
                            }
                        }
                        if (anchor != null && engaged) {
                            current_start(anchor)
                            var y = down.position.y
                            var velocity = 0f
                            val ticker: Job = launch {
                                while (isActive) {
                                    withFrameNanos { }
                                    if (velocity != 0f) {
                                        current_scroll(velocity)
                                        current_key_at(y)?.let { current_move(it) }
                                    }
                                }
                            }
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == pointer } ?: break
                                change.consume()
                                if (!change.pressed) break
                                y = change.position.y
                                val height = size.height.toFloat()
                                velocity = when {
                                    y < edge_px -> speed_px * ((edge_px - y) / edge_px).coerceIn(0f, 1f)
                                    y > height - edge_px -> -speed_px * ((y - (height - edge_px)) / edge_px).coerceIn(0f, 1f)
                                    else -> 0f
                                }
                                current_key_at(y)?.let { current_move(it) }
                            }
                            ticker.cancel()
                            current_end()
                        }
                    }
                    4 -> {
                        val target = current_key_at(down.position.y)
                        val offset = reply_offset
                        if (target != null && offset != null) {
                            current_reply_start(target)
                            var raw = 0f
                            var armed = false
                            var released = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == pointer } ?: break
                                if (!change.pressed) {
                                    released = true
                                    break
                                }
                                val dx = change.positionChange().x
                                raw += if (rtl) -dx else dx
                                change.consume()
                                val clamped = raw.coerceAtLeast(0f)
                                val shown = clamped * reply_resistance_px / (reply_resistance_px + clamped)
                                val now_armed = shown >= reply_trigger_px
                                if (now_armed && !armed) current_reply_armed()
                                armed = now_armed
                                launch { offset.snapTo(shown) }
                            }
                            if (released && armed) current_reply(target)
                            launch {
                                if (reply_settle == null) offset.snapTo(0f) else offset.animateTo(0f, reply_settle)
                            }
                        }
                    }
                }
            }
        }
    }
}
