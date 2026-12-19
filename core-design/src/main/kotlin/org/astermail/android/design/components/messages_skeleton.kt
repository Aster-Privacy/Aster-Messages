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

package org.astermail.android.design.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.aster_reduce_motion
import org.astermail.android.design.darken
import org.astermail.android.design.lighten

private const val skeleton_pulse_ms = 900
private const val skeleton_pulse_low = 0.45f
private val skeleton_pulse_easing = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)

@Composable
fun remember_skeleton_pulse(): State<Float> {
    if (aster_reduce_motion()) return remember { mutableFloatStateOf(1f) }
    val transition = rememberInfiniteTransition(label = "skeleton_pulse")
    return transition.animateFloat(
        initialValue = 1f,
        targetValue = skeleton_pulse_low,
        animationSpec = infiniteRepeatable(
            animation = tween(skeleton_pulse_ms, easing = skeleton_pulse_easing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeleton_pulse_alpha",
    )
}

@Composable
fun skeleton_fill(surface: Color): Color {
    val colors = AsterMaterial.colors
    return if (colors.is_dark) surface.lighten(0.07f) else surface.darken(0.07f)
}

fun Modifier.skeleton_block(color: Color, shape: Shape, pulse: State<Float>): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    onDrawBehind { drawOutline(outline, color, alpha = pulse.value) }
}
