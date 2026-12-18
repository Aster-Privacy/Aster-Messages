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

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

const val zoom_min = 1f
const val zoom_max = 8f
const val zoom_double_tap = 3f
const val max_image_pixels = 100_000_000L
const val max_sampled_pixels = 300_000_000L
const val max_full_canvas_pixels = 52_000_000L
const val tile_edge_px = 512
private const val rubber_resistance = 0.3f
private const val rubber_floor = 0.5f
private const val rubber_ceiling = 1.6f
private const val tile_upscale_slack = 1.05f

data class int_box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

data class tile_spec(val key: Long, val sample: Int, val box: int_box)

data class tile_plan(val sample: Int, val tiles: List<tile_spec>)

fun sample_size_for(width: Int, height: Int, max_dim: Int, max_pixels: Long): Int {
    if (width <= 0 || height <= 0) return 1
    var sample = 1
    while (
        width / sample > max_dim ||
        height / sample > max_dim ||
        (width / sample).toLong() * (height / sample).toLong() > max_pixels
    ) {
        sample *= 2
        if (sample >= 1 shl 14) break
    }
    return sample
}

fun exif_rotation(orientation: Int): Int = when (orientation) {
    6, 5 -> 90
    3, 4 -> 180
    8, 7 -> 270
    else -> 0
}

fun exif_flipped(orientation: Int): Boolean = orientation == 2 || orientation == 4 || orientation == 5 || orientation == 7

fun oriented_size(raw_width: Int, raw_height: Int, rotation: Int): Pair<Int, Int> =
    if (rotation == 90 || rotation == 270) raw_height to raw_width else raw_width to raw_height

fun oriented_to_raw(box: int_box, rotation: Int, raw_width: Int, raw_height: Int): int_box = when (rotation) {
    90 -> int_box(box.top, raw_height - box.right, box.bottom, raw_height - box.left)
    180 -> int_box(raw_width - box.right, raw_height - box.bottom, raw_width - box.left, raw_height - box.top)
    270 -> int_box(raw_width - box.bottom, box.left, raw_width - box.top, box.right)
    else -> box
}

fun fit_size(content_w: Float, content_h: Float, container_w: Float, container_h: Float): Pair<Float, Float> {
    if (content_w <= 0f || content_h <= 0f || container_w <= 0f || container_h <= 0f) return 0f to 0f
    val ratio = min(container_w / content_w, container_h / content_h)
    return content_w * ratio to content_h * ratio
}

fun pan_bound(content: Float, container: Float, scale: Float): Float = max(0f, (content * scale - container) / 2f)

fun rubber_scale(current: Float, factor: Float, min_scale: Float, max_scale: Float): Float {
    val proposed = current * factor
    val resisted = when {
        proposed > max_scale && factor > 1f -> current * (1f + (factor - 1f) * rubber_resistance)
        proposed < min_scale && factor < 1f -> current * (1f + (factor - 1f) * rubber_resistance)
        else -> proposed
    }
    return resisted.coerceIn(min_scale * rubber_floor, max_scale * rubber_ceiling)
}

fun tile_sample_for(oriented_width: Int, displayed_width: Float): Int {
    if (displayed_width <= 0f) return 1
    val ratio = oriented_width / displayed_width
    var sample = 1
    while (sample * 2 <= ratio) sample *= 2
    return sample
}

fun tile_key(sample: Int, column: Int, row: Int): Long =
    (sample.toLong() shl 48) or ((column.toLong() and 0xFFFFFFL) shl 24) or (row.toLong() and 0xFFFFFFL)

fun plan_tiles(
    oriented_w: Int,
    oriented_h: Int,
    displayed_w: Float,
    displayed_h: Float,
    left: Float,
    top: Float,
    container_w: Float,
    container_h: Float,
    base_w: Int,
): tile_plan? {
    if (oriented_w <= 0 || oriented_h <= 0 || displayed_w <= 0f || displayed_h <= 0f) return null
    if (displayed_w <= base_w * tile_upscale_slack) return null
    val sample = tile_sample_for(oriented_w, displayed_w)
    if (oriented_w / sample <= base_w * tile_upscale_slack) return null
    val units_x = oriented_w / displayed_w
    val units_y = oriented_h / displayed_h
    val visible_left = ((0f - left) * units_x).coerceIn(0f, oriented_w.toFloat())
    val visible_top = ((0f - top) * units_y).coerceIn(0f, oriented_h.toFloat())
    val visible_right = ((container_w - left) * units_x).coerceIn(0f, oriented_w.toFloat())
    val visible_bottom = ((container_h - top) * units_y).coerceIn(0f, oriented_h.toFloat())
    if (visible_right <= visible_left || visible_bottom <= visible_top) return tile_plan(sample, emptyList())
    val edge = tile_edge_px * sample
    val first_column = floor(visible_left / edge).toInt()
    val last_column = ceil(visible_right / edge).toInt() - 1
    val first_row = floor(visible_top / edge).toInt()
    val last_row = ceil(visible_bottom / edge).toInt() - 1
    val tiles = ArrayList<tile_spec>()
    for (row in first_row..last_row) {
        for (column in first_column..last_column) {
            val box = int_box(
                column * edge,
                row * edge,
                min((column + 1) * edge, oriented_w),
                min((row + 1) * edge, oriented_h),
            )
            if (box.width > 0 && box.height > 0) tiles += tile_spec(tile_key(sample, column, row), sample, box)
        }
    }
    return tile_plan(sample, tiles)
}
