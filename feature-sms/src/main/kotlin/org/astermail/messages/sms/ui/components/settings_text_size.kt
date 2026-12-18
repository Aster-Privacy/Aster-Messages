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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.AsterSpacing
import org.astermail.messages.sms.R
import kotlin.math.roundToInt

private val preview_bubble_radius = 18.dp
private val preview_bubble_h_padding = 12.dp
private val preview_bubble_v_padding = 8.dp
private val preview_bubble_min_height = 38.dp
private val preview_bubble_max_width = 280.dp
private const val preview_text_size = 16f
private const val preview_line_height = 22f
private const val settings_tap_guard_ms = 700L

@Composable
fun remember_tap_guard(): (() -> Unit) -> Unit {
    val last = remember { longArrayOf(0L) }
    return remember {
        { action ->
            val now = SystemClock.elapsedRealtime()
            if (now - last[0] >= settings_tap_guard_ms) {
                last[0] = now
                action()
            }
        }
    }
}

@Composable
fun settings_text_size_preview(scale: Float, modifier: Modifier = Modifier) {
    val colors = AsterMaterial.colors
    val incoming = thread_incoming_color(false, colors)
    val outgoing = colors.accent_blue
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.md)
            .clearAndSetSemantics { },
        verticalArrangement = Arrangement.spacedBy(AsterSpacing.sm),
    ) {
        preview_bubble(stringResource(R.string.settings_text_size_preview_incoming), false, incoming, scale)
        preview_bubble(stringResource(R.string.settings_text_size_preview_outgoing), true, outgoing, scale)
        preview_bubble(stringResource(R.string.settings_text_size_preview_reply), false, incoming, scale)
    }
}

@Composable
private fun preview_bubble(text: String, is_outgoing: Boolean, bubble: Color, scale: Float) {
    val shape = RoundedCornerShape(preview_bubble_radius)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (is_outgoing) Arrangement.End else Arrangement.Start,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = preview_bubble_max_width)
                .heightIn(min = preview_bubble_min_height)
                .clip(shape)
                .background(bubble)
                .padding(horizontal = preview_bubble_h_padding, vertical = preview_bubble_v_padding),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = text,
                color = thread_on_bubble_color(bubble),
                fontSize = (preview_text_size * scale).sp,
                lineHeight = (preview_line_height * scale).sp,
                fontFamily = thread_font_family,
            )
        }
    }
}

@Composable
fun settings_step_slider(
    count: Int,
    index: Int,
    on_index_change: (Int) -> Unit,
    label: String,
    value_label: String,
    modifier: Modifier = Modifier,
) {
    val colors = AsterMaterial.colors
    val glyph = stringResource(R.string.settings_text_size_glyph)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AsterSpacing.lg, vertical = AsterSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = glyph,
            color = colors.text_secondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.clearAndSetSemantics { },
        )
        Slider(
            value = index.toFloat(),
            onValueChange = { raw ->
                val next = raw.roundToInt().coerceIn(0, count - 1)
                if (next != index) on_index_change(next)
            },
            valueRange = 0f..(count - 1).toFloat(),
            steps = (count - 2).coerceAtLeast(0),
            colors = SliderDefaults.colors(
                thumbColor = colors.accent_blue,
                activeTrackColor = colors.accent_blue,
                inactiveTrackColor = colors.border_primary,
                activeTickColor = colors.on_accent,
                inactiveTickColor = colors.text_muted,
            ),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = AsterSpacing.md)
                .semantics {
                    contentDescription = label
                    stateDescription = value_label
                },
        )
        Text(
            text = glyph,
            color = colors.text_secondary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}
