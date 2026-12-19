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

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.astermail.android.design.AsterEasing
import org.astermail.android.design.AsterMaterial
import org.astermail.android.design.aster_reduce_motion

enum class aster_spinner_size(val diameter: Dp, val stroke: Dp) {
    small(16.dp, 2.dp),
    medium(20.dp, 2.25.dp),
    large(32.dp, 3.dp),
}

private const val spinner_rotation_ms = 950
private const val spinner_reduced_rotation_ms = 2200
private const val spinner_tail_gap = 14f
private const val spinner_arc_sweep = 272f
private const val spinner_tail_fraction = spinner_tail_gap / 360f
private const val spinner_head_fraction = (spinner_tail_gap + spinner_arc_sweep) / 360f
private const val spinner_track_alpha = 0.12f

@Composable
fun AsterSpinner(
    modifier: Modifier = Modifier,
    size: aster_spinner_size = aster_spinner_size.medium,
    color: Color = Color.Unspecified,
    show_track: Boolean = true,
) {
    val reduce_motion = aster_reduce_motion()
    val resolved = if (color == Color.Unspecified) AsterMaterial.colors.accent_blue else color
    val transition = rememberInfiniteTransition(label = "aster_spinner")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (reduce_motion) spinner_reduced_rotation_ms else spinner_rotation_ms,
                easing = if (reduce_motion) LinearEasing else AsterEasing.standard_in_out,
            ),
        ),
        label = "aster_spinner_rotation",
    )
    val brush = Brush.sweepGradient(
        0f to resolved.copy(alpha = 0f),
        spinner_tail_fraction to resolved.copy(alpha = 0f),
        spinner_head_fraction to resolved,
        1f to resolved,
    )
    Canvas(
        modifier = modifier
            .size(size.diameter)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate },
    ) {
        val stroke_px = size.stroke.toPx()
        val inset = stroke_px / 2f
        val arc_size = Size(this.size.width - stroke_px, this.size.height - stroke_px)
        val top_left = Offset(inset, inset)
        if (show_track) {
            drawArc(
                color = resolved.copy(alpha = resolved.alpha * spinner_track_alpha),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = top_left,
                size = arc_size,
                style = Stroke(width = stroke_px),
            )
        }
        rotate(rotation) {
            drawArc(
                brush = brush,
                startAngle = spinner_tail_gap,
                sweepAngle = spinner_arc_sweep,
                useCenter = false,
                topLeft = top_left,
                size = arc_size,
                style = Stroke(width = stroke_px, cap = StrokeCap.Round),
            )
        }
    }
}
