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

package org.astermail.android.design

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import org.astermail.android.design.components.aster_menu
import org.astermail.android.design.components.aster_menu_border_color

private fun with_lightness(base: Color, lightness: Float, saturation: Float): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(base.copy(alpha = 1f).toArgb(), hsl)
    hsl[1] = saturation.coerceIn(0f, 1f)
    hsl[2] = lightness.coerceIn(0f, 1f)
    return Color(ColorUtils.HSLToColor(hsl))
}

private fun saturation_of(base: Color): Float {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(base.copy(alpha = 1f).toArgb(), hsl)
    return hsl[1]
}

fun container_tone(accent: Color, is_dark: Boolean): Color =
    with_lightness(accent, if (is_dark) 0.26f else 0.92f, saturation_of(accent) * if (is_dark) 0.7f else 0.9f)

fun on_container_tone(accent: Color, is_dark: Boolean): Color =
    with_lightness(accent, if (is_dark) 0.92f else 0.22f, saturation_of(accent) * 0.8f)

fun elevated_tone(bg: Color, is_dark: Boolean): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(bg.copy(alpha = 1f).toArgb(), hsl)
    return if (is_dark) with_lightness(bg, hsl[2] + 0.06f, hsl[1]) else Color(0xFFFFFFFF)
}

private const val unread_min_saturation = 0.35f
private const val outgoing_meta_mix = 0.62f
private const val search_highlight_mix_dark = 0.28f
private const val search_highlight_mix_light = 0.25f
private val search_highlight_seed = Color(0xFFFBBF24)
private val on_tone_dark = Color(0xFF0A0A0A)
private val dark_unread_fallback = Color(0xFF60A5FA)
private val light_unread_fallback = Color(0xFF2563EB)

fun mix_tone(color: Color, other: Color, ratio: Float): Color = Color(
    red = color.red * ratio + other.red * (1f - ratio),
    green = color.green * ratio + other.green * (1f - ratio),
    blue = color.blue * ratio + other.blue * (1f - ratio),
    alpha = 1f,
)

fun on_tone(fill: Color): Color {
    val opaque = fill.copy(alpha = 1f).toArgb()
    val white_contrast = ColorUtils.calculateContrast(Color.White.toArgb(), opaque)
    val dark_contrast = ColorUtils.calculateContrast(on_tone_dark.toArgb(), opaque)
    return if (white_contrast >= dark_contrast) Color.White else on_tone_dark
}

fun unread_tone(accent: Color, is_dark: Boolean): Color {
    if (saturation_of(accent) < unread_min_saturation) return if (is_dark) dark_unread_fallback else light_unread_fallback
    return accent.copy(alpha = 1f)
}

fun outgoing_meta_tone(accent: Color, on_accent: Color): Color =
    mix_tone(on_accent, accent, outgoing_meta_mix)

fun search_highlight_tone(bg: Color, is_dark: Boolean): Color =
    mix_tone(search_highlight_seed, bg, if (is_dark) search_highlight_mix_dark else search_highlight_mix_light)

fun hairline_tone(border_primary: Color, border_secondary: Color, is_dark: Boolean): Color =
    (if (is_dark) border_secondary else border_primary).copy(alpha = 1f)

private class MessagesTones(source: AsterSemanticColors) {
    val accent_container: Color = container_tone(source.accent_blue, source.is_dark)
    val on_accent_container: Color = on_container_tone(source.accent_blue, source.is_dark)
    val bg_elevated: Color = if (source.is_glass) source.bg_card else elevated_tone(source.bg_primary, source.is_dark)
    val unread_accent: Color = unread_tone(source.accent_blue, source.is_dark)
    val on_unread_accent: Color = on_tone(unread_accent)
    val bubble_outgoing: Color = source.accent_blue
    val bubble_outgoing_meta: Color = outgoing_meta_tone(source.accent_blue, source.on_accent)
    val hairline: Color = hairline_tone(source.border_primary, source.border_secondary, source.is_dark)
    val search_highlight: Color = search_highlight_tone(source.bg_primary, source.is_dark)
}

private class MessagesTonesEntry(val source: AsterSemanticColors, val tones: MessagesTones)

@Volatile
private var messages_tones_cache: MessagesTonesEntry? = null

private fun AsterSemanticColors.messages_tones(): MessagesTones {
    val cached = messages_tones_cache
    if (cached != null && (cached.source === this || cached.source == this)) return cached.tones
    val tones = MessagesTones(this)
    messages_tones_cache = MessagesTonesEntry(this, tones)
    return tones
}

val AsterSemanticColors.accent_container: Color get() = messages_tones().accent_container
val AsterSemanticColors.on_accent_container: Color get() = messages_tones().on_accent_container
val AsterSemanticColors.bg_elevated: Color get() = messages_tones().bg_elevated
val AsterSemanticColors.unread_accent: Color get() = messages_tones().unread_accent
val AsterSemanticColors.on_unread_accent: Color get() = messages_tones().on_unread_accent
val AsterSemanticColors.bubble_outgoing: Color get() = messages_tones().bubble_outgoing
val AsterSemanticColors.bubble_outgoing_meta: Color get() = messages_tones().bubble_outgoing_meta
val AsterSemanticColors.hairline: Color get() = messages_tones().hairline
val AsterSemanticColors.search_highlight: Color get() = messages_tones().search_highlight

fun aster_sheet_container_color(colors: AsterSemanticColors): Color =
    if (colors.is_glass) colors.solid_bg else colors.bg_card

private const val back_tap_window_ms = 600L

@Composable
fun remember_back_guard(on_back: () -> Unit): () -> Unit {
    val latest by rememberUpdatedState(on_back)
    val last_tap = remember { LongArray(1) }
    return remember {
        {
            val now = SystemClock.uptimeMillis()
            if (now - last_tap[0] >= back_tap_window_ms) {
                last_tap[0] = now
                latest()
            }
        }
    }
}

private val messages_menu_inset = 4.dp

@Composable
fun aster_menu_divider() {
    val colors = AsterMaterial.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = messages_menu_inset)
            .height(0.5.dp)
            .background(colors.border_secondary),
    )
}

@Composable
fun messages_menu(
    expanded: Boolean,
    on_dismiss: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 6.dp),
    min_width: Dp = 200.dp,
    max_width: Dp = 320.dp,
    max_height: Dp = 520.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    aster_menu(
        expanded = expanded,
        on_dismiss = on_dismiss,
        modifier = modifier.border(0.5.dp, aster_menu_border_color(), AsterShapes.island),
        offset = offset,
        min_width = min_width,
        max_width = max_width,
        max_height = max_height,
    ) {
        Spacer(Modifier.height(messages_menu_inset))
        content()
        Spacer(Modifier.height(messages_menu_inset))
    }
}
