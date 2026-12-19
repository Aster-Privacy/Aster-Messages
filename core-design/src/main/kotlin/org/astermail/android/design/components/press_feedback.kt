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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import org.astermail.android.design.AsterSpring
import org.astermail.android.design.aster_reduce_motion

@Composable
fun remember_press_scale(interaction: InteractionSource, pressed_scale: Float): State<Float> {
    val pressed by interaction.collectIsPressedAsState()
    val reduce_motion = aster_reduce_motion()
    return animateFloatAsState(
        targetValue = if (pressed && !reduce_motion) pressed_scale else 1f,
        animationSpec = if (reduce_motion) snap() else AsterSpring.fast_spatial(),
        label = "press_scale",
    )
}
