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

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private const val aster_mark_path =
    "M54,30C39.64,30 28,39.85 28,52c0,6.6 3.45,12.5 8.9,16.5L34,80l14.3,-7.4C50.1,72.86 52.03,73 54,73c14.36,0 26,-9.85 26,-22S68.36,30 54,30z" +
        "M42,55.5a3.5,3.5 0,1 1,0 -7a3.5,3.5 0,0 1,0 7z" +
        "M54,55.5a3.5,3.5 0,1 1,0 -7a3.5,3.5 0,0 1,0 7z" +
        "M66,55.5a3.5,3.5 0,1 1,0 -7a3.5,3.5 0,0 1,0 7z"

val aster_chat_mark: ImageVector by lazy {
    ImageVector.Builder(
        name = "aster_chat_mark",
        defaultWidth = 52.dp,
        defaultHeight = 50.dp,
        viewportWidth = 52f,
        viewportHeight = 50f,
    )
        .addGroup(name = "bubble", translationX = -28f, translationY = -30f)
        .addPath(
            pathData = addPathNodes(aster_mark_path),
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.EvenOdd,
        )
        .clearGroup()
        .build()
}
