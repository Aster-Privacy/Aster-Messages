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

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import compose.icons.TablerIcons
import compose.icons.tablericons.CalendarTime
import compose.icons.tablericons.Camera
import compose.icons.tablericons.File
import compose.icons.tablericons.MapPin
import compose.icons.tablericons.Microphone
import compose.icons.tablericons.Photo
import compose.icons.tablericons.User
import org.astermail.android.design.AsterDuration
import org.astermail.android.design.AsterEasing
import org.astermail.android.design.AsterRadius
import org.astermail.android.design.AsterScale
import org.astermail.android.design.AsterSpacing
import org.astermail.android.design.SquircleShape
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.components.aster_menu_border_color
import org.astermail.android.design.components.aster_menu_surface_color
import org.astermail.android.design.local_aster_colors
import org.astermail.messages.sms.R
import org.astermail.messages.sms.ui.components.attachment_kind
import org.astermail.messages.sms.ui.components.thread_font_family

private val menu_shape = SquircleShape(16.dp)
private val item_shape = SquircleShape(AsterRadius.md)
private val menu_edge = AsterSpacing.island_gap
private val menu_gap = AsterSpacing.sm
private val menu_padding = 6.dp
private val menu_min_width = 220.dp
private val menu_max_width = 280.dp
private val menu_elevation = 18.dp
private val item_min_height = 48.dp
private val item_padding_h = 12.dp
private val item_icon_size = 20.dp
private val item_icon_gap = 14.dp
private val scrim_fade = 40.dp
private const val enter_ms = AsterDuration.short_4
private const val exit_ms = 150
private const val scrim_alpha_light = 0.16f
private const val scrim_alpha_dark = 0.34f

@Immutable
private data class attach_entry(
    val key: String,
    val kind: attachment_kind?,
    val label: Int,
    val icon: ImageVector?,
)

@Stable
private class attach_anchor {
    var bounds by mutableStateOf(IntRect.Zero)
}

private class attach_scrim_position(private val anchor: attach_anchor) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        if (anchor.bounds != anchorBounds) anchor.bounds = anchorBounds
        return IntOffset.Zero
    }
}

private class attach_menu_position(
    private val anchor: attach_anchor,
    private val edge_px: Int,
    private val gap_px: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        if (anchor.bounds != anchorBounds) anchor.bounds = anchorBounds
        val max_x = (windowSize.width - popupContentSize.width - edge_px).coerceAtLeast(edge_px)
        val raw_x = if (layoutDirection == LayoutDirection.Rtl) {
            anchorBounds.right - popupContentSize.width
        } else {
            anchorBounds.left
        }
        val x = raw_x.coerceIn(edge_px, max_x)
        val above = anchorBounds.top - popupContentSize.height - gap_px
        val y = if (above >= edge_px) {
            above
        } else {
            (anchorBounds.bottom + gap_px).coerceAtMost(windowSize.height - popupContentSize.height - edge_px)
        }
        return IntOffset(x, y.coerceAtLeast(0))
    }
}

@Composable
fun composer_attach_menu(
    open: Boolean,
    on_dismiss: () -> Unit,
    on_pick: (attachment_kind) -> Unit,
    on_gif: (() -> Unit)?,
    show_schedule: Boolean = true,
) {
    val colors = local_aster_colors.current
    val reduce_motion = aster_reduce_motion()
    val haptics = LocalHapticFeedback.current
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = open
    var consumed by remember { mutableStateOf(false) }
    LaunchedEffect(open) {
        if (open) {
            consumed = false
            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        }
    }
    if (!visible.currentState && !visible.targetState && visible.isIdle) return
    val latest_dismiss by rememberUpdatedState(on_dismiss)
    val latest_pick by rememberUpdatedState(on_pick)
    val latest_gif by rememberUpdatedState(on_gif)
    val entries = remember(show_schedule, on_gif != null) {
        buildList {
            add(attach_entry("camera", attachment_kind.camera, R.string.ui_attach_camera, TablerIcons.Camera))
            add(attach_entry("gallery", attachment_kind.gallery, R.string.ui_attach_gallery, TablerIcons.Photo))
            if (on_gif != null) add(attach_entry("gif", null, R.string.composer_gif_pick, null))
            add(attach_entry("voice", attachment_kind.voice, R.string.wire_attach_voice, TablerIcons.Microphone))
            add(attach_entry("location", attachment_kind.location, R.string.ui_attach_location, TablerIcons.MapPin))
            add(attach_entry("contact", attachment_kind.contact, R.string.ui_attach_contact, TablerIcons.User))
            add(attach_entry("files", attachment_kind.files, R.string.ui_attach_files, TablerIcons.File))
            if (show_schedule) add(attach_entry("schedule", attachment_kind.schedule, R.string.ui_attach_schedule, TablerIcons.CalendarTime))
        }
    }
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val anchor = remember { attach_anchor() }
    val scrim_provider = remember(anchor) { attach_scrim_position(anchor) }
    val edge_px = with(density) { menu_edge.roundToPx() }
    val gap_px = with(density) { menu_gap.roundToPx() }
    val menu_provider = remember(anchor, edge_px, gap_px) { attach_menu_position(anchor, edge_px, gap_px) }
    val transition = rememberTransition(visible, label = "attach_menu")
    val panel = transition.animateFloat(
        transitionSpec = {
            when {
                reduce_motion -> snap()
                targetState -> tween(enter_ms, easing = AsterEasing.menu_enter)
                else -> tween(exit_ms, easing = AsterEasing.menu_exit)
            }
        },
        label = "attach_menu_panel",
    ) { shown -> if (shown) 1f else 0f }
    val pane = stringResource(R.string.ui_attach)
    val surface = aster_menu_surface_color()
    val edge_color = aster_menu_border_color()
    val scrim_color = Color.Black.copy(alpha = if (colors.is_dark) scrim_alpha_dark else scrim_alpha_light)
    Popup(
        popupPositionProvider = scrim_provider,
        onDismissRequest = {},
        properties = PopupProperties(
            focusable = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            clippingEnabled = false,
        ),
    ) {
        attach_scrim(
            anchor = anchor,
            progress = { panel.value },
            color = scrim_color,
            fade = scrim_fade,
            on_tap = { latest_dismiss() },
        )
    }
    Popup(
        popupPositionProvider = menu_provider,
        onDismissRequest = { latest_dismiss() },
        properties = PopupProperties(focusable = true, dismissOnBackPress = true, dismissOnClickOutside = true),
    ) {
        Column(
            modifier = Modifier
                .graphicsLayer {
                    val t = panel.value
                    alpha = t
                    val s = AsterScale.menu_enter_from + (1f - AsterScale.menu_enter_from) * t
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 1f)
                }
                .shadow(
                    elevation = menu_elevation,
                    shape = menu_shape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.12f),
                    spotColor = Color.Black.copy(alpha = 0.2f),
                )
                .clip(menu_shape)
                .background(surface)
                .border(0.5.dp, edge_color, menu_shape)
                .widthIn(min = menu_min_width, max = menu_max_width)
                .semantics { paneTitle = pane }
                .padding(menu_padding),
        ) {
            entries.forEach { entry ->
                attach_item(
                    entry = entry,
                    on_click = {
                        if (!consumed && open) {
                            consumed = true
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            latest_dismiss()
                            val kind = entry.kind
                            if (kind == null) latest_gif?.invoke() else latest_pick(kind)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun attach_scrim(
    anchor: attach_anchor,
    progress: () -> Float,
    color: Color,
    fade: Dp,
    on_tap: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .layout { measurable, constraints ->
                val width = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
                val top = anchor.bounds.top.coerceAtLeast(0)
                val height = if (constraints.hasBoundedHeight) top.coerceAtMost(constraints.maxHeight) else top
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(width, height) { placeable.place(0, 0) }
            }
            .graphicsLayer { alpha = progress() }
            .drawBehind {
                val h = size.height
                if (h > 0f) {
                    val fade_px = fade.toPx().coerceAtMost(h)
                    val solid = ((h - fade_px) / h).coerceIn(0f, 1f)
                    drawRect(Brush.verticalGradient(0f to color, solid to color, 1f to Color.Transparent))
                }
            }
            .clickable(interactionSource = interaction, indication = null, onClick = on_tap),
    )
}

@Composable
private fun attach_item(
    entry: attach_entry,
    on_click: () -> Unit,
) {
    val colors = local_aster_colors.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(item_shape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true, color = colors.text_secondary),
                role = Role.Button,
                onClick = on_click,
            )
            .heightIn(min = item_min_height)
            .padding(horizontal = item_padding_h),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(item_icon_size), contentAlignment = Alignment.Center) {
            val icon = entry.icon
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, tint = colors.text_secondary, modifier = Modifier.size(item_icon_size))
            } else {
                Text(
                    text = stringResource(R.string.composer_gif),
                    color = colors.text_secondary,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = thread_font_family,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
        Spacer(Modifier.width(item_icon_gap))
        Text(
            text = stringResource(entry.label),
            color = colors.text_primary,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontFamily = thread_font_family,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 6.dp),
        )
    }
}
