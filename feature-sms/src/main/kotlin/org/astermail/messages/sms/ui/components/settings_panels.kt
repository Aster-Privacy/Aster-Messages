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
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronRight
import kotlin.math.roundToInt
import org.astermail.android.design.AsterColors
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterRadius
import org.astermail.android.design.AsterSemanticColors
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.AsterSwitch
import org.astermail.android.design.components.aster_menu_item
import org.astermail.android.design.components.aster_menu
import org.astermail.android.design.components.remember_press_scale
import org.astermail.android.design.feedback.AsterFeedback
import org.astermail.android.design.island_surface_color
import org.astermail.android.design.mirror_in_rtl
import org.astermail.android.design.bg_elevated

val settings_icon_size = 22.dp
val settings_icon_gap = 12.dp
val settings_text_inset: Dp = AsterSpacing.lg + settings_icon_size + settings_icon_gap
val settings_content_max_width = 640.dp

private val settings_row_min_height = 56.dp
val settings_card_margin = AsterSpacing.lg
val settings_card_shape = SquircleShape(AsterRadius.island)
val settings_header_inset = 20.dp
val settings_card_inner_padding = 4.dp
val settings_card_gap = 8.dp
private val settings_card_border = 1.dp
private val settings_card_slice_extend = 64.dp
private val settings_segment_shape = SquircleShape(10.dp)
private val settings_segment_thumb_shape = SquircleShape(8.dp)
private val settings_segment_height = 36.dp
private val settings_segment_padding = 3.dp
private val settings_chevron_size = 18.dp
private val settings_trailing_max_width = 148.dp
private val settings_select_pill_shape = SquircleShape(12.dp)
private const val settings_segment_press_scale = 0.96f
private const val settings_chevron_down = 90f
private const val settings_chevron_up = 270f

private fun settings_segment_thumb_color(colors: AsterSemanticColors): Color = colors.bg_elevated

fun settings_island_fill(colors: AsterSemanticColors): Color = island_surface_color(colors)

enum class settings_slice { single, first, middle, last }

enum class settings_account_slot { full, header, security, account }

val local_settings_account_slot = staticCompositionLocalOf { settings_account_slot.full }

fun settings_slice_for(index: Int, count: Int): settings_slice = when {
    count <= 1 -> settings_slice.single
    index == 0 -> settings_slice.first
    index == count - 1 -> settings_slice.last
    else -> settings_slice.middle
}

private val settings_slice.opens_top: Boolean get() = this == settings_slice.single || this == settings_slice.first
private val settings_slice.closes_bottom: Boolean get() = this == settings_slice.single || this == settings_slice.last

internal fun settings_slice_outline_rect(slice: settings_slice, size: Size, extend: Float): Rect {
    val top_extend = if (slice.opens_top) 0f else extend
    val bottom_extend = if (slice.closes_bottom) 0f else extend
    return Rect(0f, -top_extend, size.width, size.height + bottom_extend)
}

internal fun settings_slice_paint_rect(slice: settings_slice, size: Size, extend: Float): Rect =
    settings_slice_outline_rect(slice, size, extend).intersect(Rect(Offset.Zero, size))

fun Modifier.settings_card_slice(slice: settings_slice, fill: Color, stroke: Color): Modifier = this
    .padding(horizontal = settings_card_margin)
    .drawWithCache {
        val extend = settings_card_slice_extend.toPx()
        val outline_rect = settings_slice_outline_rect(slice, size, extend)
        val paint_rect = settings_slice_paint_rect(slice, size, extend)
        val outline = settings_card_shape.createOutline(outline_rect.size, layoutDirection, this)
        val path = Path().apply {
            addOutline(outline)
            translate(outline_rect.topLeft)
        }
        val stroke_width = settings_card_border.toPx() * 2f
        onDrawWithContent {
            clipRect(paint_rect.left, paint_rect.top, paint_rect.right, paint_rect.bottom) {
                clipPath(path) {
                    drawPath(path, fill)
                    this@onDrawWithContent.drawContent()
                    if (stroke.alpha > 0f) drawPath(path, stroke, style = Stroke(stroke_width))
                }
            }
        }
    }
    .padding(
        top = if (slice.opens_top) settings_card_inner_padding else 0.dp,
        bottom = if (slice.closes_bottom) settings_card_inner_padding else 0.dp,
    )

@Composable
fun settings_card_divider(modifier: Modifier = Modifier, inset: Dp = settings_text_inset) {
    Spacer(modifier = modifier.fillMaxWidth().padding(start = inset).height(0.dp))
}

@Composable
fun settings_card_item(
    slice: settings_slice,
    modifier: Modifier = Modifier,
    divider_inset: Dp = settings_text_inset,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AsterMaterial.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .settings_card_slice(slice, settings_island_fill(colors), Color.Transparent),
    ) {
        content()
        if (!slice.closes_bottom) settings_card_divider(inset = divider_inset)
    }
}

@Composable
fun settings_content_column(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = settings_content_max_width)
                .fillMaxWidth(),
            content = content,
        )
    }
}

@Composable
fun settings_section_label(text: String, modifier: Modifier = Modifier) {
    val colors = AsterMaterial.colors
    Text(
        text = text.uppercase(),
        color = colors.text_tertiary,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        modifier = modifier
            .semantics { heading() }
            .padding(
                start = settings_header_inset,
                end = settings_header_inset,
                top = AsterSpacing.xl,
                bottom = AsterSpacing.sm,
            ),
    )
}

@Composable
fun settings_panel(
    modifier: Modifier = Modifier,
    rows: List<@Composable () -> Unit>,
) {
    if (rows.isEmpty()) return
    val colors = AsterMaterial.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .settings_card_slice(settings_slice.single, settings_island_fill(colors), Color.Transparent),
    ) {
        rows.forEachIndexed { index, row ->
            row()
            if (index < rows.lastIndex) settings_card_divider()
        }
    }
}

@Composable
fun settings_expander_icon(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    content_description: String? = null,
) {
    val colors = AsterMaterial.colors
    val reduce_motion = aster_reduce_motion()
    val rotation = animateFloatAsState(
        targetValue = if (expanded) settings_chevron_up else settings_chevron_down,
        animationSpec = if (reduce_motion) snap() else tween(180),
        label = "settings_expander_icon",
    )
    Icon(
        imageVector = TablerIcons.ChevronRight,
        contentDescription = content_description,
        tint = colors.text_tertiary,
        modifier = modifier
            .size(settings_chevron_size)
            .graphicsLayer { rotationZ = rotation.value },
    )
}

@Composable
private fun settings_row_surface(
    title: String,
    modifier: Modifier,
    subtitle: String?,
    icon: ImageVector?,
    enabled: Boolean,
    show_chevron: Boolean,
    destructive: Boolean,
    leading: (@Composable () -> Unit)?,
    trailing: (@Composable () -> Unit)?,
    title_max_lines: Int = 1,
) {
    val colors = AsterMaterial.colors
    val danger_text = if (colors.is_dark) colors.danger else AsterColors.destructive
    val title_color = when {
        !enabled -> colors.text_muted
        destructive -> danger_text
        else -> colors.text_primary
    }
    val icon_tint = when {
        !enabled -> colors.text_muted
        destructive -> danger_text
        else -> colors.text_secondary
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = settings_row_min_height)
            .padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(settings_icon_gap))
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = icon_tint,
                modifier = Modifier.size(settings_icon_size),
            )
            Spacer(Modifier.width(settings_icon_gap))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = title_color,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = title_max_lines,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = if (enabled) colors.text_tertiary else colors.text_muted,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(AsterSpacing.md))
            trailing()
        }
        if (show_chevron) {
            Icon(
                imageVector = TablerIcons.ChevronRight,
                contentDescription = null,
                tint = colors.text_tertiary,
                modifier = Modifier.size(settings_chevron_size).mirror_in_rtl(),
            )
        }
    }
}

@Composable
fun settings_panel_row(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    on_click: (() -> Unit)? = null,
    enabled: Boolean = true,
    show_chevron: Boolean = on_click != null,
    destructive: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    title_max_lines: Int = 1,
) {
    val interaction = remember { MutableInteractionSource() }
    val click_modifier = if (on_click != null) {
        Modifier.clickable(
            interactionSource = interaction,
            indication = ripple(),
            enabled = enabled,
            role = Role.Button,
            onClick = on_click,
        )
    } else {
        Modifier
    }
    settings_row_surface(
        title = title,
        modifier = modifier.then(click_modifier),
        subtitle = subtitle,
        icon = icon,
        enabled = enabled,
        show_chevron = show_chevron,
        destructive = destructive,
        leading = leading,
        trailing = trailing,
        title_max_lines = title_max_lines,
    )
}

@Composable
fun settings_toggle_row(
    title: String,
    checked: Boolean,
    on_checked_change: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    show_icon: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val view = LocalView.current
    settings_row_surface(
        title = title,
        modifier = modifier.toggleable(
            value = checked,
            interactionSource = interaction,
            indication = ripple(),
            enabled = enabled,
            role = Role.Switch,
            onValueChange = { value ->
                AsterFeedback.tap(view)
                on_checked_change(value)
            },
        ),
        subtitle = subtitle,
        icon = if (show_icon) icon else null,
        enabled = enabled,
        show_chevron = false,
        destructive = false,
        leading = null,
        title_max_lines = Int.MAX_VALUE,
        trailing = { AsterSwitch(checked = checked, onCheckedChange = null, enabled = enabled) },
    )
}

@Composable
fun settings_trailing_text(value: String, modifier: Modifier = Modifier) {
    val colors = AsterMaterial.colors
    Text(
        text = value,
        color = colors.text_tertiary,
        fontSize = 14.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.widthIn(max = settings_trailing_max_width),
    )
}

@Composable
fun settings_footnote(text: String, modifier: Modifier = Modifier) {
    val colors = AsterMaterial.colors
    Text(
        text = text,
        color = colors.text_tertiary,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        modifier = modifier.padding(
            start = settings_header_inset,
            end = settings_header_inset,
            top = AsterSpacing.sm,
        ),
    )
}

@Composable
fun settings_value_label(
    value: String,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    show_chevron: Boolean = true,
    enabled: Boolean = true,
) {
    val colors = AsterMaterial.colors
    val reduce_motion = aster_reduce_motion()
    Row(
        modifier = modifier.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(
            targetState = value,
            transitionSpec = {
                if (reduce_motion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    fadeIn(animationSpec = tween(150)) togetherWith fadeOut(animationSpec = tween(120)) using SizeTransform(clip = false) { _, _ -> snap() }
                }
            },
            label = "settings_value_label",
        ) { shown ->
            Text(
                text = shown,
                color = if (enabled) colors.text_secondary else colors.text_muted,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (show_chevron) {
            Spacer(Modifier.width(AsterSpacing.xs))
            settings_expander_icon(expanded = expanded)
        }
    }
}

@Composable
fun <T> settings_choice_row(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    on_select: (T) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val value = options.firstOrNull { it.first == selected }?.second
        ?: options.firstOrNull()?.second.orEmpty()
    var expanded by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val view = LocalView.current
    settings_row_surface(
        title = title,
        modifier = modifier.clickable(
            interactionSource = interaction,
            indication = ripple(),
            enabled = enabled,
            role = Role.DropdownList,
            onClick = {
                AsterFeedback.tap(view)
                expanded = true
            },
        ),
        subtitle = subtitle,
        icon = icon,
        enabled = enabled,
        show_chevron = false,
        destructive = false,
        leading = null,
        title_max_lines = 2,
        trailing = {
            settings_select_pill(
                value = value,
                options = options,
                selected = selected,
                on_select = on_select,
                expanded = expanded,
                on_dismiss = { expanded = false },
                enabled = enabled,
            )
        },
    )
}

@Composable
fun <T> settings_select_pill(
    value: String,
    options: List<Pair<T, String>>,
    selected: T,
    on_select: (T) -> Unit,
    expanded: Boolean,
    on_dismiss: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = AsterMaterial.colors
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .clip(settings_select_pill_shape)
                .background(colors.input_bg)
                .border(1.dp, colors.input_border, settings_select_pill_shape)
                .padding(
                    start = AsterSpacing.md,
                    end = AsterSpacing.sm,
                    top = AsterSpacing.sm,
                    bottom = AsterSpacing.sm,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = value,
                color = if (enabled) colors.text_primary else colors.text_muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = settings_trailing_max_width),
            )
            Spacer(Modifier.width(AsterSpacing.xs))
            Icon(
                imageVector = TablerIcons.ChevronDown,
                contentDescription = null,
                tint = colors.text_muted,
                modifier = Modifier.size(16.dp),
            )
        }
        aster_menu(
            expanded = expanded,
            on_dismiss = on_dismiss,
        ) {
            options.forEach { (option, label) ->
                aster_menu_item(
                    label = label,
                    selected = option == selected,
                    on_click = {
                        on_dismiss()
                        on_select(option)
                    },
                )
            }
        }
    }
}

@Composable
fun <T> settings_segmented_row(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    on_select: (T) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val colors = AsterMaterial.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = AsterSpacing.lg,
                end = AsterSpacing.lg,
                top = AsterSpacing.md,
                bottom = AsterSpacing.md,
            ),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.text_secondary,
                    modifier = Modifier.size(settings_icon_size),
                )
            } else {
                Spacer(Modifier.width(settings_icon_size))
            }
            Spacer(Modifier.width(settings_icon_gap))
            Text(
                text = title,
                color = colors.text_primary,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(AsterSpacing.sm))
        settings_segmented_control(
            options = options,
            selected = selected,
            on_select = on_select,
            modifier = Modifier.padding(start = settings_icon_size + settings_icon_gap),
        )
    }
}

@Composable
fun <T> settings_segmented_control(
    options: List<Pair<T, String>>,
    selected: T,
    on_select: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AsterMaterial.colors
    val reduce_motion = aster_reduce_motion()
    val density = LocalDensity.current
    val selected_index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val thumb_index = animateFloatAsState(
        targetValue = selected_index.toFloat(),
        animationSpec = if (reduce_motion) snap() else tween(200),
        label = "settings_segment_thumb",
    )
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(settings_segment_shape)
            .background(colors.bg_primary)
            .padding(settings_segment_padding),
    ) {
        val option_width = (maxWidth / options.size.coerceAtLeast(1)).coerceAtLeast(0.dp)
        val option_width_px = with(density) { option_width.toPx() }
        Box(
            modifier = Modifier
                .offset { IntOffset((option_width_px * thumb_index.value).roundToInt().coerceAtLeast(0), 0) }
                .width(option_width)
                .height(settings_segment_height)
                .clip(settings_segment_thumb_shape)
                .background(settings_segment_thumb_color(colors))
                .border(settings_card_border, colors.border_primary, settings_segment_thumb_shape),
        )
        Row(modifier = Modifier.fillMaxWidth().selectableGroup()) {
            options.forEach { (value, label) ->
                val is_selected = value == selected
                val interaction = remember { MutableInteractionSource() }
                val press_scale = remember_press_scale(interaction, settings_segment_press_scale)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(settings_segment_height)
                        .graphicsLayer {
                            scaleX = press_scale.value
                            scaleY = press_scale.value
                        }
                        .clip(settings_segment_thumb_shape)
                        .selectable(
                            selected = is_selected,
                            interactionSource = interaction,
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { on_select(value) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (is_selected) colors.text_primary else colors.text_tertiary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = AsterSpacing.xs),
                    )
                }
            }
        }
    }
}
