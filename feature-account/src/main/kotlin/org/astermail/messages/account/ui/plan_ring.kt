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

package org.astermail.messages.account.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.astermail.android.design.AsterMaterial

val plan_ring_stroke = 2.dp
val plan_ring_gap = 3.dp
val plan_ring_inset = plan_ring_stroke + plan_ring_gap

@Composable
fun plan_ring_brush(): Brush {
    val accent = AsterMaterial.colors.accent_blue
    return remember(accent) {
        val light = lerp(accent, Color.White, 0.32f)
        val deep = lerp(accent, Color.Black, 0.22f)
        val seam = lerp(accent, deep, 0.5f)
        Brush.sweepGradient(
            0f to seam,
            0.125f to deep,
            0.375f to accent,
            0.625f to light,
            0.875f to accent,
            1f to seam,
        )
    }
}

@Composable
fun plan_ring(
    size: Dp,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) { content() }
        return
    }
    Box(
        modifier = modifier
            .size(size + plan_ring_inset * 2)
            .border(plan_ring_stroke, plan_ring_brush(), CircleShape)
            .padding(plan_ring_inset),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
