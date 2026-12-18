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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private const val aster_icon_stroke = 1.8f
private const val aster_icon_viewport = 24f

private fun aster_stroke_icon(name: String, vararg paths: String): ImageVector {
    val builder = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = aster_icon_viewport,
        viewportHeight = aster_icon_viewport,
    )
    paths.forEach { data ->
        builder.addPath(
            pathData = addPathNodes(data),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = aster_icon_stroke,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
    return builder.build()
}

private fun aster_filled_icon(name: String, vararg paths: String): ImageVector {
    val builder = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = aster_icon_viewport,
        viewportHeight = aster_icon_viewport,
    )
    paths.forEach { data ->
        builder.addPath(pathData = addPathNodes(data), fill = SolidColor(Color.Black))
    }
    return builder.build()
}

object AsterIcons {
    val send: ImageVector by lazy {
        aster_filled_icon(
            "aster_send",
            "M4.4,3.1L20.2,11.1c0.7,0.4 0.7,1.4 0,1.8L4.4,20.9c-0.8,0.4 -1.6,-0.4 -1.3,-1.2l2.4,-6.3c0.1,-0.2 0.3,-0.4 0.5,-0.4L13,12L6,11c-0.2,0 -0.4,-0.2 -0.5,-0.4L3.1,4.3C2.8,3.5 3.6,2.7 4.4,3.1z",
        )
    }

    val plus: ImageVector by lazy {
        aster_stroke_icon("aster_plus", "M12,5.5L12,18.5", "M5.5,12L18.5,12")
    }

    val smile: ImageVector by lazy {
        aster_stroke_icon(
            "aster_smile",
            "M12,3.2A8.8,8.8 0,1 0,12 20.8A8.8,8.8 0,1 0,12 3.2z",
            "M8.6,14.1c0.8,1.2 2,1.9 3.4,1.9c1.4,0 2.6,-0.7 3.4,-1.9",
            "M9,9.4L9,10.2",
            "M15,9.4L15,10.2",
        )
    }

    val keyboard: ImageVector by lazy {
        aster_stroke_icon(
            "aster_keyboard",
            "M4.2,5.6h15.6a1.6,1.6 0,0 1,1.6 1.6v9.6a1.6,1.6 0,0 1,-1.6 1.6h-15.6a1.6,1.6 0,0 1,-1.6 -1.6v-9.6a1.6,1.6 0,0 1,1.6 -1.6z",
            "M6.4,9.2L6.6,9.2",
            "M9.8,9.2L10,9.2",
            "M13.2,9.2L13.4,9.2",
            "M16.6,9.2L16.8,9.2",
            "M6.4,12.4L6.6,12.4",
            "M9.8,12.4L10,12.4",
            "M13.2,12.4L13.4,12.4",
            "M16.6,12.4L16.8,12.4",
            "M8.6,15.4L15.4,15.4",
        )
    }

    val photo: ImageVector by lazy {
        aster_stroke_icon(
            "aster_photo",
            "M4.2,4.4h15.6a1.8,1.8 0,0 1,1.8 1.8v11.6a1.8,1.8 0,0 1,-1.8 1.8h-15.6a1.8,1.8 0,0 1,-1.8 -1.8v-11.6a1.8,1.8 0,0 1,1.8 -1.8z",
            "M8.4,10.2m-1.6,0a1.6,1.6 0,1 0,3.2 0a1.6,1.6 0,1 0,-3.2 0",
            "M2.4,16.2l4.6,-4.1c0.8,-0.7 1.9,-0.7 2.6,0l5.4,4.9",
            "M13.6,15.2l2.3,-2.1c0.8,-0.7 1.9,-0.7 2.6,0l3.1,2.8",
        )
    }

    val camera: ImageVector by lazy {
        aster_stroke_icon(
            "aster_camera",
            "M4,7.4h2.6l1.4,-2.2h8l1.4,2.2h2.6a1.6,1.6 0,0 1,1.6 1.6v8.4a1.6,1.6 0,0 1,-1.6 1.6h-16a1.6,1.6 0,0 1,-1.6 -1.6v-8.4a1.6,1.6 0,0 1,1.6 -1.6z",
            "M12,13.2m-3.2,0a3.2,3.2 0,1 0,6.4 0a3.2,3.2 0,1 0,-6.4 0",
        )
    }

    val mic: ImageVector by lazy {
        aster_stroke_icon(
            "aster_mic",
            "M12,3.4a2.6,2.6 0,0 1,2.6 2.6v5.4a2.6,2.6 0,0 1,-5.2 0v-5.4a2.6,2.6 0,0 1,2.6 -2.6z",
            "M5.8,11a6.2,6.2 0,0 0,12.4 0",
            "M12,17.2L12,20.6",
        )
    }

    val check: ImageVector by lazy {
        aster_stroke_icon("aster_check", "M4.8,12.4l4.6,4.6l9.8,-9.8")
    }

    val check_double: ImageVector by lazy {
        aster_stroke_icon("aster_check_double", "M2.6,12.6l4,4l8.6,-8.6", "M10.4,16.6l8.6,-8.6")
    }

    val clock: ImageVector by lazy {
        aster_stroke_icon(
            "aster_clock",
            "M12,3.4A8.6,8.6 0,1 0,12 20.6A8.6,8.6 0,1 0,12 3.4z",
            "M12,7.6L12,12.2L15,14",
        )
    }

    val alert: ImageVector by lazy {
        aster_stroke_icon(
            "aster_alert",
            "M12,3.4A8.6,8.6 0,1 0,12 20.6A8.6,8.6 0,1 0,12 3.4z",
            "M12,7.8L12,12.6",
            "M12,16L12,16.2",
        )
    }

    val chevron_right: ImageVector by lazy {
        aster_stroke_icon("aster_chevron_right", "M9.4,5.6L15.8,12L9.4,18.4")
    }

    val chevron_left: ImageVector by lazy {
        aster_stroke_icon("aster_chevron_left", "M14.6,5.6L8.2,12L14.6,18.4")
    }

    val backspace: ImageVector by lazy {
        aster_stroke_icon(
            "aster_backspace",
            "M9.2,5.4h9.2a1.8,1.8 0,0 1,1.8 1.8v9.6a1.8,1.8 0,0 1,-1.8 1.8h-9.2l-6,-6.6z",
            "M11.6,9.8L16.2,14.2",
            "M16.2,9.8L11.6,14.2",
        )
    }

    val search: ImageVector by lazy {
        aster_stroke_icon(
            "aster_search",
            "M10.8,3.6a7.2,7.2 0,1 0,0 14.4a7.2,7.2 0,0 0,0 -14.4z",
            "M16,16L20.6,20.6",
        )
    }

    val settings: ImageVector by lazy {
        aster_stroke_icon(
            "aster_settings",
            "M12,8.6a3.4,3.4 0,1 0,0 6.8a3.4,3.4 0,0 0,0 -6.8z",
            "M19.3,14.4a1.5,1.5 0,0 0,0.3 1.7l0.1,0.1a1.8,1.8 0,1 1,-2.6 2.6l-0.1,-0.1a1.5,1.5 0,0 0,-1.7 -0.3a1.5,1.5 0,0 0,-0.9 1.4v0.2a1.8,1.8 0,0 1,-3.6 0v-0.1a1.5,1.5 0,0 0,-1 -1.4a1.5,1.5 0,0 0,-1.7 0.3l-0.1,0.1a1.8,1.8 0,1 1,-2.6 -2.6l0.1,-0.1a1.5,1.5 0,0 0,0.3 -1.7a1.5,1.5 0,0 0,-1.4 -0.9h-0.2a1.8,1.8 0,0 1,0 -3.6h0.1a1.5,1.5 0,0 0,1.4 -1a1.5,1.5 0,0 0,-0.3 -1.7l-0.1,-0.1a1.8,1.8 0,1 1,2.6 -2.6l0.1,0.1a1.5,1.5 0,0 0,1.7 0.3h0.1a1.5,1.5 0,0 0,0.9 -1.4v-0.2a1.8,1.8 0,0 1,3.6 0v0.1a1.5,1.5 0,0 0,0.9 1.4a1.5,1.5 0,0 0,1.7 -0.3l0.1,-0.1a1.8,1.8 0,1 1,2.6 2.6l-0.1,0.1a1.5,1.5 0,0 0,-0.3 1.7v0.1a1.5,1.5 0,0 0,1.4 0.9h0.2a1.8,1.8 0,0 1,0 3.6h-0.1a1.5,1.5 0,0 0,-1.4 0.9z",
        )
    }

    val close: ImageVector by lazy {
        aster_stroke_icon("aster_close", "M6.2,6.2L17.8,17.8", "M17.8,6.2L6.2,17.8")
    }

    val paperclip: ImageVector by lazy {
        aster_stroke_icon(
            "aster_paperclip",
            "M16.4,7.2l-7.1,7.1a1.9,1.9 0,0 0,2.7 2.7l7.1,-7.1a3.8,3.8 0,0 0,-5.4 -5.4l-7.1,7.1a5.7,5.7 0,0 0,8 8l6.4,-6.4",
        )
    }
}
