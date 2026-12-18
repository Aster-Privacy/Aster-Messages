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

package org.astermail.messages.sms.notify

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.IconCompat
import org.astermail.messages.sms.ui.components.avatar_colors_for
import org.astermail.messages.sms.ui.components.avatar_initial
import org.astermail.messages.sms.util.SafeLog
import java.io.IOException

class NotificationAvatars(private val context: Context) {
    private class Rendered(val person_bitmap: Bitmap, val person: IconCompat, val shortcut: IconCompat)

    private val cache = LruCache<String, Rendered>(cache_size)

    fun person_icon(seed: String, title: String, photo_uri: String?): IconCompat = render(seed, title, photo_uri).person

    fun person_bitmap(seed: String, title: String, photo_uri: String?): Bitmap = render(seed, title, photo_uri).person_bitmap

    fun shortcut_icon(seed: String, title: String, photo_uri: String?): IconCompat = render(seed, title, photo_uri).shortcut

    fun clear() = cache.evictAll()

    private fun render(seed: String, title: String, photo_uri: String?): Rendered {
        val key = "$seed|$title|${photo_uri.orEmpty()}"
        cache.get(key)?.let { return it }
        val photo = photo_uri?.let(::load_photo)
        val person = if (photo != null) circle_photo(photo, person_px) else monogram(seed, title, person_px, 1f, true)
        val adaptive = if (photo != null) square_photo(photo, adaptive_px) else monogram(seed, title, adaptive_px, adaptive_safe_fraction, false)
        val rendered = Rendered(person, IconCompat.createWithBitmap(person), IconCompat.createWithAdaptiveBitmap(adaptive))
        cache.put(key, rendered)
        return rendered
    }

    private fun load_photo(uri: String): Bitmap? = try {
        val parsed = Uri.parse(uri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            null
        } else {
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= adaptive_px && bounds.outHeight / (sample * 2) >= adaptive_px) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it, null, options) }
        }
    } catch (e: IOException) {
        SafeLog.w("contact photo unavailable: ${e.javaClass.simpleName}")
        null
    } catch (e: SecurityException) {
        SafeLog.w("contact photo denied")
        null
    } catch (e: IllegalArgumentException) {
        SafeLog.w("contact photo unreadable")
        null
    }

    private fun square_photo(source: Bitmap, size: Int): Bitmap {
        val side = minOf(source.width, source.height)
        val x = (source.width - side) / 2
        val y = (source.height - side) / 2
        val cropped = Bitmap.createBitmap(source, x, y, side, side)
        return Bitmap.createScaledBitmap(cropped, size, size, true)
    }

    private fun circle_photo(source: Bitmap, size: Int): Bitmap {
        val square = square_photo(source, size)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        Canvas(out).drawOval(RectF(0f, 0f, size.toFloat(), size.toFloat()), paint)
        return out
    }

    private fun monogram(seed: String, title: String, size: Int, safe_fraction: Float, round: Boolean): Bitmap {
        val colors = avatar_colors_for(seed)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val background = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.background.toArgb() }
        val bounds = RectF(0f, 0f, size.toFloat(), size.toFloat())
        if (round) canvas.drawOval(bounds, background) else canvas.drawRect(bounds, background)
        val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.foreground.toArgb() }
        val inner = size * safe_fraction
        val center = size / 2f
        val initial = if (title.any { it.isLetter() }) avatar_initial(title) else ""
        if (initial.isNotEmpty()) {
            glyph.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            glyph.textAlign = Paint.Align.CENTER
            glyph.textSize = inner * initial_scale
            val metrics = glyph.fontMetrics
            canvas.drawText(initial, center, center - (metrics.ascent + metrics.descent) / 2f, glyph)
        } else {
            val head = inner * 0.17f
            canvas.drawCircle(center, center - inner * 0.1f, head, glyph)
            val body = RectF(center - inner * 0.3f, center + inner * 0.12f, center + inner * 0.3f, center + inner * 0.58f)
            canvas.drawArc(body, 180f, 180f, true, glyph)
        }
        return out
    }

    private companion object {
        const val cache_size = 32
        const val person_px = 192
        const val adaptive_px = 288
        const val adaptive_safe_fraction = 72f / 108f
        const val initial_scale = 0.46f
    }
}
