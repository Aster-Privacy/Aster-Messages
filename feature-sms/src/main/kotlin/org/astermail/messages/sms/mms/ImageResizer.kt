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

package org.astermail.messages.sms.mms

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import org.astermail.messages.sms.util.SafeLog
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException

object ImageResizer {
    const val max_long_edge = 1600
    const val fallback_max_bytes = 300 * 1024
    private const val start_quality = 85
    private const val min_quality = 30
    private const val quality_step = 10

    fun prepare(context: Context, uri: Uri, max_bytes: Int = fallback_max_bytes): ByteArray? {
        val resolver = context.contentResolver
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val rotation = resolver.openInputStream(uri)?.use { exif_rotation(it) } ?: 0
            var sample = 1
            var long_edge = maxOf(bounds.outWidth, bounds.outHeight)
            while (long_edge / (sample * 2) >= max_long_edge) {
                sample *= 2
                long_edge = maxOf(bounds.outWidth, bounds.outHeight)
            }
            val decode = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decode) } ?: return null
            val oriented = rotate(scale_to(decoded, max_long_edge), rotation)
            encode_under(oriented, max_bytes)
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

    fun exif_rotation(stream: java.io.InputStream): Int = try {
        when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    } catch (e: IOException) {
        SafeLog.w("exif read failed", e)
        0
    }

    fun scale_to(source: Bitmap, long_edge: Int): Bitmap {
        val current = maxOf(source.width, source.height)
        if (current <= long_edge) return source
        val ratio = long_edge.toFloat() / current
        val width = maxOf(1, (source.width * ratio).toInt())
        val height = maxOf(1, (source.height * ratio).toInt())
        val scaled = Bitmap.createScaledBitmap(source, width, height, true)
        if (scaled !== source) source.recycle()
        return scaled
    }

    fun rotate(source: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return source
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (rotated !== source) source.recycle()
        return rotated
    }

    fun encode_under(source: Bitmap, max_bytes: Int): ByteArray? {
        var bitmap = source
        while (true) {
            var quality = start_quality
            while (quality >= min_quality) {
                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                if (out.size() <= max_bytes) {
                    bitmap.recycle()
                    return out.toByteArray()
                }
                quality -= quality_step
            }
            val next_edge = maxOf(bitmap.width, bitmap.height) / 2
            if (next_edge < 64) {
                bitmap.recycle()
                return null
            }
            bitmap = scale_to(bitmap, next_edge)
        }
    }
}
