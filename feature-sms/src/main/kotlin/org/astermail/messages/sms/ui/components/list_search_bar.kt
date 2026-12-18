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
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Search
import compose.icons.tablericons.X
import kotlinx.coroutines.delay
import org.astermail.android.design.AsterDuration
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpring
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.remember_press_scale

private val search_field_height = 44.dp
private val field_icon = 18.dp
private val field_start = 14.dp
private val field_gap = 8.dp
private val chip_horizontal_padding = 14.dp
private val chip_count_gap = 6.dp
private val chip_clear_gap = 6.dp
private val chip_clear_icon = 14.dp
private val empty_glyph = 28.dp
private val empty_max_width = 280.dp
private val empty_button_height = 40.dp
private val empty_button_padding = 20.dp
private const val chip_pressed_scale = 0.95f
private const val button_pressed_scale = 0.96f
private const val count_slide_ms = 180
private const val count_arm_ms = 600L

@Composable
fun header_search_field(
    placeholder: String,
    on_click: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AsterMaterial.colors
    val reduce_motion = aster_reduce_motion()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val rest = search_field_bg_color(colors)
    val fill by animateColorAsState(
        targetValue = if (pressed) colors.bg_hover else rest,
        animationSpec = tween(if (reduce_motion) AsterDuration.instant else AsterDuration.short_2),
        label = "header_search_fill",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = search_field_height)
            .clip(CircleShape)
            .drawBehind { drawRect(fill) }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = placeholder,
                onClick = on_click,
            )
            .semantics { contentDescription = placeholder }
            .padding(start = field_start, end = field_start),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = TablerIcons.Search,
            contentDescription = null,
            tint = colors.text_tertiary,
            modifier = Modifier.size(field_icon),
        )
        Spacer(Modifier.width(field_gap))
        Text(
            text = placeholder,
            color = colors.text_muted,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun list_search_bar(
    query: String,
    on_query_change: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    clear_label: String = "",
    request_focus: Boolean = false,
    on_search: (String) -> Unit = {},
) {
    val colors = AsterMaterial.colors
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(request_focus) {
        if (request_focus) focus.requestFocus()
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(search_field_height)
            .clip(CircleShape)
            .background(search_field_bg_color(colors))
            .padding(start = field_start),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = TablerIcons.Search,
            contentDescription = null,
            tint = colors.text_tertiary,
            modifier = Modifier.size(field_icon),
        )
        Spacer(Modifier.width(field_gap))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    color = colors.text_muted,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = on_query_change,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    on_search(query)
                }),
                textStyle = TextStyle(color = colors.text_primary, fontSize = 16.sp, lineHeight = 22.sp),
                cursorBrush = SolidColor(colors.accent_blue),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus),
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = clear_label) { on_query_change("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = TablerIcons.X,
                    contentDescription = clear_label,
                    tint = colors.text_tertiary,
                    modifier = Modifier.size(field_icon),
                )
            }
        } else {
            Spacer(Modifier.width(field_start))
        }
    }
}

@Composable
fun inbox_filter_chip(
    label: String,
    active: Boolean,
    on_click: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int = 0,
    count_color: Color? = null,
    count_description: String? = null,
    clearable: Boolean = false,
    clear_label: String? = null,
) {
    val colors = AsterMaterial.colors
    val reduce_motion = aster_reduce_motion()
    val show_clear = active && clearable
    val spec: AnimationSpec<Color> = if (reduce_motion) tween(AsterDuration.instant) else AsterSpring.effects_default()
    val bg by animateColorAsState(if (active) colors.accent_blue else search_field_bg_color(colors), spec, label = "inbox_chip_bg")
    val fg by animateColorAsState(if (active) colors.on_accent else colors.text_primary, spec, label = "inbox_chip_fg")
    val count_fg by animateColorAsState(
        when {
            active -> colors.on_accent
            count_color != null -> count_color
            else -> colors.text_tertiary
        },
        spec,
        label = "inbox_chip_count",
    )
    val interaction = remember { MutableInteractionSource() }
    val press_scale = remember_press_scale(interaction, chip_pressed_scale)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = press_scale.value
                scaleY = press_scale.value
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .height(inbox_chip_height)
                .clip(CircleShape)
                .background(bg)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Tab,
                    onClickLabel = if (show_clear) clear_label else null,
                    onClick = on_click,
                )
                .semantics {
                    selected = active
                    if (count_description != null) contentDescription = count_description
                }
                .padding(horizontal = chip_horizontal_padding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = fg,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            var count_armed by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(count_arm_ms)
                count_armed = true
            }
            val count_motion = !reduce_motion && count_armed
            AnimatedVisibility(
                visible = count > 0,
                enter = if (count_motion) fadeIn(tween(count_slide_ms)) else EnterTransition.None,
                exit = if (count_motion) fadeOut(tween(count_slide_ms)) else ExitTransition.None,
            ) {
                Row {
                    Spacer(Modifier.width(chip_count_gap))
                    animated_count_text(
                        count = count,
                        color = count_fg,
                        weight = FontWeight.SemiBold,
                    )
                }
            }
            if (show_clear) {
                Spacer(Modifier.width(chip_clear_gap))
                Icon(
                    imageVector = TablerIcons.X,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(chip_clear_icon),
                )
            }
        }
    }
}

@Composable
fun animated_count_text(count: Int, color: Color, weight: FontWeight = FontWeight.Medium) {
    val reduce_motion = aster_reduce_motion()
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(count_arm_ms)
        armed = true
    }
    AnimatedContent(
        targetState = count,
        transitionSpec = {
            if (reduce_motion || !armed) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                val rising = targetState > initialState
                (
                    slideInVertically(tween(count_slide_ms)) { if (rising) it else -it } +
                        fadeIn(tween(count_slide_ms))
                    ) togetherWith (
                    slideOutVertically(tween(count_slide_ms)) { if (rising) -it else it } +
                        fadeOut(tween(count_slide_ms))
                    ) using SizeTransform(clip = true)
            }
        },
        label = "animated_count_text",
    ) { value ->
        Text(
            text = unread_badge_label(value),
            color = color,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = weight,
            maxLines = 1,
        )
    }
}

@Composable
fun inbox_empty_template(
    glyph: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    action_label: String? = null,
    on_action: (() -> Unit)? = null,
) {
    val colors = AsterMaterial.colors
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Icon(
            imageVector = glyph,
            contentDescription = null,
            tint = colors.text_tertiary,
            modifier = Modifier.size(empty_glyph),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            color = colors.text_primary,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = empty_max_width),
        )
        if (!body.isNullOrEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = body,
                color = colors.text_tertiary,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = empty_max_width),
            )
        }
        if (action_label != null && on_action != null) {
            Spacer(Modifier.height(20.dp))
            val interaction = remember { MutableInteractionSource() }
            val press_scale = remember_press_scale(interaction, button_pressed_scale)
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = press_scale.value
                        scaleY = press_scale.value
                    }
                    .height(empty_button_height)
                    .clip(CircleShape)
                    .background(colors.accent_blue)
                    .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = on_action)
                    .padding(horizontal = empty_button_padding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = action_label,
                    color = colors.on_accent,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}
