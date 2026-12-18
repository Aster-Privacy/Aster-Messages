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

import android.content.Context
import androidx.annotation.StringRes
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.collectAsState
import compose.icons.TablerIcons
import compose.icons.tablericons.X
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.astermail.android.design.R
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.acrylic
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.lighten
import org.astermail.android.design.local_aster_colors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class top_toast(
    val message: String,
    val action_label: String? = null,
    val on_action: (() -> Unit)? = null,
    val on_close: (() -> Unit)? = null,
    val duration_ms: Long? = top_toast_defaults.short_ms,
    val key: Long = top_toast_defaults.next_key(),
)

object top_toast_defaults {
    const val short_ms = 2_600L
    const val long_ms = 4_000L
    const val undo_ms = 4_500L
    val bar_clearance: Dp = 56.dp
    private val keys = AtomicLong(0L)

    fun next_key(): Long = keys.incrementAndGet()
}

class top_toast_queue {
    private val _state = MutableStateFlow<top_toast?>(null)
    val state: StateFlow<top_toast?> = _state.asStateFlow()

    fun show(toast: top_toast) {
        _state.value = toast
    }

    fun dismiss(key: Long) {
        _state.update { current -> if (current?.key == key) null else current }
    }

    fun clear() {
        _state.value = null
    }
}

object app_toast {
    val queue = top_toast_queue()
    private val hosts = AtomicInteger(0)
    private val main by lazy { Handler(Looper.getMainLooper()) }

    val has_host: Boolean get() = hosts.get() > 0

    fun show(context: Context, message: String, long: Boolean = false) {
        if (message.isBlank()) return
        if (has_host) {
            queue.show(top_toast(message = message, duration_ms = if (long) top_toast_defaults.long_ms else top_toast_defaults.short_ms))
            return
        }
        val app = context.applicationContext
        val length = if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Toast.makeText(app, message, length).show()
        } else {
            main.post { Toast.makeText(app, message, length).show() }
        }
    }

    fun show(context: Context, @StringRes message: Int, long: Boolean = false) {
        show(context, context.getString(message), long)
    }

    fun show(toast: top_toast) {
        queue.show(toast)
    }

    fun dismiss(key: Long) {
        queue.dismiss(key)
    }

    internal fun attach() {
        hosts.incrementAndGet()
    }

    internal fun detach() {
        hosts.decrementAndGet()
    }
}

@Composable
fun app_toast_host(modifier: Modifier = Modifier) {
    DisposableEffect(Unit) {
        app_toast.attach()
        onDispose { app_toast.detach() }
    }
    val current by app_toast.queue.state.collectAsState()
    top_toast_host(
        toast = current,
        on_dismiss = { key -> app_toast.dismiss(key) },
        modifier = modifier,
    )
}

private val toast_shape = SquircleShape(26.dp)
private val toast_control_shape = SquircleShape(999.dp)
private val toast_control_size = 32.dp
private val toast_max_width = 448.dp
private val toast_shadow = 18.dp
private val toast_dismiss_distance = 44.dp
private val toast_dismiss_velocity = 420.dp
private const val toast_pull_resistance = 0.32f
private const val toast_exit_ms = 180
private const val toast_fade_ms = 140

@Composable
fun top_toast_host(
    toast: top_toast?,
    on_dismiss: (Long) -> Unit,
    modifier: Modifier = Modifier,
    bar_clearance: Dp = top_toast_defaults.bar_clearance,
) {
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(toast?.key) { dragging = false }
    LaunchedEffect(toast?.key, dragging) {
        val shown = toast ?: return@LaunchedEffect
        val duration = shown.duration_ms ?: return@LaunchedEffect
        if (dragging) return@LaunchedEffect
        delay(duration)
        on_dismiss(shown.key)
    }
    var last by remember { mutableStateOf<top_toast?>(null) }
    if (toast != null) last = toast
    val reduce_motion = aster_reduce_motion()
    val scope = rememberCoroutineScope()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(top = bar_clearance),
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedVisibility(
            visible = toast != null,
            enter = if (reduce_motion) {
                fadeIn(tween(toast_fade_ms))
            } else {
                slideInVertically(
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMediumLow,
                        visibilityThreshold = IntOffset(1, 1),
                    ),
                    initialOffsetY = { -it },
                ) + fadeIn(tween(toast_fade_ms)) + scaleIn(
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                    initialScale = 0.92f,
                    transformOrigin = TransformOrigin(0.5f, 0f),
                )
            },
            exit = if (reduce_motion) {
                fadeOut(tween(toast_fade_ms))
            } else {
                slideOutVertically(tween(toast_exit_ms)) { -it } +
                    fadeOut(tween(toast_fade_ms)) +
                    scaleOut(tween(toast_exit_ms), targetScale = 0.94f, transformOrigin = TransformOrigin(0.5f, 0f))
            },
        ) {
            val shown = last ?: return@AnimatedVisibility
            val offset = remember(shown.key) { Animatable(0f) }
            var height by remember(shown.key) { mutableFloatStateOf(0f) }
            val close = {
                shown.on_close?.invoke()
                on_dismiss(shown.key)
            }
            top_toast_surface(
                toast = shown,
                on_action = {
                    shown.on_action?.invoke()
                    on_dismiss(shown.key)
                },
                on_close = close,
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .onSizeChanged { height = it.height.toFloat() }
                    .graphicsLayer {
                        val raw = offset.value
                        translationY = if (raw > 0f) raw * toast_pull_resistance else raw
                        alpha = if (raw < 0f) (1f + raw / (height.coerceAtLeast(1f) * 1.6f)).coerceIn(0.15f, 1f) else 1f
                    }
                    .pointerInput(shown.key) {
                        val tracker = VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = {
                                tracker.resetTracking()
                                dragging = true
                            },
                            onDragCancel = {
                                dragging = false
                                scope.launch { offset.animateTo(0f, spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow)) }
                            },
                            onDragEnd = {
                                dragging = false
                                val velocity = tracker.calculateVelocity().y
                                val far_enough = offset.value < -toast_dismiss_distance.toPx()
                                val fast_enough = velocity < -toast_dismiss_velocity.toPx()
                                if (top_toast_swipe_dismisses(far_enough, fast_enough)) {
                                    scope.launch {
                                        offset.animateTo(-(height + 120f), tween(150))
                                        close()
                                    }
                                } else {
                                    scope.launch { offset.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)) }
                                }
                            },
                        ) { change, drag ->
                            tracker.addPosition(change.uptimeMillis, change.position)
                            change.consume()
                            scope.launch { offset.snapTo(offset.value + drag) }
                        }
                    },
            )
        }
    }
}

fun top_toast_swipe_dismisses(far_enough: Boolean, fast_enough: Boolean): Boolean = far_enough || fast_enough

@Composable
fun top_toast_surface(
    toast: top_toast,
    on_action: () -> Unit,
    on_close: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = local_aster_colors.current
    val fill = if (colors.is_dark) colors.bg_card.lighten(0.14f) else colors.bg_card
    val control_fill = if (colors.is_dark) colors.bg_card.lighten(0.28f) else colors.bg_hover
    val action = toast.action_label?.takeIf { toast.on_action != null }
    Row(
        modifier = modifier
            .widthIn(max = toast_max_width)
            .shadow(toast_shadow, toast_shape, clip = false)
            .acrylic(colors, toast_shape, fill)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = toast.message,
            color = colors.text_primary,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            maxLines = if (action == null) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (action != null) {
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .height(toast_control_size)
                    .clip(toast_control_shape)
                    .background(colors.accent_blue)
                    .clickable(role = Role.Button, onClick = on_action)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = action,
                    color = colors.on_accent,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(toast_control_size)
                .clip(toast_control_shape)
                .background(control_fill)
                .clickable(role = Role.Button, onClick = on_close),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = TablerIcons.X,
                contentDescription = stringResource(R.string.design_toast_dismiss),
                tint = colors.text_secondary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
