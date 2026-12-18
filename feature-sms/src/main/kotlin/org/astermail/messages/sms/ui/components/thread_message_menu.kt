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

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Plus
import kotlin.math.roundToInt
import org.astermail.android.design.AsterDuration
import org.astermail.android.design.AsterEasing
import org.astermail.android.design.AsterScale
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_elevation
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.aster_shadow
import org.astermail.android.design.local_aster_colors
import org.astermail.android.design.accent_container
import org.astermail.android.design.bg_elevated
import org.astermail.android.design.hairline

data class thread_menu_action(
    val label: String,
    val icon: ImageVector,
    val destructive: Boolean = false,
    val on_click: () -> Unit,
)

@Stable
class thread_menu_state {
    var key by mutableStateOf<String?>(null)
        private set
    var bounds by mutableStateOf(Rect.Zero)
        private set
    var outgoing by mutableStateOf(false)
        private set
    var closing by mutableStateOf(false)
        private set
    val progress = Animatable(0f)

    fun open(key: String, bounds: Rect, outgoing: Boolean) {
        this.bounds = bounds
        this.outgoing = outgoing
        this.closing = false
        this.key = key
    }

    fun track(key: String, bounds: Rect) {
        if (this.key == key && !closing) this.bounds = bounds
    }

    fun close() {
        if (key != null) closing = true
    }

    fun dismiss_now() {
        clear()
    }

    internal fun clear() {
        key = null
        closing = false
    }
}

@Composable
fun remember_thread_menu_state(): thread_menu_state = remember { thread_menu_state() }

fun Modifier.thread_menu_capture(state: thread_menu_state, key: String, layer: GraphicsLayer): Modifier =
    drawWithContent {
        if (state.key == key) {
            layer.record { this@drawWithContent.drawContent() }
        } else {
            drawContent()
        }
    }

val thread_menu_reactions: List<String> = listOf("❤️", "😂", "😮", "😢", "😡", "👍")

private val menu_side_padding = 12.dp
private val menu_gap = 8.dp
private val menu_edge_padding = 8.dp
private val menu_list_width = 250.dp
private val menu_item_height = 46.dp
private val menu_list_shape = SquircleShape(16.dp)
private val bar_item_size = 42.dp
private val bar_padding = 5.dp
private const val lift_scale = 0.02f
private const val scrim_alpha_light = 0.16f
private const val scrim_alpha_dark = 0.34f
private const val open_ms = AsterDuration.short_4
private const val close_ms = 150

@Composable
fun thread_message_menu(
    state: thread_menu_state,
    layer: GraphicsLayer,
    mine: Set<String>,
    actions: List<thread_menu_action>,
    reactions_enabled: Boolean,
    on_react: (String) -> Unit,
    react_label: (String) -> String,
    more_label: String,
    dismiss_label: String,
    backspace_label: String,
) {
    val key = state.key ?: return
    val colors = local_aster_colors.current
    val reduce_motion = aster_reduce_motion()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val insets = WindowInsets.safeDrawing
    val top_inset = insets.getTop(density)
    val bottom_inset = insets.getBottom(density)
    var origin by remember { mutableStateOf(Offset.Zero) }
    var picker_open by remember(key) { mutableStateOf(false) }
    val shift = remember(key) { FloatArray(1) }
    val outgoing = state.outgoing
    val bounds = state.bounds
    val scrim_alpha = if (colors.is_dark) scrim_alpha_dark else scrim_alpha_light

    LaunchedEffect(key) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (reduce_motion) {
            state.progress.snapTo(1f)
        } else {
            state.progress.snapTo(0f)
            state.progress.animateTo(1f, tween(open_ms, easing = AsterEasing.menu_enter))
        }
    }
    LaunchedEffect(key, state.closing) {
        if (!state.closing) return@LaunchedEffect
        if (reduce_motion) {
            state.progress.snapTo(0f)
        } else {
            state.progress.animateTo(0f, tween(close_ms, easing = AsterEasing.menu_exit))
        }
        state.clear()
    }
    BackHandler(enabled = !state.closing) {
        if (picker_open) picker_open = false else state.close()
    }

    fun pick(emoji: String) {
        if (state.closing) return
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        on_react(emoji)
        state.close()
    }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind { drawRect(Color.Black, alpha = scrim_alpha * state.progress.value.coerceIn(0f, 1f)) }
                .pointerInput(Unit) { detectTapGestures { state.close() } }
                .semantics {
                    contentDescription = dismiss_label
                    onClick {
                        state.close()
                        true
                    }
                },
        )
        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                Box(
                    Modifier.graphicsLayer {
                        val p = state.progress.value.coerceIn(0f, 1f)
                        alpha = if (reactions_enabled) p else 0f
                        val scale = AsterScale.menu_enter_from + (1f - AsterScale.menu_enter_from) * p
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(if (outgoing) 1f else 0f, 1f)
                    },
                ) {
                    if (reactions_enabled) {
                        Row(
                            modifier = Modifier
                                .aster_shadow(aster_elevation.overlay, CircleShape)
                                .clip(CircleShape)
                                .background(colors.bg_elevated)
                                .padding(bar_padding),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            thread_menu_reactions.forEach { emoji ->
                                menu_bar_item(
                                    chosen = emoji in mine,
                                    label = react_label(emoji),
                                    on_click = { pick(emoji) },
                                ) {
                                    Text(text = emoji, fontSize = 26.sp, lineHeight = 30.sp)
                                }
                            }
                            menu_bar_item(
                                chosen = picker_open,
                                label = more_label,
                                on_click = { picker_open = !picker_open },
                            ) {
                                Icon(TablerIcons.Plus, contentDescription = null, tint = colors.text_secondary, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
                Box(
                    Modifier
                        .graphicsLayer {
                            val p = state.progress.value
                            translationY = shift[0] * (1f - p.coerceIn(0f, 1f))
                            val scale = 1f + lift_scale * p
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(if (outgoing) 1f else 0f, 0.5f)
                        }
                        .drawBehind { drawLayer(layer) },
                )
                Box(
                    Modifier.graphicsLayer {
                        val p = state.progress.value.coerceIn(0f, 1f)
                        alpha = p
                        val scale = AsterScale.menu_enter_from + (1f - AsterScale.menu_enter_from) * p
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(if (outgoing) 1f else 0f, 0f)
                    },
                ) {
                    if (picker_open) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aster_shadow(aster_elevation.overlay, menu_list_shape)
                                .clip(menu_list_shape)
                                .background(colors.bg_elevated),
                        ) {
                            thread_emoji_panel(
                                on_pick = { pick(it) },
                                on_backspace = {},
                                backspace_label = backspace_label,
                            )
                        }
                    } else {
                        menu_action_list(actions)
                    }
                }
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val side = menu_side_padding.roundToPx()
            val gap = menu_gap.roundToPx()
            val edge = menu_edge_padding.roundToPx()
            val loose = Constraints(maxWidth = (width - side * 2).coerceAtLeast(0), maxHeight = height)
            val bar = measurables[0].measure(loose)
            val bubble_width = bounds.width.roundToInt().coerceIn(0, width)
            val bubble_height = menu_bubble_height(bounds.height, height)
            val bubble = measurables[1].measure(Constraints.fixed(bubble_width, bubble_height))
            val list_constraints = if (picker_open) {
                Constraints(
                    minWidth = loose.maxWidth,
                    maxWidth = loose.maxWidth,
                    maxHeight = height / 2,
                )
            } else {
                loose.copy(maxWidth = minOf(loose.maxWidth, menu_list_width.roundToPx()))
            }
            val list = measurables[2].measure(list_constraints)
            layout(width, height) {
                val desired = (bounds.top - origin.y).roundToInt()
                val bar_space = if (reactions_enabled) bar.height + gap else 0
                val min_top = top_inset + edge + bar_space
                val max_top = height - bottom_inset - edge - list.height - gap - bubble_height
                val top = if (max_top >= min_top) desired.coerceIn(min_top, max_top) else min_top
                shift[0] = (desired - top).toFloat()
                val left = (bounds.left - origin.x).roundToInt()
                fun aligned_x(item_width: Int): Int {
                    val x = if (outgoing) left + bubble_width - item_width else left
                    return x.coerceIn(side, (width - side - item_width).coerceAtLeast(side))
                }
                bubble.place(left, top)
                bar.place(aligned_x(bar.width), top - gap - bar.height)
                val list_y = minOf(top + bubble_height + gap, height - bottom_inset - edge - list.height)
                list.place(if (picker_open) side else aligned_x(list.width), list_y)
            }
        }
    }
}

@Composable
private fun menu_bar_item(
    chosen: Boolean,
    label: String,
    on_click: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = local_aster_colors.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(bar_item_size)
            .clip(CircleShape)
            .then(if (chosen) Modifier.background(colors.accent_container) else Modifier)
            .clickable(interactionSource = interaction, indication = ripple(bounded = true), role = Role.Button, onClick = on_click)
            .semantics {
                contentDescription = label
                selected = chosen
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun menu_action_list(actions: List<thread_menu_action>) {
    val colors = local_aster_colors.current
    Column(
        modifier = Modifier
            .width(menu_list_width)
            .aster_shadow(aster_elevation.overlay, menu_list_shape)
            .clip(menu_list_shape)
            .background(colors.bg_elevated),
    ) {
        actions.forEachIndexed { index, action ->
            if (index > 0) {
                Spacer(
                    Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(colors.hairline),
                )
            }
            val tint = if (action.destructive) colors.danger else colors.text_primary
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(menu_item_height)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true),
                        role = Role.Button,
                        onClick = action.on_click,
                    )
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = action.label,
                    color = tint,
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Icon(action.icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
        }
    }
}

internal fun menu_bubble_height(bubble_height: Float, available: Int): Int {
    if (bubble_height.isNaN()) return 0
    return bubble_height.coerceIn(0f, available.coerceAtLeast(0).toFloat()).roundToInt()
}
