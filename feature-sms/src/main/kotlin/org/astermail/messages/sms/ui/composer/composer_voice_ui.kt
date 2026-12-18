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

package org.astermail.messages.sms.ui.composer

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.ChevronLeft
import compose.icons.tablericons.ChevronRight
import compose.icons.tablericons.ChevronUp
import compose.icons.tablericons.Lock
import compose.icons.tablericons.PlayerPause
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.Trash
import kotlin.math.max
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.remember_press_scale
import org.astermail.android.design.local_aster_colors
import org.astermail.messages.sms.R
import org.astermail.messages.sms.ui.components.format_clock
import org.astermail.messages.sms.ui.components.thread_font_family

private val strip_height = 40.dp
private val live_bar_width = 2.5.dp
private val live_bar_gap = 2.dp
private val live_bar_min = 2.dp
private const val live_idle_level = 0.08f
private const val dot_pulse_ms = 900
private const val slide_hint_shift = 0.6f

private val clock_style = TextStyle(
    fontFamily = thread_font_family,
    fontWeight = FontWeight.Medium,
    fontSize = 15.sp,
    lineHeight = 20.sp,
    fontFeatureSettings = "tnum",
)

@Composable
fun composer_recording_strip(
    voice: composer_voice_state,
    text_color: Color,
    muted_color: Color,
    modifier: Modifier = Modifier,
) {
    val colors = local_aster_colors.current
    val reduce_motion = aster_reduce_motion()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val seconds by remember(voice) { derivedStateOf { voice.elapsed_ms / 1000L } }
    val clock = format_clock(seconds * 1000L)
    val description = stringResource(R.string.composer_voice_recording, clock)
    val pulse = if (reduce_motion) {
        null
    } else {
        rememberInfiniteTransition(label = "voice_dot").animateFloat(
            initialValue = 1f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(tween(dot_pulse_ms, easing = LinearEasing), RepeatMode.Reverse),
            label = "voice_dot_alpha",
        )
    }
    val holding = voice.phase == composer_voice_phase.holding
    val density = LocalDensity.current
    val shift_px = with(density) { 56.dp.toPx() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = strip_height)
            .padding(start = 14.dp, end = 6.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .graphicsLayer { alpha = pulse?.value ?: 1f }
                .clip(CircleShape)
                .background(colors.danger),
        )
        Spacer(Modifier.width(8.dp))
        Text(text = clock, color = text_color, style = clock_style, maxLines = 1)
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (holding) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.graphicsLayer {
                        val t = voice.drag_cancel.coerceIn(0f, 1f)
                        translationX = (if (rtl) 1f else -1f) * t * shift_px * slide_hint_shift
                        alpha = 1f - t * 0.7f
                    },
                ) {
                    Icon(
                        imageVector = if (rtl) TablerIcons.ChevronRight else TablerIcons.ChevronLeft,
                        contentDescription = null,
                        tint = muted_color,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = stringResource(R.string.composer_voice_slide_cancel),
                        color = muted_color,
                        style = clock_style.copy(fontWeight = FontWeight.Normal, fontSize = 14.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                live_waveform(voice = voice, color = text_color, modifier = Modifier.fillMaxWidth().height(28.dp))
            }
        }
    }
}

@Composable
private fun live_waveform(voice: composer_voice_state, color: Color, modifier: Modifier) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier = modifier.drawBehind {
            voice.level_version
            val bar = live_bar_width.toPx()
            val gap = live_bar_gap.toPx()
            val min_px = live_bar_min.toPx()
            val slots = max(1, ((size.width + gap) / (bar + gap)).toInt())
            val count = voice.level_count
            val radius = CornerRadius(bar / 2f, bar / 2f)
            for (slot in 0 until slots) {
                val sample = count - slots + slot
                val level = if (sample >= 0) voice.levels[sample] else live_idle_level
                val height = max(min_px, size.height * max(live_idle_level, level))
                val from_end = (slots - 1 - slot) * (bar + gap)
                val x = if (rtl) from_end else size.width - bar - from_end
                drawRoundRect(
                    color = if (sample >= 0) color else color.copy(alpha = 0.35f),
                    topLeft = Offset(x, (size.height - height) / 2f),
                    size = Size(bar, height),
                    cornerRadius = radius,
                )
            }
        },
    )
}

@Composable
fun composer_preview_strip(
    voice: composer_voice_state,
    accent: Color,
    on_accent: Color,
    text_color: Color,
    muted_color: Color,
    modifier: Modifier = Modifier,
) {
    val playing = voice.preview_playing
    val scrub = remember(voice) { mutableStateOf<Float?>(null) }
    val total = voice.preview_duration_ms
    val shown_ms by remember(voice) {
        derivedStateOf {
            val scrubbing = scrub.value
            when {
                scrubbing != null -> (voice.preview_duration_ms * scrubbing).toLong()
                voice.preview_playing || voice.preview_position_ms > 0L -> voice.preview_position_ms
                else -> voice.preview_duration_ms
            }
        }
    }
    val shown_seconds by remember(voice) { derivedStateOf { (shown_ms + 500L) / 1000L } }
    val total_clock = format_clock(total)
    val clock = format_clock(shown_seconds * 1000L)
    val play_label = stringResource(if (playing) R.string.composer_voice_pause else R.string.composer_voice_play)
    val preview_label = stringResource(R.string.composer_voice_preview, total_clock)
    val interaction = remember { MutableInteractionSource() }
    val press = remember_press_scale(interaction, 0.9f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = strip_height)
            .padding(start = 4.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClickLabel = play_label) {
                    voice.toggle_preview()
                }
                .semantics { contentDescription = play_label },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .graphicsLayer {
                        scaleX = press.value
                        scaleY = press.value
                    }
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (playing) TablerIcons.PlayerPause else TablerIcons.PlayerPlay,
                    contentDescription = null,
                    tint = on_accent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        val levels = voice.preview_levels
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        Box(
            modifier = Modifier
                .weight(1f)
                .height(28.dp)
                .semantics {
                    contentDescription = preview_label
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = if (total > 0L) (voice.preview_position_ms.toFloat() / total).coerceIn(0f, 1f) else 0f,
                        range = 0f..1f,
                    )
                    setProgress { value ->
                        voice.seek_preview(value)
                        true
                    }
                }
                .pointerInput(voice) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val width = size.width.toFloat()
                        if (width <= 0f) return@awaitEachGesture
                        fun fraction(x: Float): Float {
                            val f = (x / width).coerceIn(0f, 1f)
                            return if (rtl) 1f - f else f
                        }
                        val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                            change.consume()
                            scrub.value = fraction(change.position.x)
                        }
                        if (slop == null) {
                            val up = currentEvent.changes.firstOrNull { it.id == down.id }
                            if (up != null && !up.pressed && !up.isConsumed) {
                                up.consume()
                                voice.seek_preview(fraction(down.position.x))
                            }
                            scrub.value = null
                            return@awaitEachGesture
                        }
                        scrub.value = fraction(slop.position.x)
                        horizontalDrag(slop.id) { change ->
                            change.consume()
                            scrub.value = fraction(change.position.x)
                        }
                        val target = scrub.value
                        scrub.value = null
                        if (target != null) voice.seek_preview(target)
                    }
                }
                .drawBehind {
                    val bars = max(1, levels.size)
                    val gap = 2.dp.toPx()
                    val bar = ((size.width - gap * (bars - 1)) / bars).coerceAtLeast(1f)
                    val min_px = 2.dp.toPx()
                    val radius = CornerRadius(bar / 2f, bar / 2f)
                    val scrubbing = scrub.value
                    val duration = voice.preview_duration_ms
                    val progress = when {
                        scrubbing != null -> scrubbing
                        duration > 0L -> (voice.preview_position_ms.toFloat() / duration).coerceIn(0f, 1f)
                        else -> 0f
                    }
                    val split = if (rtl) size.width * (1f - progress) else size.width * progress
                    fun draw_bars(color: Color) {
                        for (index in 0 until bars) {
                            val level = if (index < levels.size) levels[index] else live_idle_level
                            val height = max(min_px, size.height * max(live_idle_level, level))
                            val slot = if (rtl) bars - 1 - index else index
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(slot * (bar + gap), (size.height - height) / 2f),
                                size = Size(bar, height),
                                cornerRadius = radius,
                            )
                        }
                    }
                    if (rtl) {
                        clipRect(right = split) { draw_bars(muted_color) }
                        clipRect(left = split) { draw_bars(text_color) }
                    } else {
                        clipRect(left = split) { draw_bars(muted_color) }
                        clipRect(right = split) { draw_bars(text_color) }
                    }
                },
        )
        Spacer(Modifier.width(10.dp))
        Text(text = clock, color = text_color, style = clock_style.copy(fontSize = 14.sp), maxLines = 1)
    }
}

@Composable
fun composer_lock_pill(
    voice: composer_voice_state,
    tint: Color,
    background: Color,
    outline: Color,
    modifier: Modifier = Modifier,
) {
    val reduce_motion = aster_reduce_motion()
    val density = LocalDensity.current
    val travel = with(density) { 36.dp.toPx() }
    val bob = if (reduce_motion) {
        null
    } else {
        rememberInfiniteTransition(label = "voice_lock").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(dot_pulse_ms, easing = LinearEasing), RepeatMode.Reverse),
            label = "voice_lock_bob",
        )
    }
    val description = stringResource(R.string.composer_voice_lock)
    Column(
        modifier = modifier
            .graphicsLayer {
                val t = voice.drag_lock.coerceIn(0f, 1f)
                translationY = -t * travel
                alpha = 1f - voice.drag_cancel.coerceIn(0f, 1f) * 0.8f
            }
            .clip(RoundedCornerShape(18.dp))
            .background(background)
            .border(0.5.dp, outline, RoundedCornerShape(18.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(imageVector = TablerIcons.Lock, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Icon(
            imageVector = TablerIcons.ChevronUp,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer { translationY = -(bob?.value ?: 0f) * 4.dp.toPx() },
        )
    }
}

@Composable
fun composer_voice_trash(
    voice: composer_voice_state,
    tint: Color,
    size: androidx.compose.ui.unit.Dp,
) {
    val interaction = remember { MutableInteractionSource() }
    val press = remember_press_scale(interaction, 0.88f)
    val label = stringResource(R.string.composer_voice_delete)
    Box(
        modifier = Modifier
            .size(size)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClickLabel = label) {
                voice.cancel()
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = TablerIcons.Trash,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    scaleX = press.value
                    scaleY = press.value
                },
        )
    }
}
