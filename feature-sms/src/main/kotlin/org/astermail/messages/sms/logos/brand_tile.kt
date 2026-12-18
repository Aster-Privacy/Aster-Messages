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

package org.astermail.messages.sms.logos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF

private const val alpha_visible = 16
private const val alpha_opaque = 250
private const val filled_edge_ratio = 0.85f
private const val max_trim_fraction = 0.08f
private const val edge_samples = 48
private val dark_plate = Color.rgb(0x15, 0x16, 0x1A)

private val png_magic = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
private val jpeg_magic = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
private val gif_magic = byteArrayOf(0x47, 0x49, 0x46, 0x38)
private val ico_magic = byteArrayOf(0x00, 0x00, 0x01, 0x00)
private val bmp_magic = byteArrayOf(0x42, 0x4D)
private val riff_magic = byteArrayOf(0x52, 0x49, 0x46, 0x46)
private val webp_magic = byteArrayOf(0x57, 0x45, 0x42, 0x50)

private fun ByteArray.starts_with(prefix: ByteArray, at: Int = 0): Boolean =
    size >= at + prefix.size && prefix.indices.all { this[at + it] == prefix[it] }

fun is_supported_logo_image(bytes: ByteArray): Boolean =
    bytes.starts_with(png_magic) ||
        bytes.starts_with(jpeg_magic) ||
        bytes.starts_with(gif_magic) ||
        bytes.starts_with(ico_magic) ||
        bytes.starts_with(bmp_magic) ||
        (bytes.starts_with(riff_magic) && bytes.starts_with(webp_magic, at = 8))

private fun opaque_bounds(pixels: IntArray, width: Int, height: Int): Rect? {
    var left = width
    var top = height
    var right = -1
    var bottom = -1
    for (y in 0 until height) {
        val row = y * width
        for (x in 0 until width) {
            if (Color.alpha(pixels[row + x]) >= alpha_visible) {
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
    }
    return if (right < 0) null else Rect(left, top, right + 1, bottom + 1)
}

private fun edge_pixels(pixels: IntArray, width: Int, bounds: Rect): List<Int> {
    val out = ArrayList<Int>(edge_samples * 4)
    for (i in 0 until edge_samples) {
        val fx = bounds.left + (bounds.width() - 1) * i / (edge_samples - 1).coerceAtLeast(1)
        val fy = bounds.top + (bounds.height() - 1) * i / (edge_samples - 1).coerceAtLeast(1)
        out += pixels[bounds.top * width + fx]
        out += pixels[(bounds.bottom - 1) * width + fx]
        out += pixels[fy * width + bounds.left]
        out += pixels[fy * width + bounds.right - 1]
    }
    return out
}

private fun average_opaque(colors: Iterable<Int>): Int? {
    var r = 0L
    var g = 0L
    var b = 0L
    var n = 0L
    colors.forEach { c ->
        if (Color.alpha(c) >= alpha_opaque) {
            r += Color.red(c)
            g += Color.green(c)
            b += Color.blue(c)
            n++
        }
    }
    if (n == 0L) return null
    return Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
}

private fun center_square(bounds: Rect): Rect {
    val side = minOf(bounds.width(), bounds.height())
    val left = bounds.left + (bounds.width() - side) / 2
    val top = bounds.top + (bounds.height() - side) / 2
    return Rect(left, top, left + side, top + side)
}

fun compose_brand_tile(source: Bitmap, size: Int, min_side: Int): Bitmap? {
    val width = source.width
    val height = source.height
    if (width <= 0 || height <= 0) return null
    val pixels = IntArray(width * height)
    source.getPixels(pixels, 0, width, 0, 0, width, height)
    val bounds = if (source.hasAlpha()) opaque_bounds(pixels, width, height) ?: return null else Rect(0, 0, width, height)
    val trimmed = 1f - bounds.width().toFloat() * bounds.height() / (width.toFloat() * height)
    if (trimmed > max_trim_fraction) return null
    val edges = edge_pixels(pixels, width, bounds)
    val opaque_edges = edges.count { Color.alpha(it) >= alpha_opaque }
    if (opaque_edges < edges.size * filled_edge_ratio) return null
    val square = center_square(bounds)
    if (square.width() < min_side) return null
    val tile = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(tile)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    canvas.drawColor(average_opaque(edges) ?: dark_plate)
    canvas.drawBitmap(source, square, RectF(0f, 0f, size.toFloat(), size.toFloat()), paint)
    return tile
}
