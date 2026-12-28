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

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Check
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.AlertCircle
import compose.icons.tablericons.Copy
import compose.icons.tablericons.Download
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Settings
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import org.astermail.android.design.R as design_r
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.remember_press_scale
import org.astermail.android.design.local_aster_colors
import org.astermail.messages.sms.R
import org.astermail.messages.sms.model.Attachment
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.reactions.ReactionBadge
import org.astermail.messages.sms.util.is_bidi_control
import org.astermail.android.design.accent_container
import org.astermail.android.design.on_accent_container
import org.astermail.android.design.bg_elevated

enum class thread_group_position { single, first, middle, last }

private const val queued_alpha = 0.7f
private const val meta_swap_ms = 150
private val sending_ring_size = 11.dp
private val sending_ring_stroke = 1.5.dp
private val sending_ring_gap = 5.dp
private const val sending_ring_track_alpha = 0.25f
private const val sending_ring_sweep = 100f
private const val sending_ring_period_ms = 900

private enum class meta_kind { text, sending, failed }

private data class meta_state(val kind: meta_kind, val text: String)

private fun DrawScope.draw_sending_ring(tint: Color, start: Float, sweep: Float) {
    val stroke = sending_ring_stroke.toPx()
    val inset = stroke / 2f
    val arc = Size(size.width - stroke, size.height - stroke)
    val origin = Offset(inset, inset)
    drawArc(tint.copy(alpha = sending_ring_track_alpha), 0f, 360f, false, topLeft = origin, size = arc, style = Stroke(width = stroke))
    if (sweep > 0f) {
        drawArc(tint, start, sweep, false, topLeft = origin, size = arc, style = Stroke(width = stroke, cap = StrokeCap.Round))
    }
}

@Composable
private fun sending_ring(tint: Color, progress: (() -> Float)?, reduce_motion: Boolean) {
    when {
        progress != null -> Box(
            Modifier
                .size(sending_ring_size)
                .drawBehind { draw_sending_ring(tint, -90f, 360f * progress().coerceIn(0f, 1f)) },
        )
        reduce_motion -> Box(
            Modifier
                .size(sending_ring_size)
                .drawBehind { draw_sending_ring(tint, -90f, sending_ring_sweep) },
        )
        else -> {
            val transition = rememberInfiniteTransition(label = "sending_ring")
            val spin = transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(tween(sending_ring_period_ms, easing = LinearEasing), RepeatMode.Restart),
                label = "sending_ring_spin",
            )
            Box(
                Modifier
                    .size(sending_ring_size)
                    .drawBehind { draw_sending_ring(tint, spin.value - 90f, sending_ring_sweep) },
            )
        }
    }
}

val thread_bubble_radius = 20.dp
val thread_bubble_joined_radius = 6.dp
val thread_bubble_inset = 4.dp
val thread_bubble_inset_radius = thread_bubble_radius - thread_bubble_inset
private const val reaction_exit_ms = 160
private const val reaction_enter_from = 0.4f
private const val reaction_bump_from = 0.88f
private const val reaction_floater_life = 0.6f
private val reaction_floater_size = 10.sp
private val reaction_floater_rise = 22.dp
private val reaction_floater_paths = floatArrayOf(-6f, 5f, -1f)
private const val reaction_mine_mix = 0.22f
private val meta_gap = 4.dp
private val meta_line_height = 18.dp
private val meta_inset = 6.dp
private const val meta_separator = " · "
private const val bubble_pressed_scale = 0.97f
private const val bubble_width_fraction = 0.8f
private val bubble_horizontal_padding = 12.dp
private val bubble_vertical_padding = 8.dp
private const val bubble_pressed_mix = 0.08f
private const val bubble_selected_mix = 0.22f
private val bubble_min_height = 36.dp
private val bubble_text_size = 16.sp
private val bubble_line_height = 22.sp
private const val bidi_neutral = '​'

fun neutralize_bidi(text: String): String {
    if (text.none { is_bidi_control(it) }) return text
    return buildString(text.length) { text.forEach { append(if (is_bidi_control(it)) bidi_neutral else it) } }
}

private val select_gutter = 40.dp
private const val reaction_emoji_max = 3
private val reaction_overlap = 8.dp
private const val group_window_ms = 2 * 60 * 1000L
private const val emoji_only_max = 5
private const val emoji_only_max_chars = 64
private const val unseen_badge_max = 99
private val jump_button_size = 48.dp
private val jump_button_elevation = 4.dp

private val thread_font_weights = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold)

@OptIn(ExperimentalTextApi::class)
val thread_font_family: FontFamily = FontFamily(
    thread_font_weights.map { weight ->
        Font(
            resId = design_r.font.font_inter,
            weight = weight,
            style = FontStyle.Normal,
            variationSettings = FontVariation.Settings(weight, FontStyle.Normal),
        )
    },
)

class thread_date_labels(
    private val format: aster_time_format,
    private val zone: ZoneId,
    private val now: Long,
) {
    fun day_of(millis: Long): Long = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().toEpochDay()

    fun same_day(a: Long, b: Long): Boolean = day_of(a) == day_of(b)

    fun time_label(millis: Long): String = if (millis <= 0L) "" else format.time_label(millis)

    fun break_label(millis: Long): String = format.thread_header_label(millis, now)

    fun needs_break(older: Long, newer: Long): Boolean = format.should_show_header(older, newer)
}

@Composable
fun remember_thread_date_labels(): thread_date_labels {
    val format = remember_aster_time_format()
    val zone = ZoneId.systemDefault()
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val today by produceState(initialValue = LocalDate.now(zone).toEpochDay(), zone, lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) value = LocalDate.now(zone).toEpochDay()
        }
        lifecycle.addObserver(observer)
        awaitDispose { lifecycle.removeObserver(observer) }
    }
    val ticked by produceState(initialValue = today, zone, today) {
        while (true) {
            val now = java.time.ZonedDateTime.now(zone)
            val next = now.toLocalDate().plusDays(1).atStartOfDay(zone)
            delay(java.time.Duration.between(now, next).toMillis().coerceAtLeast(1_000L) + 500L)
            value = LocalDate.now(zone).toEpochDay()
        }
    }
    val day = maxOf(today, ticked)
    return remember(format, zone, day) { thread_date_labels(format, zone, System.currentTimeMillis()) }
}

fun same_bubble_group(a: Message, b: Message, labels: thread_date_labels): Boolean =
    same_sender(a, b) && abs(a.date - b.date) <= group_window_ms && labels.same_day(a.date, b.date)

fun bubble_position(has_previous: Boolean, has_next: Boolean): thread_group_position = when {
    has_previous && has_next -> thread_group_position.middle
    has_previous -> thread_group_position.last
    has_next -> thread_group_position.first
    else -> thread_group_position.single
}

internal const val max_bubble_chars = 8_000
internal const val max_bubble_lines = 400
private val emoji_spacing = Regex("\\s+")

internal fun bubble_display_text(body: String): String {
    var end = minOf(body.length, max_bubble_chars)
    var lines = 0
    for (index in 0 until end) {
        if (body[index] == '\n') {
            lines++
            if (lines >= max_bubble_lines) {
                end = index
                break
            }
        }
    }
    if (end >= body.length) return body
    if (end > 0 && Character.isHighSurrogate(body[end - 1])) end--
    return body.substring(0, end).trimEnd() + "\u2026"
}

internal fun emoji_display_text(body: String): String = body.trim().replace(emoji_spacing, " ")

fun is_emoji_only(body: String): Boolean {
    val trimmed = body.trim()
    if (trimmed.isEmpty() || trimmed.length > emoji_only_max_chars) return false
    var count = 0
    var index = 0
    while (index < trimmed.length) {
        val cp = trimmed.codePointAt(index)
        index += Character.charCount(cp)
        when {
            cp == 0xFE0F || cp == 0x200D || cp == 0x20E3 || cp in 0x1F3FB..0x1F3FF -> continue
            Character.isWhitespace(cp) -> continue
            cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x2B00..0x2BFF || cp in 0x2190..0x21FF ||
                cp == 0x00A9 || cp == 0x00AE || cp == 0x2122 || cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299 -> count += 1
            else -> return false
        }
    }
    return count in 1..emoji_only_max
}

private fun bubble_shape(is_outgoing: Boolean, position: thread_group_position): RoundedCornerShape {
    val joined_top = position == thread_group_position.middle || position == thread_group_position.last
    val joined_bottom = position == thread_group_position.first || position == thread_group_position.middle
    val side_top = if (joined_top) thread_bubble_joined_radius else thread_bubble_radius
    val side_bottom = if (joined_bottom) thread_bubble_joined_radius else thread_bubble_radius
    return RoundedCornerShape(
        topStart = if (is_outgoing) thread_bubble_radius else side_top,
        topEnd = if (is_outgoing) side_top else thread_bubble_radius,
        bottomEnd = if (is_outgoing) side_bottom else thread_bubble_radius,
        bottomStart = if (is_outgoing) thread_bubble_radius else side_bottom,
    )
}

private fun Modifier.bubble_max_width(fraction: Float): Modifier = layout { measurable, constraints ->
    val limit = (constraints.maxWidth * fraction).roundToInt()
    val placeable = measurable.measure(constraints.copy(minWidth = minOf(constraints.minWidth, limit), maxWidth = limit))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

fun highlight_matches(body: String, query: String, background: Color, foreground: Color): AnnotatedString {
    if (query.isBlank()) return AnnotatedString(body)
    return buildAnnotatedString {
        var cursor = 0
        while (cursor < body.length) {
            val found = body.indexOf(query, cursor, ignoreCase = true)
            if (found < 0) {
                append(body.substring(cursor))
                break
            }
            append(body.substring(cursor, found))
            withStyle(SpanStyle(background = background, color = foreground, fontWeight = FontWeight.SemiBold)) {
                append(body.substring(found, found + query.length))
            }
            cursor = found + query.length
        }
    }
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
fun thread_message_row(
    message: Message,
    position: thread_group_position,
    status: bubble_status,
    outgoing_color: Color,
    incoming_color: Color,
    time_label: String,
    status_label: String?,
    expanded: Boolean,
    show_status: Boolean,
    show_time: Boolean,
    on_click: () -> Unit,
    on_long_click: () -> Unit,
    on_retry: () -> Unit,
    modifier: Modifier = Modifier,
    retry_label: String = "",
    otp_code: String? = null,
    copy_code_label: String = "",
    on_copy_code: () -> Unit = {},
    search_query: String = "",
    attachment_label: String = "",
    on_open_attachment: (Attachment) -> Unit = {},
    downloading: Boolean = false,
    on_download: () -> Unit = {},
    download_label: String = "",
    downloading_label: String = "",
    download_failed: Boolean = false,
    download_settings_label: String? = null,
    on_download_settings: () -> Unit = {},
    play_label: String = "",
    pause_label: String = "",
    voice_label: String = "",
    video_label: String = "",
    meta_color: Color? = null,
    links: List<thread_link> = emptyList(),
    on_link_click: (thread_link) -> Unit = {},
    selection_mode: Boolean = false,
    selected: Boolean = false,
    reactions: List<ReactionBadge> = emptyList(),
    reaction_pill_color: Color? = null,
    on_reaction_click: ((String) -> Unit)? = null,
    album: List<Attachment>? = null,
    voice_content: (@Composable (Attachment, Color, Color) -> Unit)? = null,
    link_preview_content: (@Composable (Color, Color) -> Unit)? = null,
    text_scale: Float = 1f,
    pending_progress: (() -> Float)? = null,
) {
    val colors = local_aster_colors.current
    val reduce_motion = aster_reduce_motion()
    val is_outgoing = message.is_outgoing
    val shape = remember(is_outgoing, position) { bubble_shape(is_outgoing, position) }
    val images = remember(message.attachments, album) { album ?: message.attachments.filter { is_media_attachment(it) } }
    val audio = remember(message.attachments) { message.attachments.filter { it.content_type.startsWith("audio/") } }
    val files = remember(message.attachments) {
        message.attachments.filter { !is_media_attachment(it) && !it.content_type.startsWith("audio/") && it.text == null }
    }
    val has_text = message.body.isNotBlank()
    val emoji_only = remember(message.body, images, audio, files) {
        has_text && images.isEmpty() && audio.isEmpty() && files.isEmpty() && is_emoji_only(message.body)
    }
    val bubble_color = if (is_outgoing) outgoing_color else incoming_color
    val text_color = remember(bubble_color) { thread_on_bubble_color(bubble_color) }
    val show_bubble = has_text && !emoji_only || audio.isNotEmpty() || files.isNotEmpty() || message.needs_download
    val failed = status == bubble_status.failed
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press_scale = remember_press_scale(interaction, bubble_pressed_scale)
    val fill = animateColorAsState(
        targetValue = when {
            selected -> lerp(bubble_color, text_color, bubble_selected_mix)
            pressed -> lerp(bubble_color, text_color, bubble_pressed_mix)
            else -> bubble_color
        },
        animationSpec = if (reduce_motion) snap() else thread_motion.swap(),
        label = "bubble_fill",
    )
    val select_shift = animateFloatAsState(
        targetValue = if (selection_mode && !is_outgoing) 1f else 0f,
        animationSpec = if (reduce_motion) snap() else thread_motion.size(),
        label = "bubble_select_shift",
    )
    val density = LocalDensity.current
    val shift_px = with(density) { select_gutter.toPx() }
    val click = { if (failed && !selection_mode) on_retry() else on_click() }
    val bubble_alpha = animateFloatAsState(
        targetValue = if (pending_progress != null) queued_alpha else 1f,
        animationSpec = if (reduce_motion) snap() else tween(meta_swap_ms),
        label = "bubble_queued_alpha",
    )

    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = select_shift.value * shift_px },
            horizontalAlignment = if (is_outgoing) Alignment.End else Alignment.Start,
        ) {
            if (images.isNotEmpty()) {
                thread_media_grid(
                    items = images,
                    is_outgoing = is_outgoing,
                    image_label = attachment_label,
                    video_label = video_label,
                    play_label = play_label,
                    on_click = { attachment -> if (selection_mode) on_click() else on_open_attachment(attachment) },
                    on_long_click = on_long_click,
                    selected = selected,
                    modifier = Modifier.padding(bottom = if (show_bubble || emoji_only) 2.dp else 0.dp),
                )
            }
            if (emoji_only) {
                Text(
                    text = remember(message.body) { emoji_display_text(message.body) },
                    fontSize = 44.sp,
                    lineHeight = 52.sp,
                    maxLines = emoji_only_max,
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = press_scale.value
                            scaleY = press_scale.value
                            alpha = bubble_alpha.value
                        }
                        .clip(RoundedCornerShape(thread_bubble_radius))
                        .drawBehind { if (selected) drawRect(fill.value) }
                        .combinedClickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Button,
                            onClick = click,
                            onLongClick = on_long_click,
                            hapticFeedbackEnabled = false,
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            } else if (show_bubble) {
                Column(
                    modifier = Modifier
                        .bubble_max_width(bubble_width_fraction)
                        .graphicsLayer {
                            scaleX = press_scale.value
                            scaleY = press_scale.value
                            alpha = bubble_alpha.value
                        }
                        .clip(shape)
                        .drawBehind { drawRect(fill.value) }
                        .combinedClickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Button,
                            onClick = click,
                            onLongClick = on_long_click,
                            hapticFeedbackEnabled = false,
                        )
                        .defaultMinSize(minHeight = bubble_min_height),
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (message.needs_download) {
                        download_row(text_color, downloading, download_failed, if (downloading) downloading_label else download_label, on_download)
                        if (download_failed && !downloading && download_settings_label != null) {
                            download_settings_row(text_color, download_settings_label, on_download_settings)
                        }
                    }
                    if (voice_content != null) {
                        audio.forEach { attachment -> voice_content(attachment, bubble_color, text_color) }
                    }
                    files.forEach { attachment ->
                        thread_file_attachment(
                            attachment = attachment,
                            accent = text_color,
                            on_accent = bubble_color,
                            text_color = text_color,
                            fallback_label = attachment_label,
                            on_click = { if (selection_mode) on_click() else on_open_attachment(attachment) },
                        )
                    }
                    if (has_text) {
                        val active_links = if (selection_mode) emptyList() else links
                        val base = remember(message.body, search_query, colors.warning) {
                            highlight_matches(neutralize_bidi(bubble_display_text(message.body)), search_query, colors.warning, Color.Black)
                        }
                        val styled = remember(base, active_links, text_color) { with_link_styles(base, active_links, text_color) }
                        var text_layout by remember(message.id) { mutableStateOf<TextLayoutResult?>(null) }
                        Text(
                            text = styled,
                            color = text_color,
                            fontSize = bubble_text_size * text_scale,
                            lineHeight = bubble_line_height * text_scale,
                            fontFamily = thread_font_family,
                            fontWeight = FontWeight.Normal,
                            onTextLayout = { text_layout = it },
                            modifier = Modifier
                                .padding(horizontal = bubble_horizontal_padding, vertical = bubble_vertical_padding)
                                .then(
                                    if (active_links.isEmpty()) {
                                        Modifier
                                    } else {
                                        Modifier.pointerInput(active_links) {
                                            detectTapGestures(
                                                onLongPress = { on_long_click() },
                                                onTap = { point ->
                                                    val hit = text_layout?.let { thread_link_at(active_links, it.getOffsetForPosition(point)) }
                                                    when {
                                                        hit != null -> on_link_click(hit)
                                                        else -> click()
                                                    }
                                                },
                                            )
                                        }
                                    },
                                ),
                        )
                    }
                    if (link_preview_content != null && has_text) link_preview_content(bubble_color, text_color)
                }
            }
            reaction_pill(
                reactions = reactions,
                is_outgoing = is_outgoing,
                container = reaction_pill_color ?: colors.bg_elevated,
                content = colors.text_secondary,
                ring = bubble_color,
                on_click = { emoji -> if (on_reaction_click != null) on_reaction_click(emoji) else on_long_click() },
            )
            if (otp_code != null && !is_outgoing && !selection_mode) {
                Row(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(colors.accent_container)
                        .clickable(role = Role.Button, onClick = on_copy_code)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(imageVector = TablerIcons.Copy, contentDescription = null, tint = colors.on_accent_container, modifier = Modifier.size(18.dp))
                    Text(
                        text = copy_code_label,
                        color = colors.on_accent_container,
                        fontSize = 14.sp,
                        fontFamily = thread_font_family,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
            val show_meta = failed || expanded || show_time || (show_status && status_label != null)
            AnimatedVisibility(
                visible = show_meta,
                enter = if (reduce_motion) EnterTransition.None else fadeIn(thread_motion.enter()) + expandVertically(thread_motion.size(), expandFrom = Alignment.Top, clip = false),
                exit = if (reduce_motion) ExitTransition.None else fadeOut(thread_motion.exit()) + shrinkVertically(thread_motion.size(), shrinkTowards = Alignment.Top, clip = false),
            ) {
                val sending = is_outgoing && status == bubble_status.sending
                val meta = when {
                    failed -> meta_state(meta_kind.failed, retry_label)
                    sending && status_label != null && (expanded || show_status) -> meta_state(meta_kind.sending, status_label)
                    else -> meta_state(
                        meta_kind.text,
                        buildList {
                            if (expanded || show_time) add(time_label)
                            if (is_outgoing && status_label != null && (expanded || show_status)) add(status_label)
                        }.filter { it.isNotBlank() }.joinToString(meta_separator),
                    )
                }
                val edge = if (is_outgoing) Alignment.CenterEnd else Alignment.CenterStart
                val meta_tint = meta_color ?: colors.text_tertiary
                AnimatedContent(
                    targetState = meta,
                    transitionSpec = {
                        if (reduce_motion) {
                            (fadeIn(snap()) togetherWith fadeOut(snap())) using SizeTransform(clip = false) { _, _ -> snap() }
                        } else {
                            (fadeIn(tween(meta_swap_ms)) togetherWith fadeOut(tween(meta_swap_ms))) using SizeTransform(clip = false) { _, _ -> snap() }
                        }
                    },
                    contentAlignment = edge,
                    modifier = Modifier
                        .padding(top = meta_gap)
                        .height(meta_line_height),
                    label = "bubble_meta",
                ) { shown ->
                    Box(Modifier.height(meta_line_height), contentAlignment = edge) {
                        when (shown.kind) {
                            meta_kind.failed -> failed_meta_row(label = shown.text, on_retry = on_retry)
                            meta_kind.sending -> Row(
                                modifier = Modifier.padding(horizontal = meta_inset),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(sending_ring_gap),
                            ) {
                                sending_ring(tint = meta_tint, progress = pending_progress, reduce_motion = reduce_motion)
                                meta_line_text(shown.text, meta_tint)
                            }
                            meta_kind.text -> meta_line_text(shown.text, meta_tint, Modifier.padding(horizontal = meta_inset))
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = selection_mode,
            modifier = Modifier.align(Alignment.CenterStart),
            enter = if (reduce_motion) fadeIn(snap()) else scaleIn(thread_motion.enter(), initialScale = 0.6f) + fadeIn(thread_motion.enter()),
            exit = if (reduce_motion) fadeOut(snap()) else scaleOut(thread_motion.exit(), targetScale = 0.6f) + fadeOut(thread_motion.exit()),
        ) {
            selection_check(selected = selected, accent = colors.accent_blue, on_accent = colors.on_accent, ring = colors.text_tertiary)
        }
    }
}

@Composable
private fun selection_check(selected: Boolean, accent: Color, on_accent: Color, ring: Color) {
    val reduce_motion = aster_reduce_motion()
    val fill = animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (reduce_motion) snap() else thread_motion.swap(),
        label = "select_check_fill",
    )
    Box(
        modifier = Modifier
            .padding(start = 4.dp)
            .size(24.dp)
            .drawBehind {
                val stroke = 2.dp.toPx()
                drawCircle(color = ring, radius = size.minDimension / 2f - stroke / 2f, style = Stroke(width = stroke))
                val progress = fill.value
                if (progress > 0f) drawCircle(color = accent, radius = size.minDimension / 2f * progress)
            },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(imageVector = TablerIcons.Check, contentDescription = null, tint = on_accent, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun reaction_pill(
    reactions: List<ReactionBadge>,
    is_outgoing: Boolean,
    container: Color,
    content: Color,
    ring: Color,
    on_click: (String) -> Unit,
) {
    val reduce_motion = aster_reduce_motion()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var shown by remember { mutableStateOf(reactions) }
    val scale = remember { Animatable(if (reactions.isEmpty()) 0f else 1f) }
    val motion_progress = remember { Animatable(1f) }
    var motion_emoji by remember { mutableStateOf<String?>(null) }
    val signature = remember(reactions) { reactions.joinToString("|") { "${it.emoji}:${it.count}:${it.from_me}" } }
    val first_signature = remember { signature }
    LaunchedEffect(signature) {
        if (signature == first_signature) return@LaunchedEffect
        if (reactions.isEmpty()) {
            motion_emoji = null
            if (reduce_motion) scale.snapTo(0f) else scale.animateTo(0f, tween(reaction_exit_ms, easing = FastOutLinearInEasing))
            shown = reactions
            return@LaunchedEffect
        }
        val was_empty = shown.isEmpty() || scale.value < 0.05f
        val landed = reaction_landed(previous = shown, next = reactions)
        val visible = landed != null && reactions.take(reaction_emoji_max).any { it.emoji == landed }
        shown = reactions
        if (reduce_motion) {
            motion_emoji = null
            motion_progress.snapTo(1f)
            scale.snapTo(1f)
            return@LaunchedEffect
        }
        if (was_empty) {
            scale.snapTo(reaction_enter_from)
            launch { scale.animateTo(1f, thread_motion.enter()) }
        } else if (landed != null && !visible) {
            scale.snapTo(reaction_bump_from)
            launch { scale.animateTo(1f, thread_motion.swap()) }
        }
        if (landed == null || !visible) {
            motion_emoji = null
            return@LaunchedEffect
        }
        val motion = reaction_motion_for(landed)
        motion_emoji = landed
        motion_progress.snapTo(0f)
        motion_progress.animateTo(1f, tween(reaction_motion_ms(motion), easing = LinearEasing))
        motion_emoji = null
    }
    if (shown.isEmpty()) return
    val total = shown.sumOf { it.count }
    val own = shown.firstOrNull { it.from_me }
    val mine = own != null
    val chip_fill = if (mine) lerp(container, ring, reaction_mine_mix) else container
    Box(
        modifier = Modifier
            .padding(horizontal = 10.dp)
            .overlap_top(reaction_overlap)
            .graphicsLayer {
                val value = scale.value
                scaleX = value
                scaleY = value
                alpha = value.coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(if (is_outgoing != rtl) 1f else 0f, 0.5f)
            },
    ) {
        Row(
            modifier = Modifier
                .drawBehind {
                    val outer = size.height / 2f
                    drawRoundRect(color = chip_fill, cornerRadius = CornerRadius(outer, outer))
                }
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                shown.take(reaction_emoji_max).forEach { badge ->
                    key(badge.emoji) {
                        reaction_glyph(
                            emoji = badge.emoji,
                            animating = motion_emoji == badge.emoji,
                            progress = { motion_progress.value },
                        )
                    }
                }
            }
            if (total > 1) {
                Text(
                    text = total.toString(),
                    color = content,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontFamily = thread_font_family,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = { on_click(own?.emoji ?: shown.first().emoji) }),
        )
    }
}

@Composable
private fun reaction_glyph(emoji: String, animating: Boolean, progress: () -> Float) {
    val motion = remember(emoji) { reaction_motion_for(emoji) }
    val measurer = rememberTextMeasurer()
    val floater = remember(emoji, measurer, motion) {
        if (motion == reaction_motion.heart) measurer.measure(emoji, TextStyle(fontSize = reaction_floater_size)) else null
    }
    Text(
        text = emoji,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        modifier = Modifier
            .drawWithContent {
                drawContent()
                if (animating && floater != null) draw_heart_floaters(floater, progress())
            }
            .graphicsLayer {
                if (animating) apply_reaction_pose(motion, progress())
            },
    )
}

private enum class reaction_motion { heart, laugh, thumbs, wow, sad, fire, angry, pop }

private val reaction_heart_emojis = setOf(
    "❤", "♥", "🧡", "💛", "💚", "💙", "💜",
    "🖤", "🤍", "🤎", "💕", "💖", "💗",
    "💓", "💞", "😍", "🥰", "😘",
)
private val reaction_laugh_emojis = setOf(
    "😂", "🤣", "😆", "😄", "😁", "😀", "😃",
)
private val reaction_thumbs_emojis = setOf("👍", "👌", "👏", "🙌")
private val reaction_wow_emojis = setOf(
    "😮", "😯", "😲", "😱", "🤯", "😳",
)
private val reaction_sad_emojis = setOf(
    "😢", "😭", "😞", "😔", "🥲", "😥", "😿",
)
private val reaction_fire_emojis = setOf("🔥", "✨", "💯")
private val reaction_angry_emojis = setOf("😡", "😠", "🤬")

private fun reaction_base_emoji(emoji: String): String = buildString {
    var index = 0
    while (index < emoji.length) {
        val point = Character.codePointAt(emoji, index)
        if (point != 0xFE0F && point !in 0x1F3FB..0x1F3FF) appendCodePoint(point)
        index += Character.charCount(point)
    }
}

private fun reaction_motion_for(emoji: String): reaction_motion = when (reaction_base_emoji(emoji)) {
    in reaction_heart_emojis -> reaction_motion.heart
    in reaction_laugh_emojis -> reaction_motion.laugh
    in reaction_thumbs_emojis -> reaction_motion.thumbs
    in reaction_wow_emojis -> reaction_motion.wow
    in reaction_sad_emojis -> reaction_motion.sad
    in reaction_fire_emojis -> reaction_motion.fire
    in reaction_angry_emojis -> reaction_motion.angry
    else -> reaction_motion.pop
}

private fun reaction_motion_ms(motion: reaction_motion): Int = when (motion) {
    reaction_motion.heart -> 320
    reaction_motion.laugh -> 300
    reaction_motion.thumbs -> 280
    reaction_motion.wow -> 260
    reaction_motion.sad -> 300
    reaction_motion.fire -> 300
    reaction_motion.angry -> 260
    reaction_motion.pop -> 220
}

private fun reaction_landed(previous: List<ReactionBadge>, next: List<ReactionBadge>): String? {
    val mine = next.firstOrNull { badge -> badge.from_me && previous.none { it.emoji == badge.emoji && it.from_me } }
    if (mine != null) return mine.emoji
    return next.firstOrNull { badge ->
        val before = previous.firstOrNull { it.emoji == badge.emoji }
        before == null || before.count < badge.count
    }?.emoji
}

private fun reaction_keys(t: Float, stops: FloatArray, values: FloatArray): Float {
    if (t <= stops.first()) return values.first()
    for (index in 1 until stops.size) {
        if (t <= stops[index]) {
            val span = stops[index] - stops[index - 1]
            val local = if (span <= 0f) 1f else (t - stops[index - 1]) / span
            val eased = FastOutSlowInEasing.transform(local.coerceIn(0f, 1f))
            return values[index - 1] + (values[index] - values[index - 1]) * eased
        }
    }
    return values.last()
}

private fun GraphicsLayerScope.apply_reaction_pose(motion: reaction_motion, t: Float) {
    val unit = 1.dp.toPx()
    val decay = 1f - t
    val turn = PI.toFloat()
    when (motion) {
        reaction_motion.heart -> {
            val s = reaction_keys(t, floatArrayOf(0f, 0.32f, 0.55f, 0.78f, 1f), floatArrayOf(0.6f, 1.25f, 0.94f, 1.08f, 1f))
            scaleX = s
            scaleY = s
        }
        reaction_motion.laugh -> {
            val s = reaction_keys(t, floatArrayOf(0f, 0.3f, 1f), floatArrayOf(0.7f, 1.15f, 1f))
            scaleX = s
            scaleY = s
            rotationZ = 14f * sin(t * turn * 4f) * decay
            translationY = -4f * unit * abs(sin(t * turn * 3f)) * decay
        }
        reaction_motion.thumbs -> {
            val s = reaction_keys(t, floatArrayOf(0f, 0.4f, 1f), floatArrayOf(0.6f, 1.15f, 1f))
            scaleX = s
            scaleY = s
            rotationZ = reaction_keys(t, floatArrayOf(0f, 0.4f, 0.75f, 1f), floatArrayOf(-20f, 8f, -2f, 0f))
            translationY = unit * reaction_keys(t, floatArrayOf(0f, 0.4f, 0.7f, 1f), floatArrayOf(4f, -7f, 1f, 0f))
            transformOrigin = TransformOrigin(0.5f, 1f)
        }
        reaction_motion.wow -> {
            val s = reaction_keys(t, floatArrayOf(0f, 0.45f, 0.75f, 1f), floatArrayOf(0.4f, 1.32f, 0.94f, 1f))
            scaleX = s
            scaleY = s
        }
        reaction_motion.sad -> {
            translationY = unit * reaction_keys(t, floatArrayOf(0f, 0.55f, 0.78f, 1f), floatArrayOf(-9f, 1.5f, -0.8f, 0f))
            alpha = reaction_keys(t, floatArrayOf(0f, 0.3f), floatArrayOf(0f, 1f))
            val s = reaction_keys(t, floatArrayOf(0f, 0.55f, 1f), floatArrayOf(0.85f, 1f, 1f))
            scaleX = s
            scaleY = s
        }
        reaction_motion.fire -> {
            val stops = floatArrayOf(0f, 0.2f, 0.4f, 0.6f, 0.8f, 1f)
            scaleX = reaction_keys(t, stops, floatArrayOf(0.6f, 1.12f, 0.96f, 1.08f, 0.99f, 1f))
            scaleY = reaction_keys(t, stops, floatArrayOf(0.6f, 1.24f, 0.92f, 1.14f, 0.98f, 1f))
            transformOrigin = TransformOrigin(0.5f, 1f)
        }
        reaction_motion.angry -> {
            val s = reaction_keys(t, floatArrayOf(0f, 0.25f, 1f), floatArrayOf(0.7f, 1.15f, 1f))
            scaleX = s
            scaleY = s
            translationX = 3f * unit * sin(t * turn * 6f) * decay
        }
        reaction_motion.pop -> {
            val s = reaction_keys(t, floatArrayOf(0f, 0.45f, 0.75f, 1f), floatArrayOf(0.6f, 1.15f, 0.97f, 1f))
            scaleX = s
            scaleY = s
        }
    }
}

private fun DrawScope.draw_heart_floaters(floater: TextLayoutResult, t: Float) {
    val unit = 1.dp.toPx()
    val w = floater.size.width.toFloat()
    val h = floater.size.height.toFloat()
    val origin_x = size.width / 2f
    val origin_y = size.height / 2f
    val rise_px = reaction_floater_rise.toPx()
    val turn = PI.toFloat()
    reaction_floater_paths.forEachIndexed { index, drift ->
        val start = 0.12f + 0.12f * index
        val q = ((t - start) / reaction_floater_life).coerceIn(0f, 1f)
        if (q <= 0f || q >= 1f) return@forEachIndexed
        val rise = FastOutSlowInEasing.transform(q)
        val x = origin_x + drift * unit + sin(q * turn * 2f) * 2f * unit
        val y = origin_y - rise * rise_px
        val fade = if (q < 0.2f) q / 0.2f else 1f - (q - 0.2f) / 0.8f
        val grow = 0.7f + 0.3f * rise
        scale(grow, Offset(x, y)) {
            drawText(floater, topLeft = Offset(x - w / 2f, y - h / 2f), alpha = fade.coerceIn(0f, 1f))
        }
    }
}

private fun Modifier.overlap_top(amount: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val shift = amount.roundToPx().coerceAtMost(placeable.height)
    layout(placeable.width, placeable.height - shift) { placeable.place(0, -shift) }
}

@Composable
private fun meta_line_text(text: String, tint: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = tint,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFamily = thread_font_family,
        fontWeight = FontWeight.Normal,
        maxLines = 1,
        modifier = modifier,
    )
}

@Composable
private fun failed_meta_row(label: String, on_retry: () -> Unit) {
    val colors = local_aster_colors.current
    Row(
        modifier = Modifier
            .clip(SquircleShape(10.dp))
            .clickable(role = Role.Button, onClick = on_retry)
            .padding(horizontal = meta_inset, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = TablerIcons.AlertCircle, contentDescription = null, tint = colors.danger, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            color = colors.danger,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFamily = thread_font_family,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun download_row(accent: Color, downloading: Boolean, failed: Boolean, label: String, on_click: () -> Unit) {
    Row(
        modifier = Modifier
            .clickable(enabled = !downloading, onClick = on_click)
            .padding(horizontal = bubble_horizontal_padding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (downloading) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = accent)
        } else {
            val icon = if (failed) TablerIcons.Refresh else TablerIcons.Download
            Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(text = label, color = accent, fontSize = 14.sp, fontFamily = thread_font_family, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun download_settings_row(accent: Color, label: String, on_click: () -> Unit) {
    Row(
        modifier = Modifier
            .clickable(role = Role.Button, onClick = on_click)
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = bubble_horizontal_padding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = TablerIcons.Settings, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text = label, color = accent, fontSize = 14.sp, fontFamily = thread_font_family, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline)
    }
}

@Composable
fun thread_day_label(label: String, modifier: Modifier = Modifier, pill_color: Color? = null, on_pill_color: Color? = null) {
    val colors = local_aster_colors.current
    Box(
        modifier = modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = on_pill_color ?: colors.text_tertiary,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFamily = thread_font_family,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp,
            textAlign = TextAlign.Center,
            modifier = if (pill_color == null) {
                Modifier
            } else {
                Modifier
                    .clip(CircleShape)
                    .background(pill_color)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            },
        )
    }
}

@Composable
fun thread_jump_to_bottom(
    visible: Boolean,
    unseen: Int,
    content_description: String,
    on_click: () -> Unit,
    modifier: Modifier = Modifier,
    container_color: Color? = null,
    content_color: Color? = null,
) {
    val colors = local_aster_colors.current
    val reduce_motion = aster_reduce_motion()
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val overflow_label = resources.getString(R.string.thread_unseen_overflow)
    val badge_label = remember(unseen, locale) {
        if (unseen > unseen_badge_max) overflow_label else NumberFormat.getIntegerInstance(locale).format(unseen)
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (reduce_motion) fadeIn(snap()) else scaleIn(thread_motion.enter(), initialScale = 0.8f) + fadeIn(thread_motion.enter()),
        exit = if (reduce_motion) fadeOut(snap()) else scaleOut(thread_motion.exit(), targetScale = 0.8f) + fadeOut(thread_motion.exit()),
    ) {
        Box(Modifier.padding(6.dp)) {
            Box(
                modifier = Modifier
                    .size(jump_button_size)
                    .shadow(jump_button_elevation, CircleShape)
                    .clip(CircleShape)
                    .background(container_color ?: colors.bg_elevated)
                    .clickable(role = Role.Button, onClick = on_click)
                    .semantics { contentDescription = content_description },
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = TablerIcons.ChevronDown, contentDescription = null, tint = content_color ?: colors.text_primary, modifier = Modifier.size(24.dp))
            }
            if (unseen > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .height(20.dp)
                        .widthIn(min = 20.dp)
                        .clip(CircleShape)
                        .background(colors.accent_blue)
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = badge_label,
                        color = colors.on_accent,
                        fontSize = 11.sp,
                        lineHeight = 12.sp,
                        fontFamily = thread_font_family,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
