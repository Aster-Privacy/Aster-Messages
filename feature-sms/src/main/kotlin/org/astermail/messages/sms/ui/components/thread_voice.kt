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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.PlayerPause
import compose.icons.tablericons.PlayerPlay
import java.text.NumberFormat
import kotlin.math.max
import kotlin.math.min
import org.astermail.android.design.AsterSpring
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.remember_press_scale
import org.astermail.messages.sms.R
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.audio.VoicePlaybackState
import org.astermail.messages.sms.audio.cached_voice_waveform
import org.astermail.messages.sms.audio.load_voice_waveform
import org.astermail.messages.sms.model.Attachment

private val voice_bubble_min_width = 220.dp
private val voice_play_size = 40.dp
private val voice_play_icon = 20.dp
private val voice_spinner_size = 18.dp
private val voice_waveform_width = 176.dp
private val voice_waveform_height = 28.dp
private val voice_bar_width = 3.dp
private val voice_bar_gap = 2.dp
private val voice_bar_min = 3.dp
private const val voice_press_scale = 0.92f
private const val voice_icon_enter_scale = 0.6f
private const val voice_pill_mix = 0.16f
private const val voice_idle_level = 0.14f

private enum class VoiceButtonState { play, pause, loading }

@Composable
fun thread_voice_bubble(
    attachment: Attachment,
    playback: State<VoicePlaybackState>,
    on_toggle: () -> Unit,
    on_seek: (Float) -> Unit,
    on_speed: () -> Unit,
    accent: Color,
    on_accent: Color,
    text_color: Color,
    muted_color: Color,
    play_label: String,
    pause_label: String,
    voice_label: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val uri = attachment.uri
    val reduce_motion = aster_reduce_motion()
    val waveform by produceState(initialValue = cached_voice_waveform(uri), uri) {
        if (value == null) value = load_voice_waveform(context, uri)
    }
    val reveal = remember(uri) { Animatable(if (cached_voice_waveform(uri) != null) 1f else 0f) }
    LaunchedEffect(waveform, reduce_motion) {
        if (waveform == null) return@LaunchedEffect
        if (reduce_motion) reveal.snapTo(1f) else reveal.animateTo(1f, AsterSpring.effects_slow())
    }
    val scrub = remember(uri) { mutableStateOf<Float?>(null) }
    val player = remember(context) { SmsGraph.from(context).voice_playback }
    val saved_positions = player.saved.collectAsState()
    val active by remember(uri, playback) { derivedStateOf { playback.value.uri == uri && !playback.value.error } }
    val failed by remember(uri, playback) { derivedStateOf { playback.value.uri == uri && playback.value.error } }
    val button_state by remember(uri, playback) {
        derivedStateOf {
            val s = playback.value
            when {
                s.uri != uri || s.error -> VoiceButtonState.play
                s.buffering -> VoiceButtonState.loading
                s.playing -> VoiceButtonState.pause
                else -> VoiceButtonState.play
            }
        }
    }
    val speed by remember(uri, playback) { derivedStateOf { playback.value.speed } }
    val probe_duration = cached_media_probe(uri)?.duration_ms ?: 0L
    val total_ms by remember(uri, playback, probe_duration) {
        derivedStateOf {
            val s = playback.value
            val live = if (s.uri == uri) s.duration_ms else 0L
            when {
                live > 0L -> live
                (waveform?.duration_ms ?: 0L) > 0L -> waveform?.duration_ms ?: 0L
                else -> probe_duration
            }
        }
    }
    val saved_ms by remember(uri, saved_positions) { derivedStateOf { saved_positions.value[uri] ?: 0L } }
    val clock_label by remember(uri, playback, probe_duration) {
        derivedStateOf {
            val s = playback.value
            val total = total_ms
            val scrubbing = scrub.value
            when {
                scrubbing != null && total > 0L -> format_clock((total * scrubbing).toLong())
                s.uri == uri && !s.error && (s.playing || s.position_ms > 0L) -> format_clock(s.position_ms)
                saved_ms > 0L && total > 0L -> format_clock(saved_ms)
                total > 0L -> format_clock(total)
                else -> ""
            }
        }
    }
    val resting_fraction by remember(uri) {
        derivedStateOf {
            val total = total_ms
            if (total > 0L) (saved_ms.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
        }
    }
    val latest_on_seek by rememberUpdatedState(on_seek)
    val latest_seek: (Float) -> Unit = remember(uri, player) {
        { fraction ->
            if (active) {
                latest_on_seek(fraction)
            } else {
                player.seek(uri, fraction, null, total_ms)
            }
        }
    }
    val total_label = if (total_ms > 0L) format_clock(total_ms) else ""
    val failed_label = stringResource(R.string.voice_play_failed)
    val bubble_description = if (total_label.isEmpty()) voice_label else stringResource(R.string.voice_bubble_description, total_label)
    val speed_text = remember(speed) { format_speed(speed) }
    val speed_label = stringResource(R.string.voice_speed_value, speed_text)
    val speed_description = stringResource(R.string.voice_speed_description, speed_text)
    val button_label = if (button_state == VoiceButtonState.pause) pause_label else play_label
    val interaction = remember { MutableInteractionSource() }
    val press_scale = remember_press_scale(interaction, voice_press_scale)
    Row(
        modifier = modifier
            .widthIn(min = voice_bubble_min_width)
            .padding(start = 10.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(voice_play_size)
                .graphicsLayer {
                    scaleX = press_scale.value
                    scaleY = press_scale.value
                }
                .clip(CircleShape)
                .background(accent)
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(color = on_accent),
                    role = Role.Button,
                    onClickLabel = button_label,
                    onClick = on_toggle,
                )
                .semantics { contentDescription = button_label },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = button_state,
                transitionSpec = {
                    if (reduce_motion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (fadeIn(AsterSpring.effects_fast()) + scaleIn(AsterSpring.spatial_fast(), initialScale = voice_icon_enter_scale)) togetherWith
                            (fadeOut(AsterSpring.effects_fast()) + scaleOut(AsterSpring.spatial_fast(), targetScale = voice_icon_enter_scale))
                    }
                },
                contentAlignment = Alignment.Center,
                label = "voice_button",
            ) { target ->
                when (target) {
                    VoiceButtonState.loading -> CircularProgressIndicator(
                        color = on_accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(voice_spinner_size),
                    )
                    VoiceButtonState.pause -> Icon(
                        imageVector = TablerIcons.PlayerPause,
                        contentDescription = null,
                        tint = on_accent,
                        modifier = Modifier.size(voice_play_icon),
                    )
                    VoiceButtonState.play -> Icon(
                        imageVector = TablerIcons.PlayerPlay,
                        contentDescription = null,
                        tint = on_accent,
                        modifier = Modifier.size(voice_play_icon),
                    )
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(verticalArrangement = Arrangement.Center) {
            Box(
                modifier = Modifier
                    .width(voice_waveform_width)
                    .height(voice_waveform_height)
                    .semantics {
                        contentDescription = bubble_description
                        stateDescription = if (failed) failed_label else clock_label
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            current = if (active) playback.value.fraction() else resting_fraction,
                            range = 0f..1f,
                        )
                        setProgress { value ->
                            latest_seek(value.coerceIn(0f, 1f))
                            true
                        }
                    }
                    .pointerInput(uri) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val width = size.width.toFloat()
                            if (width <= 0f) return@awaitEachGesture
                            var dragged = false
                            val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                                change.consume()
                                dragged = true
                                scrub.value = (change.position.x / width).coerceIn(0f, 1f)
                            }
                            if (slop == null) {
                                if (!dragged) {
                                    val up = currentEvent.changes.firstOrNull { it.id == down.id }
                                    if (up != null && !up.pressed && !up.isConsumed) {
                                        up.consume()
                                        latest_seek((down.position.x / width).coerceIn(0f, 1f))
                                    }
                                }
                                scrub.value = null
                                return@awaitEachGesture
                            }
                            scrub.value = (slop.position.x / width).coerceIn(0f, 1f)
                            val completed = horizontalDrag(slop.id) { change ->
                                change.consume()
                                scrub.value = (change.position.x / width).coerceIn(0f, 1f)
                            }
                            val target = scrub.value
                            scrub.value = null
                            if (completed && target != null) latest_seek(target)
                        }
                    }
                    .drawWithCache {
                        val bar_px = voice_bar_width.toPx()
                        val gap_px = voice_bar_gap.toPx()
                        val min_px = voice_bar_min.toPx()
                        val count = max(1, ((size.width + gap_px) / (bar_px + gap_px)).toInt())
                        val levels = resample_levels(waveform?.levels, count)
                        val used = count * bar_px + (count - 1) * gap_px
                        val start_x = (size.width - used) / 2f
                        val radius = CornerRadius(bar_px / 2f, bar_px / 2f)
                        onDrawBehind {
                            val grow = reveal.value
                            val s = playback.value
                            val scrubbing = scrub.value
                            val progress = when {
                                scrubbing != null -> scrubbing
                                s.uri == uri && !s.error -> s.fraction()
                                else -> resting_fraction
                            }
                            val progress_x = start_x + used * progress
                            fun bars(color: Color) {
                                for (index in 0 until count) {
                                    val level = voice_idle_level + (levels[index] - voice_idle_level) * grow
                                    val height = max(min_px, size.height * level)
                                    val x = start_x + index * (bar_px + gap_px)
                                    drawRoundRect(
                                        color = color,
                                        topLeft = Offset(x, (size.height - height) / 2f),
                                        size = Size(bar_px, height),
                                        cornerRadius = radius,
                                    )
                                }
                            }
                            clipRect(left = progress_x) { bars(muted_color) }
                            if (progress > 0f) clipRect(right = progress_x) { bars(text_color) }
                        }
                    },
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = when {
                        failed -> failed_label
                        clock_label.isEmpty() -> voice_label
                        else -> clock_label
                    },
                    color = if (failed) muted_color else text_color,
                    style = TextStyle(
                        fontFamily = thread_font_family,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                )
                AnimatedVisibility(
                    visible = active,
                    enter = if (reduce_motion) EnterTransition.None else fadeIn(AsterSpring.effects_default()) + scaleIn(AsterSpring.spatial_fast(), initialScale = 0.8f),
                    exit = if (reduce_motion) ExitTransition.None else fadeOut(AsterSpring.effects_fast()) + scaleOut(AsterSpring.effects_fast(), targetScale = 0.8f),
                    label = "voice_speed",
                ) {
                    Row {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = speed_label,
                            color = text_color,
                            style = TextStyle(
                                fontFamily = thread_font_family,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontFeatureSettings = "tnum",
                            ),
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(percent = 50))
                                .background(text_color.copy(alpha = voice_pill_mix))
                                .clickable(role = Role.Button, onClickLabel = speed_description, onClick = on_speed)
                                .semantics { contentDescription = speed_description }
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun format_speed(speed: Float): String {
    val format = NumberFormat.getNumberInstance()
    format.minimumFractionDigits = 0
    format.maximumFractionDigits = 1
    return format.format(speed.toDouble())
}

private fun resample_levels(levels: FloatArray?, count: Int): FloatArray {
    if (levels == null || levels.isEmpty()) return FloatArray(count) { voice_idle_level }
    if (levels.size == count) return levels.copyOf()
    val out = FloatArray(count)
    val ratio = levels.size.toFloat() / count.toFloat()
    for (index in 0 until count) {
        val from = (index * ratio).toInt().coerceIn(0, levels.size - 1)
        val to = min(levels.size, max(from + 1, ((index + 1) * ratio).toInt()))
        var peak = 0f
        var sum = 0f
        for (source in from until to) {
            peak = max(peak, levels[source])
            sum += levels[source]
        }
        val mean = sum / (to - from)
        out[index] = (mean * 0.5f + peak * 0.5f).coerceIn(voice_idle_level, 1f)
    }
    return out
}
