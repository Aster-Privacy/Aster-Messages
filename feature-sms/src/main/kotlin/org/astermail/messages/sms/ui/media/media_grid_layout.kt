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


package org.astermail.messages.sms.ui.media

const val media_grid_max_tiles = 4

data class media_grid_plan(val shown: Int, val overflow: Int, val aspect: Float, val overflow_target: Int)

fun plan_media_grid(count: Int): media_grid_plan {
    val shown = count.coerceIn(0, media_grid_max_tiles)
    val overflow = (count - shown).coerceAtLeast(0)
    val aspect = when (shown) {
        2 -> 2f
        3 -> 1.5f
        else -> 1f
    }
    return media_grid_plan(shown, overflow, aspect, if (overflow > 0) shown else -1)
}

fun grid_tile_target(plan: media_grid_plan, index: Int): Int =
    if (plan.overflow > 0 && index == plan.shown - 1) plan.overflow_target else index

fun viewer_start_index(uris: List<String>, tapped_uri: String): Int = uris.indexOf(tapped_uri).coerceAtLeast(0)
