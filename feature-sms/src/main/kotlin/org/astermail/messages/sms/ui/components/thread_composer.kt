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

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowUp
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.Keyboard
import compose.icons.tablericons.Microphone
import compose.icons.tablericons.MoodSmile
import compose.icons.tablericons.PlayerStop
import compose.icons.tablericons.Plus
import org.astermail.android.design.AsterEasing
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.remember_press_scale
import org.astermail.android.design.local_aster_colors
import org.astermail.messages.sms.R
import org.astermail.messages.sms.ui.composer.composer_content_receiver
import org.astermail.messages.sms.ui.composer.composer_lock_pill
import org.astermail.messages.sms.ui.composer.composer_preview_strip
import org.astermail.messages.sms.ui.composer.composer_recording_strip
import org.astermail.messages.sms.ui.composer.composer_text_state
import org.astermail.messages.sms.ui.composer.composer_voice_phase
import org.astermail.messages.sms.ui.composer.composer_voice_state
import org.astermail.messages.sms.ui.composer.composer_voice_trash
import org.astermail.messages.sms.ui.composer.incognito_text_input
import org.astermail.messages.sms.ui.composer.remember_composer_media_import
import org.astermail.messages.sms.ui.composer.remember_composer_text
import org.astermail.android.design.bg_elevated
import org.astermail.android.design.hairline

private val composer_hit = 48.dp
private val composer_plus_ring = 44.dp
private val composer_capsule_min_height = 48.dp
val composer_capsule_shape = RoundedCornerShape(composer_capsule_min_height / 2)
private val composer_action_size = 48.dp
private val composer_inner_size = 48.dp
private val composer_send_circle = 44.dp
private val composer_glyph = 24.dp
private val composer_send_glyph = 22.dp
private val composer_gutter = 6.dp
private val composer_gap = 6.dp
private val composer_text_start = 16.dp
private val composer_text_end = 4.dp
private val composer_strip_end = 10.dp
private val composer_text_vertical = 13.dp
private const val composer_selection_alpha = 0.32f
private const val composer_press_scale = 0.88f
private const val composer_swap_ms = 150
private const val composer_plus_turn = 45f
private const val composer_hold_ms = 220L
private const val composer_send_guard_ms = 600L
private const val composer_hold_scale = 1.18f
private val composer_cancel_distance = 120.dp
private val composer_lock_distance = 72.dp
private val composer_font_size = 16.sp
private val composer_line_height = 22.sp
private const val composer_max_lines = 6

private enum class composer_action { send, mic, holding, stop, send_voice }

@Composable
fun thread_composer(
    draft: String,
    on_draft_change: (String) -> Unit,
    on_send: () -> Unit,
    has_content: Boolean,
    sending: Boolean,
    accent: Color,
    placeholder: String,
    send_label: String,
    plus_label: String,
    emoji_label: String,
    keyboard_label: String,
    camera_label: String,
    mic_label: String,
    emoji_open: Boolean,
    on_plus: () -> Unit,
    on_emoji: () -> Unit,
    on_camera: () -> Unit,
    on_video: () -> Unit,
    on_mic: () -> Unit,
    on_field_focused: () -> Unit,
    modifier: Modifier = Modifier,
    attachments: (@Composable () -> Unit)? = null,
    segments_label: String? = null,
    sim_label: String? = null,
    on_sim_click: (() -> Unit)? = null,
    container_color: Color? = null,
    field_color: Color? = null,
    outline_color: Color? = null,
    text_color: Color? = null,
    hint_color: Color? = null,
    icon_color: Color? = null,
    plus_open: Boolean = false,
    text_state: composer_text_state? = null,
    voice: composer_voice_state? = null,
    on_voice_note: ((String) -> Unit)? = null,
    on_content_received: ((String) -> Unit)? = null,
    attach_menu: (@Composable () -> Unit)? = null,
    send_on_enter: Boolean = false,
    focus_requester: FocusRequester? = null,
    on_field_pressed: (() -> Unit)? = null,
    reply: (@Composable () -> Unit)? = null,
    field_surface: Modifier = Modifier,
) {
    val colors = local_aster_colors.current
    val reduce_motion = aster_reduce_motion()
    val outline = outline_color ?: colors.hairline
    val on_field = text_color ?: colors.text_primary
    val hint = hint_color ?: colors.text_tertiary
    val glyph = icon_color ?: colors.text_secondary
    val on_accent = thread_on_bubble_color(accent)
    val text = text_state ?: remember_composer_text(draft, on_draft_change)
    val latest_change by rememberUpdatedState(on_draft_change)
    val latest_send by rememberUpdatedState(on_send)
    val haptics = LocalHapticFeedback.current
    var last_send by remember { mutableLongStateOf(0L) }
    val phase = voice?.phase ?: composer_voice_phase.idle
    val typed = text.text.isNotBlank()
    val content = has_content || typed
    val do_send: () -> Unit = {
        val now = SystemClock.elapsedRealtime()
        if (!sending && now - last_send > composer_send_guard_ms) {
            last_send = now
            val current = text.text
            if (text.should_push(current)) latest_change(current)
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            latest_send()
        }
    }
    val send_voice: () -> Unit = {
        val now = SystemClock.elapsedRealtime()
        if (voice != null && now - last_send > composer_send_guard_ms) {
            last_send = now
            val uri = voice.take_preview()
            if (uri != null) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                on_voice_note?.invoke(uri)
            }
        }
    }
    val action = when (phase) {
        composer_voice_phase.holding -> composer_action.holding
        composer_voice_phase.locked -> composer_action.stop
        composer_voice_phase.preview -> composer_action.send_voice
        composer_voice_phase.idle -> if (content) composer_action.send else composer_action.mic
    }
    val media_import = remember_composer_media_import { uri -> on_content_received?.invoke(uri) }
    val dual_sim = sim_label != null && on_sim_click != null
    val meta_enter: EnterTransition = if (reduce_motion) {
        EnterTransition.None
    } else {
        expandVertically(animationSpec = thread_motion.size(), clip = false) + fadeIn(thread_motion.enter())
    }
    val meta_exit: ExitTransition = if (reduce_motion) {
        ExitTransition.None
    } else {
        shrinkVertically(animationSpec = thread_motion.size(), clip = false) + fadeOut(thread_motion.exit())
    }
    val density = LocalDensity.current
    var input_height by remember { mutableIntStateOf(0) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(container_color ?: Color.Transparent),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (reply != null) reply()
            AnimatedVisibility(visible = (voice?.hint ?: 0) != 0, enter = meta_enter, exit = meta_exit) {
                val shown_hint = remember_last_res(voice?.hint ?: 0)
                if (shown_hint != 0 && voice != null) {
                    composer_hint(
                        text = stringResource(shown_hint),
                        action_label = if (voice.hint_opens_settings) stringResource(R.string.composer_voice_open_settings) else null,
                        tint = glyph,
                        on_action = voice::open_settings,
                    )
                }
            }
            AnimatedVisibility(
                visible = dual_sim || segments_label != null,
                enter = meta_enter,
                exit = meta_exit,
            ) {
                val shown_sim = remember_last_label(if (dual_sim) sim_label else null)
                val shown_segments = remember_last_label(segments_label)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = composer_gutter + composer_hit + composer_gap + composer_text_start, end = composer_gutter + composer_text_start),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (dual_sim && shown_sim != null) {
                        composer_sim_chip(label = shown_sim, tint = hint, on_click = on_sim_click)
                    }
                    Spacer(Modifier.weight(1f))
                    if (segments_label != null && shown_segments != null) {
                        Text(
                            text = shown_segments,
                            color = hint,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontFamily = thread_font_family,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { input_height = it.height }
                    .padding(horizontal = composer_gutter, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val trash = voice != null && (phase == composer_voice_phase.locked || phase == composer_voice_phase.preview)
                    AnimatedContent(
                        targetState = trash,
                        transitionSpec = {
                            if (reduce_motion) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                (fadeIn(thread_motion.enter()) + scaleIn(thread_motion.enter(), initialScale = 0.6f)) togetherWith
                                    (fadeOut(thread_motion.exit()) + scaleOut(thread_motion.exit(), targetScale = 0.6f))
                            }
                        },
                        contentAlignment = Alignment.Center,
                        label = "composer_leading",
                    ) { show_trash ->
                        if (show_trash && voice != null) {
                            composer_voice_trash(voice = voice, tint = colors.danger, size = composer_hit)
                        } else {
                            composer_plus(
                                open = plus_open,
                                enabled = phase == composer_voice_phase.idle,
                                label = plus_label,
                                rest_tint = glyph,
                                open_tint = accent,
                                on_click = on_plus,
                            )
                        }
                    }
                    if (attach_menu != null) attach_menu()
                }
                Spacer(Modifier.width(composer_gap))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = composer_capsule_min_height)
                        .clip(composer_capsule_shape)
                        .then(field_surface)
                        .background(field_color ?: colors.bg_secondary)
                        .then(if (reduce_motion) Modifier else Modifier.animateContentSize(thread_motion.size(), alignment = Alignment.BottomStart)),
                ) {
                    if (attachments != null && phase == composer_voice_phase.idle) attachments()
                    Row(
                        modifier = Modifier.heightIn(min = composer_capsule_min_height),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        when {
                            voice != null && (phase == composer_voice_phase.holding || phase == composer_voice_phase.locked) -> {
                                composer_recording_strip(
                                    voice = voice,
                                    text_color = on_field,
                                    muted_color = hint,
                                    modifier = Modifier
                                        .weight(1f)
                                        .align(Alignment.CenterVertically)
                                        .padding(end = composer_strip_end),
                                )
                            }
                            voice != null && phase == composer_voice_phase.preview -> {
                                composer_preview_strip(
                                    voice = voice,
                                    accent = accent,
                                    on_accent = on_accent,
                                    text_color = on_field,
                                    muted_color = hint,
                                    modifier = Modifier
                                        .weight(1f)
                                        .align(Alignment.CenterVertically)
                                        .padding(end = composer_strip_end),
                                )
                            }
                            else -> {
                                composer_field(
                                    text = text,
                                    placeholder = placeholder,
                                    accent = accent,
                                    on_field = on_field,
                                    hint = hint,
                                    on_media = if (on_content_received != null) media_import else null,
                                    on_field_focused = on_field_focused,
                                    modifier = Modifier.weight(1f),
                                    on_enter_send = if (send_on_enter) ({ if (has_content || text.text.isNotBlank()) do_send() }) else null,
                                    focus_requester = focus_requester,
                                    on_pressed = on_field_pressed,
                                )
                                composer_emoji_toggle(
                                    emoji_open = emoji_open,
                                    emoji_label = emoji_label,
                                    keyboard_label = keyboard_label,
                                    tint = glyph,
                                    on_click = on_emoji,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.width(composer_gap))
                composer_action_button(
                    action = action,
                    voice = voice,
                    accent = accent,
                    on_accent = on_accent,
                    rest_tint = glyph,
                    send_label = send_label,
                    mic_label = mic_label,
                    on_send = do_send,
                    on_send_voice = send_voice,
                    on_mic = on_mic,
                )
            }
        }
        if (voice != null && phase == composer_voice_phase.holding) {
            val lift = with(density) { input_height.toDp() }
            composer_lock_pill(
                voice = voice,
                tint = glyph,
                background = colors.bg_elevated,
                outline = outline,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = composer_gutter + 7.dp, bottom = lift + 6.dp),
            )
        }
    }
}

@Composable
private fun composer_field(
    text: composer_text_state,
    placeholder: String,
    accent: Color,
    on_field: Color,
    hint: Color,
    on_media: ((android.net.Uri, String?) -> Unit)?,
    on_field_focused: () -> Unit,
    modifier: Modifier,
    on_enter_send: (() -> Unit)? = null,
    focus_requester: FocusRequester? = null,
    on_pressed: (() -> Unit)? = null,
) {
    val field_style = remember(on_field) {
        TextStyle(
            color = on_field,
            fontFamily = thread_font_family,
            fontWeight = FontWeight.Normal,
            fontSize = composer_font_size,
            lineHeight = composer_line_height,
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.None,
            ),
        )
    }
    val selection_colors = remember(accent) {
        TextSelectionColors(handleColor = accent, backgroundColor = accent.copy(alpha = composer_selection_alpha))
    }
    val latest_focus by rememberUpdatedState(on_field_focused)
    val latest_enter by rememberUpdatedState(on_enter_send)
    val latest_pressed by rememberUpdatedState(on_pressed)
    CompositionLocalProvider(LocalTextSelectionColors provides selection_colors) {
    incognito_text_input {
    BasicTextField(
        state = text.field,
        textStyle = field_style,
        cursorBrush = SolidColor(accent),
        lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = composer_max_lines),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            keyboardType = KeyboardType.Text,
            imeAction = if (on_enter_send != null) ImeAction.Send else ImeAction.Default,
        ),
        onKeyboardAction = if (on_enter_send != null) KeyboardActionHandler { latest_enter?.invoke() } else null,
        modifier = modifier
            .then(if (focus_requester != null) Modifier.focusRequester(focus_requester) else Modifier)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    latest_pressed?.invoke()
                }
            }
            .composer_content_receiver(on_media)
            .onPreviewKeyEvent { event ->
                val send = latest_enter
                if (send != null && event.key == Key.Enter && !event.isShiftPressed) {
                    if (event.type == KeyEventType.KeyDown) send()
                    true
                } else {
                    false
                }
            }
            .onFocusChanged { if (it.isFocused) latest_focus() },
        decorator = { inner ->
            Box(
                modifier = Modifier
                    .heightIn(min = composer_capsule_min_height)
                    .padding(start = composer_text_start, end = composer_text_end, top = composer_text_vertical, bottom = composer_text_vertical),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (text.field.text.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = field_style.copy(color = hint),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            }
        },
    )
    }
    }
}

@Composable
private fun composer_hint(
    text: String,
    action_label: String?,
    tint: Color,
    on_action: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = tint,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontFamily = thread_font_family,
            modifier = Modifier.weight(1f),
        )
        if (action_label != null) {
            Spacer(Modifier.width(12.dp))
            Text(
                text = action_label,
                color = local_aster_colors.current.accent_blue,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontFamily = thread_font_family,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clickable(role = Role.Button, onClick = on_action)
                    .padding(horizontal = 4.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun remember_last_label(value: String?): String? {
    val holder = remember { arrayOfNulls<String>(1) }
    if (value != null) holder[0] = value
    return value ?: holder[0]
}

@Composable
private fun remember_last_res(value: Int): Int {
    val holder = remember { IntArray(1) }
    if (value != 0) holder[0] = value
    return if (value != 0) value else holder[0]
}

@Composable
private fun composer_plus(
    open: Boolean,
    enabled: Boolean,
    label: String,
    rest_tint: Color,
    open_tint: Color,
    on_click: () -> Unit,
) {
    val reduce_motion = aster_reduce_motion()
    val interaction = remember { MutableInteractionSource() }
    val press = remember_press_scale(interaction, composer_press_scale)
    val turn = animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec = if (reduce_motion) snap() else thread_motion.swap(),
        label = "composer_plus_turn",
    )
    val tint by animateColorAsState(
        targetValue = if (open) open_tint else rest_tint,
        animationSpec = if (reduce_motion) snap() else thread_motion.swap(),
        label = "composer_plus_tint",
    )
    val dim = animateFloatAsState(
        targetValue = if (enabled) 1f else 0.4f,
        animationSpec = if (reduce_motion) snap() else thread_motion.swap(),
        label = "composer_plus_dim",
    )
    Box(
        modifier = Modifier
            .size(composer_hit)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = on_click,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(composer_plus_ring)
                .graphicsLayer {
                    scaleX = press.value
                    scaleY = press.value
                    alpha = dim.value
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = TablerIcons.Plus,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .size(composer_glyph)
                    .graphicsLayer { rotationZ = turn.value * composer_plus_turn },
            )
        }
    }
}

@Composable
private fun composer_action_button(
    action: composer_action,
    voice: composer_voice_state?,
    accent: Color,
    on_accent: Color,
    rest_tint: Color,
    send_label: String,
    mic_label: String,
    on_send: () -> Unit,
    on_send_voice: () -> Unit,
    on_mic: () -> Unit,
) {
    val reduce_motion = aster_reduce_motion()
    val haptics = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val cancel_px = with(density) { composer_cancel_distance.toPx() }
    val lock_px = with(density) { composer_lock_distance.toPx() }
    val interaction = remember { MutableInteractionSource() }
    val press = remember_press_scale(interaction, composer_press_scale)
    val current_action by rememberUpdatedState(action)
    val latest_send by rememberUpdatedState(on_send)
    val latest_send_voice by rememberUpdatedState(on_send_voice)
    val latest_mic by rememberUpdatedState(on_mic)
    val filled = action != composer_action.mic
    val fill = animateFloatAsState(
        targetValue = if (filled) 1f else 0f,
        animationSpec = if (reduce_motion) snap() else tween(composer_swap_ms, easing = AsterEasing.standard_in_out),
        label = "composer_action_fill",
    )
    val grow = animateFloatAsState(
        targetValue = if (action == composer_action.holding) composer_hold_scale else 1f,
        animationSpec = if (reduce_motion) snap() else thread_motion.swap(),
        label = "composer_action_grow",
    )
    val stop_label = stringResource(R.string.composer_voice_stop)
    val voice_send_label = stringResource(R.string.composer_voice_send)
    val label = when (action) {
        composer_action.send -> send_label
        composer_action.mic, composer_action.holding -> mic_label
        composer_action.stop -> stop_label
        composer_action.send_voice -> voice_send_label
    }
    val icon: ImageVector = when (action) {
        composer_action.send, composer_action.send_voice -> TablerIcons.ArrowUp
        composer_action.mic, composer_action.holding -> TablerIcons.Microphone
        composer_action.stop -> TablerIcons.PlayerStop
    }
    val activate: () -> Unit = {
        when (current_action) {
            composer_action.send -> latest_send()
            composer_action.send_voice -> latest_send_voice()
            composer_action.stop -> voice?.finish()
            composer_action.mic -> if (voice != null) voice.start_locked() else latest_mic()
            composer_action.holding -> voice?.lock()
        }
    }
    Box(
        modifier = Modifier
            .size(composer_action_size)
            .semantics {
                role = Role.Button
                contentDescription = label
                onClick(label = label) {
                    activate()
                    true
                }
            }
            .pointerInput(voice) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val press_event = PressInteraction.Press(down.position)
                    interaction.tryEmit(press_event)
                    val mode = current_action
                    if (mode != composer_action.mic || voice == null) {
                        val up = waitForUpOrCancellation()
                        interaction.tryEmit(if (up != null) PressInteraction.Release(press_event) else PressInteraction.Cancel(press_event))
                        if (up != null) {
                            up.consume()
                            activate()
                        }
                        return@awaitEachGesture
                    }
                    down.consume()
                    if (!voice.has_permission()) {
                        val up = waitForUpOrCancellation()
                        interaction.tryEmit(if (up != null) PressInteraction.Release(press_event) else PressInteraction.Cancel(press_event))
                        if (up != null) voice.start_locked()
                        return@awaitEachGesture
                    }
                    var cancelled = false
                    val early = withTimeoutOrNull(composer_hold_ms) {
                        val up = waitForUpOrCancellation()
                        if (up == null) cancelled = true
                        up
                    }
                    interaction.tryEmit(PressInteraction.Release(press_event))
                    if (cancelled) return@awaitEachGesture
                    if (early != null) {
                        early.consume()
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        voice.start_locked()
                        return@awaitEachGesture
                    }
                    if (!voice.begin(locked = false)) return@awaitEachGesture
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    var settled = false
                    while (!settled) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            voice.finish()
                            break
                        }
                        if (voice.phase != composer_voice_phase.holding) {
                            if (!change.pressed) break
                            change.consume()
                            continue
                        }
                        if (!change.pressed) {
                            change.consume()
                            voice.finish()
                            break
                        }
                        change.consume()
                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        val toward_start = if (rtl) dx else -dx
                        voice.drag_cancel = (toward_start / cancel_px).coerceAtLeast(0f)
                        voice.drag_lock = (-dy / lock_px).coerceAtLeast(0f)
                        when {
                            voice.drag_lock >= 1f -> {
                                voice.lock()
                                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                settled = true
                            }
                            voice.drag_cancel >= 1f -> {
                                voice.cancel()
                                haptics.performHapticFeedback(HapticFeedbackType.Reject)
                                settled = true
                            }
                        }
                    }
                    if (settled) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(composer_send_circle)
                .graphicsLayer {
                    val s = press.value * grow.value
                    scaleX = s
                    scaleY = s
                }
                .drawBehind {
                    val t = fill.value
                    if (t > 0f) drawCircle(color = accent, radius = size.minDimension / 2f * (0.5f + 0.5f * t), alpha = t)
                },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = icon,
                transitionSpec = {
                    if (reduce_motion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (fadeIn(tween(composer_swap_ms)) + scaleIn(tween(composer_swap_ms), initialScale = 0.5f)) togetherWith
                            (fadeOut(tween(composer_swap_ms / 2)) + scaleOut(tween(composer_swap_ms), targetScale = 0.5f))
                    }
                },
                contentAlignment = Alignment.Center,
                label = "composer_action_icon",
            ) { target ->
                val tinted = if (filled) on_accent else rest_tint
                Icon(
                    imageVector = target,
                    contentDescription = null,
                    tint = tinted,
                    modifier = Modifier.size(if (filled) composer_send_glyph else composer_glyph),
                )
            }
        }
    }
}

@Composable
private fun composer_emoji_toggle(
    emoji_open: Boolean,
    emoji_label: String,
    keyboard_label: String,
    tint: Color,
    on_click: () -> Unit,
) {
    val reduce_motion = aster_reduce_motion()
    val swap = animateFloatAsState(
        targetValue = if (emoji_open) 1f else 0f,
        animationSpec = if (reduce_motion) snap() else tween(composer_swap_ms, easing = AsterEasing.standard_in_out),
        label = "composer_emoji_swap",
    )
    composer_inner_button(label = if (emoji_open) keyboard_label else emoji_label, on_click = on_click) {
        Icon(
            imageVector = TablerIcons.MoodSmile,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .size(composer_glyph)
                .graphicsLayer {
                    val t = swap.value
                    alpha = 1f - t
                    val s = 1f - 0.3f * t
                    scaleX = s
                    scaleY = s
                },
        )
        Icon(
            imageVector = TablerIcons.Keyboard,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .size(composer_glyph)
                .graphicsLayer {
                    val t = swap.value
                    alpha = t
                    val s = 0.7f + 0.3f * t
                    scaleX = s
                    scaleY = s
                },
        )
    }
}

@Composable
private fun composer_inner_button(
    label: String,
    on_click: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val press = remember_press_scale(interaction, composer_press_scale)
    Box(
        modifier = Modifier
            .size(composer_inner_size)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = on_click,
            )
            .semantics { contentDescription = label }
            .graphicsLayer {
                scaleX = press.value
                scaleY = press.value
            },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
private fun composer_sim_chip(
    label: String,
    tint: Color,
    on_click: (() -> Unit)?,
) {
    val interaction = remember { MutableInteractionSource() }
    val press = remember_press_scale(interaction, composer_press_scale)
    Row(
        modifier = Modifier
            .heightIn(min = 32.dp)
            .then(
                if (on_click != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClick = on_click,
                    )
                } else {
                    Modifier
                },
            )
            .graphicsLayer {
                scaleX = press.value
                scaleY = press.value
            }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = tint,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFamily = thread_font_family,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (on_click != null) {
            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = TablerIcons.ChevronDown,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}
