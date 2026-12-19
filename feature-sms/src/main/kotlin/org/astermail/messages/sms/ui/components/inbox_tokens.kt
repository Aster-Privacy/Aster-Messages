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

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import org.astermail.android.design.AsterSemanticColors
import org.astermail.android.design.island_surface_color

val inbox_card_horizontal_margin = 10.dp
val inbox_card_content_padding = 16.dp
val inbox_group_corner = 18.dp
val inbox_group_inner_corner = 6.dp
val inbox_group_split = 3.dp
val inbox_row_min_height = 72.dp
val inbox_row_vertical_padding = 8.dp
val inbox_avatar_size = 40.dp
val inbox_line_gap = 2.dp
val inbox_unread_dot = 7.dp
val inbox_unread_gutter = 16.dp
val inbox_row_end_padding = 16.dp
val inbox_avatar_text_gap = 12.dp
val inbox_hairline_inset = 80.dp
val inbox_hairline_thickness = 0.5.dp
val inbox_badge_min = 20.dp
val inbox_dock_height = 56.dp
val inbox_dock_compose = 56.dp
val inbox_dock_margin = 16.dp
val inbox_pin_avatar = 60.dp
val inbox_chip_height = 32.dp
val inbox_side_padding = 16.dp
val inbox_header_inset = 16.dp
val inbox_panel_corner = 26.dp
private const val inbox_panel_smoothing = 0.9f

class panel_top_shape(private val radius: Dp = inbox_panel_corner) : Shape {
    override fun equals(other: Any?): Boolean = other is panel_top_shape && other.radius == radius

    override fun hashCode(): Int = radius.hashCode()

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { radius.toPx() }.coerceAtMost(size.width / 2f)
        val edge = (r * (1f + inbox_panel_smoothing)).coerceAtMost(size.width / 2f)
        val control = edge * 0.45f
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(0f, edge)
            cubicTo(0f, control, control, 0f, edge, 0f)
            lineTo(w - edge, 0f)
            cubicTo(w - control, 0f, w, control, w, edge)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        return Outline.Generic(path)
    }
}

fun inbox_group_shape(is_first: Boolean, is_last: Boolean): RoundedCornerShape {
    val top = if (is_first) inbox_group_corner else inbox_group_inner_corner
    val bottom = if (is_last) inbox_group_corner else inbox_group_inner_corner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

fun conversation_card_padding(is_last: Boolean): PaddingValues = PaddingValues(
    start = inbox_card_horizontal_margin,
    end = inbox_card_horizontal_margin,
    bottom = if (is_last) 0.dp else inbox_group_split,
)

fun shift_lightness(base: Color, delta: Float, saturation_scale: Float = 1f): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(base.toArgb(), hsl)
    hsl[1] = (hsl[1] * saturation_scale).coerceIn(0f, 1f)
    hsl[2] = (hsl[2] + delta).coerceIn(0f, 1f)
    return Color(ColorUtils.HSLToColor(hsl))
}

fun inbox_card_color(colors: AsterSemanticColors): Color = island_surface_color(colors)

fun inbox_card_pressed_color(colors: AsterSemanticColors): Color =
    shift_lightness(colors.bg_primary, if (colors.is_dark) 0.085f else -0.08f)

fun search_field_bg_color(colors: AsterSemanticColors): Color =
    shift_lightness(colors.bg_primary, if (colors.is_dark) 0.09f else -0.10f, 1.15f)

fun incoming_bubble_color(colors: AsterSemanticColors): Color =
    shift_lightness(colors.bg_primary, if (colors.is_dark) 0.07f else -0.06f)

private const val read_title_fade = 0.34f
private const val read_snippet_fade = 0.56f
private const val unread_snippet_fade = 0.30f

private fun fade_toward_surface(colors: AsterSemanticColors, amount: Float): Color {
    val surface = if (colors.is_glass) colors.solid_bg else colors.bg_primary
    return androidx.compose.ui.graphics.lerp(colors.text_primary, surface.copy(alpha = 1f), amount)
}

fun inbox_title_color(colors: AsterSemanticColors, unread: Boolean): Color =
    if (unread) colors.text_primary else fade_toward_surface(colors, read_title_fade)

fun inbox_snippet_color(colors: AsterSemanticColors, unread: Boolean): Color =
    fade_toward_surface(colors, if (unread) unread_snippet_fade else read_snippet_fade)

fun inbox_time_color(colors: AsterSemanticColors, unread: Boolean): Color =
    if (unread) colors.accent_blue else fade_toward_surface(colors, read_snippet_fade)
