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

package org.astermail.messages.sms.send

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.util.SafeLog
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import kotlin.math.sqrt

class CompressedImage(
    val bytes: ByteArray,
    val mime_type: String,
    val width: Int,
    val height: Int,
) {
    val file_extension: String
        get() = when (mime_type) {
            mime_gif -> "gif"
            mime_png -> "png"
            else -> "jpg"
        }

    companion object {
        const val mime_jpeg = "image/jpeg"
        const val mime_png = "image/png"
        const val mime_gif = "image/gif"
    }
}

data class OrientationOp(val degrees: Int, val flip_horizontal: Boolean, val flip_vertical: Boolean) {
    val is_identity: Boolean
        get() = degrees == 0 && !flip_horizontal && !flip_vertical

    val swaps_axes: Boolean
        get() = degrees == 90 || degrees == 270
}

object ImageSizing {
    const val max_long_edge = 1600
    const val min_long_edge = 160
    const val shrink_factor = 0.75f
    const val bytes_per_pixel_estimate = 0.22f
    const val default_carrier_bytes = 300 * 1024
    const val header_overhead = 4096
    val quality_ladder: List<Int> = listOf(90, 82, 74, 66, 58, 50, 42)

    fun orientation_op(exif_orientation: Int): OrientationOp = when (exif_orientation) {
        2 -> OrientationOp(0, flip_horizontal = true, flip_vertical = false)
        3 -> OrientationOp(180, flip_horizontal = false, flip_vertical = false)
        4 -> OrientationOp(0, flip_horizontal = false, flip_vertical = true)
        5 -> OrientationOp(90, flip_horizontal = true, flip_vertical = false)
        6 -> OrientationOp(90, flip_horizontal = false, flip_vertical = false)
        7 -> OrientationOp(270, flip_horizontal = true, flip_vertical = false)
        8 -> OrientationOp(270, flip_horizontal = false, flip_vertical = false)
        else -> OrientationOp(0, flip_horizontal = false, flip_vertical = false)
    }

    fun start_long_edge(width: Int, height: Int, max_bytes: Int, long_edge_cap: Int = max_long_edge): Int {
        val source_edge = maxOf(width, height)
        if (source_edge <= 0) return 0
        val short_ratio = minOf(width, height).toFloat() / source_edge
        val pixel_budget = max_bytes / bytes_per_pixel_estimate
        val budget_edge = sqrt(pixel_budget / short_ratio.coerceAtLeast(0.05f)).toInt()
        return minOf(source_edge, long_edge_cap.coerceAtLeast(min_long_edge), budget_edge.coerceAtLeast(min_long_edge))
    }

    fun sample_size(width: Int, height: Int, target_long_edge: Int): Int {
        val long_edge = maxOf(width, height)
        if (target_long_edge <= 0 || long_edge <= target_long_edge) return 1
        var sample = 1
        while (long_edge / (sample * 2) >= target_long_edge) sample *= 2
        return sample
    }

    fun scaled_size(width: Int, height: Int, long_edge: Int): Pair<Int, Int> {
        val current = maxOf(width, height)
        if (current <= long_edge || current <= 0) return width to height
        val ratio = long_edge.toFloat() / current
        return maxOf(1, (width * ratio).toInt()) to maxOf(1, (height * ratio).toInt())
    }

    fun next_long_edge(current: Int): Int? {
        val next = (current * shrink_factor).toInt()
        return if (next < min_long_edge) null else next
    }

    fun per_image_budget(carrier_max_bytes: Int, text_bytes: Int, image_count: Int, other_bytes: Int = 0): Int {
        val limit = if (carrier_max_bytes > 0) carrier_max_bytes else default_carrier_bytes
        val available = limit - header_overhead - text_bytes - other_bytes
        if (image_count <= 0) return available.coerceAtLeast(0)
        return (available / image_count).coerceAtLeast(0)
    }

    fun fits(size: Long, max_bytes: Int): Boolean = size in 1..max_bytes.toLong()
}

object MmsImageCompressor {
    suspend fun compress(
        context: Context,
        uri: Uri,
        max_bytes: Int,
        long_edge_cap: Int = ImageSizing.max_long_edge,
    ): CompressedImage? = withContext(Dispatchers.Default) {
        if (max_bytes <= 0) return@withContext null
        val resolver = context.contentResolver
        try {
            val declared_type = resolver.getType(uri).orEmpty()
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open(context, uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val width = bounds.outWidth
            val height = bounds.outHeight
            if (width <= 0 || height <= 0) return@withContext null
            val mime = bounds.outMimeType ?: declared_type
            if (mime == CompressedImage.mime_gif) {
                val raw = read_capped(context, uri, max_bytes)?.let { strip_gif_metadata(it) }
                if (raw != null) return@withContext CompressedImage(raw, CompressedImage.mime_gif, width, height)
            }
            val orientation = open(context, uri)?.use { read_orientation(it) } ?: ExifInterface.ORIENTATION_NORMAL
            val op = ImageSizing.orientation_op(orientation)
            var long_edge = ImageSizing.start_long_edge(width, height, max_bytes, long_edge_cap)
            val decode = BitmapFactory.Options().apply { inSampleSize = ImageSizing.sample_size(width, height, long_edge) }
            val decoded = open(context, uri)?.use { BitmapFactory.decodeStream(it, null, decode) } ?: return@withContext null
            val keep_alpha = decoded.hasAlpha() && mime == CompressedImage.mime_png
            var oriented = orient(decoded, op)
            while (true) {
                ensureActive()
                val sized = scale(oriented, long_edge)
                if (sized !== oriented) oriented.recycle()
                oriented = sized
                val encoded = encode(oriented, max_bytes, keep_alpha)
                if (encoded != null) {
                    val result = CompressedImage(encoded.first, encoded.second, oriented.width, oriented.height)
                    oriented.recycle()
                    return@withContext result
                }
                long_edge = ImageSizing.next_long_edge(maxOf(oriented.width, oriented.height)) ?: break
            }
            oriented.recycle()
            null
        } catch (e: FileNotFoundException) {
            SafeLog.w("image source missing", e)
            null
        } catch (e: IOException) {
            SafeLog.w("image read failed", e)
            null
        } catch (e: SecurityException) {
            SafeLog.w("image read denied", e)
            null
        } catch (e: IllegalArgumentException) {
            SafeLog.w("image decode failed", e)
            null
        } catch (e: OutOfMemoryError) {
            SafeLog.w("image too large to decode", e)
            null
        }
    }

    private fun open(context: Context, uri: Uri): InputStream? = context.contentResolver.openInputStream(uri)

    private fun read_capped(context: Context, uri: Uri, max_bytes: Int): ByteArray? {
        val stream = open(context, uri) ?: return null
        stream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                out.write(buffer, 0, read)
                if (out.size() > max_bytes) return null
            }
            return out.toByteArray().takeIf { it.isNotEmpty() }
        }
    }

    private fun read_orientation(stream: InputStream): Int = try {
        ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (e: IOException) {
        SafeLog.w("exif read failed", e)
        ExifInterface.ORIENTATION_NORMAL
    } catch (e: RuntimeException) {
        SafeLog.w("exif parse failed", e)
        ExifInterface.ORIENTATION_NORMAL
    }

    private fun orient(source: Bitmap, op: OrientationOp): Bitmap {
        if (op.is_identity) return source
        val matrix = Matrix()
        if (op.degrees != 0) matrix.postRotate(op.degrees.toFloat())
        if (op.flip_horizontal || op.flip_vertical) {
            matrix.postScale(if (op.flip_horizontal) -1f else 1f, if (op.flip_vertical) -1f else 1f)
        }
        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (rotated !== source) source.recycle()
        return rotated
    }

    private fun scale(source: Bitmap, long_edge: Int): Bitmap {
        val (width, height) = ImageSizing.scaled_size(source.width, source.height, long_edge)
        if (width == source.width && height == source.height) return source
        return Bitmap.createScaledBitmap(source, width, height, true)
    }

    private fun encode(bitmap: Bitmap, max_bytes: Int, keep_alpha: Boolean): Pair<ByteArray, String>? {
        if (keep_alpha) {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            if (ImageSizing.fits(out.size().toLong(), max_bytes)) return out.toByteArray() to CompressedImage.mime_png
        }
        val opaque = if (bitmap.hasAlpha()) flatten(bitmap) else bitmap
        try {
            for (quality in ImageSizing.quality_ladder) {
                val out = ByteArrayOutputStream()
                opaque.compress(Bitmap.CompressFormat.JPEG, quality, out)
                if (ImageSizing.fits(out.size().toLong(), max_bytes)) return out.toByteArray() to CompressedImage.mime_jpeg
            }
        } finally {
            if (opaque !== bitmap) opaque.recycle()
        }
        return null
    }

    private fun flatten(source: Bitmap): Bitmap {
        val flat = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(flat)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(source, 0f, 0f, null)
        return flat
    }
}
