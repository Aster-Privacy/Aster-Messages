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

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class aster_elevation(val light: Dp, val dark: Dp) {
    raised(2.dp, 1.dp),
    floating(8.dp, 4.dp),
    overlay(16.dp, 8.dp),
    modal(24.dp, 12.dp),
}

private const val light_ambient_alpha = 0.06f
private const val light_spot_alpha = 0.14f
private const val dark_ambient_alpha = 0.32f
private const val dark_spot_alpha = 0.48f

fun aster_shadow_colors(is_dark: Boolean): Pair<Color, Color> =
    if (is_dark) {
        Color.Black.copy(alpha = dark_ambient_alpha) to Color.Black.copy(alpha = dark_spot_alpha)
    } else {
        Color.Black.copy(alpha = light_ambient_alpha) to Color.Black.copy(alpha = light_spot_alpha)
    }

@Composable
fun Modifier.aster_shadow(
    level: aster_elevation,
    shape: Shape = RectangleShape,
): Modifier {
    val is_dark = AsterMaterial.colors.is_dark
    val (ambient, spot) = aster_shadow_colors(is_dark)
    return this.shadow(
        elevation = if (is_dark) level.dark else level.light,
        shape = shape,
        clip = false,
        ambientColor = ambient,
        spotColor = spot,
    )
}
