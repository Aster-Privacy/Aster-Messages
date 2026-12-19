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

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.astermail.android.design.AsterColors
import org.astermail.android.design.AsterMaterial
import org.astermail.messages.sms.R
import org.astermail.android.design.hairline

private const val check_badge_path =
    "M8.603 3.799A4.49 4.49 0 0 1 12 2.25c1.357 0 2.573.6 3.397 1.549a4.49 4.49 0 0 1 3.498 1.307 " +
        "4.491 4.491 0 0 1 1.307 3.497A4.49 4.49 0 0 1 21.75 12a4.49 4.49 0 0 1-1.549 3.397 " +
        "4.491 4.491 0 0 1-1.307 3.497 4.491 4.491 0 0 1-3.497 1.307A4.49 4.49 0 0 1 12 21.75" +
        "a4.49 4.49 0 0 1-3.397-1.549 4.49 4.49 0 0 1-3.498-1.306 4.491 4.491 0 0 1-1.307-3.498" +
        "A4.49 4.49 0 0 1 2.25 12c0-1.357.6-2.573 1.549-3.397a4.49 4.49 0 0 1 1.307-3.497 " +
        "4.49 4.49 0 0 1 3.497-1.307Zm7.007 6.387a.75.75 0 1 0-1.22-.872l-3.236 4.53L9.53 12.22" +
        "a.75.75 0 0 0-1.06 1.06l2.25 2.25a.75.75 0 0 0 1.14-.094l3.75-5.25Z"

val verified_badge_icon: ImageVector by lazy {
    ImageVector.Builder(
        name = "verified_badge",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(check_badge_path),
        pathFillType = PathFillType.EvenOdd,
        fill = SolidColor(Color.Black),
    ).build()
}

val verified_badge_color: Color = AsterColors.accent_blue
val verified_badge_gap = 4.dp
val aster_brand_blue = Color(0xFF1B5CFC)
private const val mark_fraction = 0.72f
private val avatar_ring_width = 0.5.dp

@Composable
fun verified_badge(
    modifier: Modifier = Modifier,
    text_size: TextUnit = 16.sp,
    content_description: String? = stringResource(R.string.channel_verified),
) {
    val badge_size = with(LocalDensity.current) { text_size.toDp() }
    Icon(
        imageVector = verified_badge_icon,
        contentDescription = content_description,
        tint = verified_badge_color,
        modifier = modifier.size(badge_size),
    )
}

@Composable
fun aster_channel_avatar(size: Dp, modifier: Modifier = Modifier) {
    val colors = AsterMaterial.colors
    val ring = if (colors.is_dark) Modifier else Modifier.border(avatar_ring_width, colors.hairline, CircleShape)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White)
            .then(ring),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.aster_favicon_mark),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size * mark_fraction),
        )
    }
}
