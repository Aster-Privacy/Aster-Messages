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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.send.strip_gif_metadata
import org.astermail.messages.sms.send.strip_png_metadata
import org.astermail.messages.sms.send.strip_webp_metadata
import org.astermail.messages.sms.send.strip_mp4_metadata_file
import org.astermail.messages.sms.util.SafeLog

private const val base_max_pixels = 8_000_000L
private const val tile_cache_bytes = 32 * 1024 * 1024
private const val reencode_quality = 92

sealed interface photo_load {
    data object loading : photo_load
    data object failed : photo_load
    class still(
        val base: ImageBitmap,
        val oriented_w: Int,
        val oriented_h: Int,
        val region: region_source?,
    ) : photo_load
    class animated(val oriented_w: Int, val oriented_h: Int) : photo_load
}

class media_header(val type: sniffed_media, val bytes: ByteArray)

fun read_media_header(context: Context, uri: Uri): media_header? = try {
    context.contentResolver.openInputStream(uri)?.use { input ->
        val buffer = ByteArray(sniff_header_bytes)
        var filled = 0
        while (filled < buffer.size) {
            val read = input.read(buffer, filled, buffer.size - filled)
            if (read < 0) break
            filled += read
        }
        val bytes = buffer.copyOf(filled)
        media_header(sniff_media(bytes), bytes)
    }
} catch (e: IOException) {
    SafeLog.w("media header read failed", e)
    null
} catch (e: RuntimeException) {
    SafeLog.w("media header unavailable", e)
    null
}

private fun read_bounds(context: Context, uri: Uri): Pair<Int, Int>? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    if (options.outWidth <= 0 || options.outHeight <= 0) return null
    return options.outWidth to options.outHeight
}

private fun read_orientation(context: Context, uri: Uri, type: sniffed_media): Int {
    if (type == sniffed_media.gif || type == sniffed_media.bmp) return ExifInterface.ORIENTATION_NORMAL
    return try {
        context.contentResolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
    } catch (e: IOException) {
        ExifInterface.ORIENTATION_NORMAL
    } catch (e: RuntimeException) {
        ExifInterface.ORIENTATION_NORMAL
    }
}

private fun orientation_matrix(orientation: Int): Matrix? {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.setRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.setRotate(-90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
        else -> return null
    }
    return matrix
}

private fun apply_matrix(bitmap: Bitmap, matrix: Matrix?): Bitmap {
    if (matrix == null) return bitmap
    val turned = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (turned !== bitmap) bitmap.recycle()
    return turned
}

private fun open_region_decoder(context: Context, uri: Uri): BitmapRegionDecoder? =
    context.contentResolver.openInputStream(uri)?.use { input -> new_region_decoder(input) }

private fun new_region_decoder(input: InputStream): BitmapRegionDecoder? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        BitmapRegionDecoder.newInstance(input)
    } else {
        @Suppress("DEPRECATION")
        BitmapRegionDecoder.newInstance(input, false)
    }

suspend fun load_photo(context: Context, uri_text: String, max_dim: Int): photo_load = withContext(Dispatchers.IO) {
    val uri = Uri.parse(uri_text)
    try {
        val header = read_media_header(context, uri) ?: return@withContext photo_load.failed
        if (!header.type.is_image) return@withContext photo_load.failed
        val (raw_w, raw_h) = read_bounds(context, uri) ?: return@withContext photo_load.failed
        if (!is_decode_allowed(header.type, header.bytes, raw_w, raw_h)) return@withContext photo_load.failed
        val pixels = raw_w.toLong() * raw_h.toLong()
        if (is_animated_kind(header.type, header.bytes)) {
            return@withContext photo_load.animated(raw_w, raw_h)
        }
        val orientation = read_orientation(context, uri, header.type)
        val sample = sample_size_for(raw_w, raw_h, max_dim, base_max_pixels)
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: return@withContext photo_load.failed
        val base = apply_matrix(decoded, orientation_matrix(orientation))
        val rotation = exif_rotation(orientation)
        val (oriented_w, oriented_h) = oriented_size(raw_w, raw_h, rotation)
        val wants_region = is_region_decodable(header.type) &&
            !exif_flipped(orientation) &&
            pixels <= max_image_pixels &&
            (oriented_w > base.width * 1.2f || oriented_h > base.height * 1.2f)
        val region = if (wants_region) {
            try {
                open_region_decoder(context, uri)?.let { region_source(it, raw_w, raw_h, rotation) }
            } catch (e: IOException) {
                SafeLog.w("region decoder unavailable", e)
                null
            } catch (e: RuntimeException) {
                SafeLog.w("region decoder rejected", e)
                null
            }
        } else {
            null
        }
        photo_load.still(base.asImageBitmap(), oriented_w, oriented_h, region)
    } catch (e: IOException) {
        SafeLog.w("photo decode failed", e)
        photo_load.failed
    } catch (e: RuntimeException) {
        SafeLog.w("photo decode rejected", e)
        photo_load.failed
    } catch (e: OutOfMemoryError) {
        SafeLog.w("photo decode out of memory")
        photo_load.failed
    }
}

class region_source(
    private val decoder: BitmapRegionDecoder,
    private val raw_w: Int,
    private val raw_h: Int,
    private val rotation: Int,
) {
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)

    @Volatile
    private var closed = false

    fun decode(box: int_box, sample: Int): Bitmap? {
        if (closed) return null
        val raw = oriented_to_raw(box, rotation, raw_w, raw_h)
        val rect = Rect(
            raw.left.coerceIn(0, raw_w),
            raw.top.coerceIn(0, raw_h),
            raw.right.coerceIn(0, raw_w),
            raw.bottom.coerceIn(0, raw_h),
        )
        if (rect.width() <= 0 || rect.height() <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return try {
            val tile = decoder.decodeRegion(rect, options) ?: return null
            if (rotation == 0) tile else apply_matrix(tile, Matrix().apply { setRotate(rotation.toFloat()) })
        } catch (e: IllegalArgumentException) {
            null
        } catch (e: IllegalStateException) {
            null
        } catch (e: OutOfMemoryError) {
            SafeLog.w("tile decode out of memory")
            null
        }
    }

    fun close() {
        CoroutineScope(dispatcher).launch {
            closed = true
            decoder.recycle()
        }
    }
}

class decoded_tile(val spec: tile_spec, val image: ImageBitmap, val bytes: Int)

@Stable
class tile_store {
    private val cache = object : LruCache<Long, decoded_tile>(tile_cache_bytes) {
        override fun sizeOf(key: Long, value: decoded_tile): Int = value.bytes
    }
    var ready by mutableStateOf<List<decoded_tile>>(emptyList())
        private set

    fun get(key: Long): decoded_tile? = cache.get(key)

    fun put(tile: decoded_tile) {
        cache.put(tile.spec.key, tile)
    }

    fun show(plan: tile_plan?) {
        if (plan == null) {
            ready = emptyList()
            return
        }
        val fresh = plan.tiles.mapNotNull { cache.get(it.key) }
        ready = if (fresh.size == plan.tiles.size) {
            fresh
        } else {
            ready.filter { it.spec.sample != plan.sample }.sortedByDescending { it.spec.sample } + fresh
        }
    }

    fun clear() {
        ready = emptyList()
        cache.evictAll()
    }
}

private val gps_tags = listOf(
    ExifInterface.TAG_GPS_VERSION_ID,
    ExifInterface.TAG_GPS_LATITUDE,
    ExifInterface.TAG_GPS_LATITUDE_REF,
    ExifInterface.TAG_GPS_LONGITUDE,
    ExifInterface.TAG_GPS_LONGITUDE_REF,
    ExifInterface.TAG_GPS_ALTITUDE,
    ExifInterface.TAG_GPS_ALTITUDE_REF,
    ExifInterface.TAG_GPS_TIMESTAMP,
    ExifInterface.TAG_GPS_DATESTAMP,
    ExifInterface.TAG_GPS_SATELLITES,
    ExifInterface.TAG_GPS_STATUS,
    ExifInterface.TAG_GPS_MEASURE_MODE,
    ExifInterface.TAG_GPS_DOP,
    ExifInterface.TAG_GPS_SPEED,
    ExifInterface.TAG_GPS_SPEED_REF,
    ExifInterface.TAG_GPS_TRACK,
    ExifInterface.TAG_GPS_TRACK_REF,
    ExifInterface.TAG_GPS_IMG_DIRECTION,
    ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
    ExifInterface.TAG_GPS_MAP_DATUM,
    ExifInterface.TAG_GPS_DEST_LATITUDE,
    ExifInterface.TAG_GPS_DEST_LATITUDE_REF,
    ExifInterface.TAG_GPS_DEST_LONGITUDE,
    ExifInterface.TAG_GPS_DEST_LONGITUDE_REF,
    ExifInterface.TAG_GPS_DEST_BEARING,
    ExifInterface.TAG_GPS_DEST_BEARING_REF,
    ExifInterface.TAG_GPS_DEST_DISTANCE,
    ExifInterface.TAG_GPS_DEST_DISTANCE_REF,
    ExifInterface.TAG_GPS_PROCESSING_METHOD,
    ExifInterface.TAG_GPS_AREA_INFORMATION,
    ExifInterface.TAG_GPS_DIFFERENTIAL,
    "GPSHPositioningError",
)

private val identity_tags = listOf(
    "CameraOwnerName",
    "BodySerialNumber",
    "LensSerialNumber",
    ExifInterface.TAG_IMAGE_UNIQUE_ID,
    ExifInterface.TAG_ARTIST,
    ExifInterface.TAG_USER_COMMENT,
    ExifInterface.TAG_MAKER_NOTE,
)

private fun has_location(file: File): Boolean = try {
    val exif = ExifInterface(file.absolutePath)
    exif.getLatLong(FloatArray(2)) || gps_tags.any { exif.getAttribute(it) != null }
} catch (e: IOException) {
    false
} catch (e: RuntimeException) {
    false
} catch (e: OutOfMemoryError) {
    SafeLog.w("exif read out of memory")
    true
}

private fun strip_in_place(file: File): Boolean = try {
    val exif = ExifInterface(file.absolutePath)
    (gps_tags + identity_tags).forEach { exif.setAttribute(it, null) }
    exif.saveAttributes()
    !has_location(file)
} catch (e: IOException) {
    SafeLog.w("exif strip failed", e)
    false
} catch (e: RuntimeException) {
    SafeLog.w("exif strip unsupported", e)
    false
} catch (e: OutOfMemoryError) {
    SafeLog.w("exif strip out of memory")
    false
}

private fun reencode_clean(file: File, type: sniffed_media, header: ByteArray): export_file? {
    val (raw_w, raw_h) = BitmapFactory.Options().apply { inJustDecodeBounds = true }.let { options ->
        BitmapFactory.decodeFile(file.absolutePath, options)
        options.outWidth to options.outHeight
    }
    if (raw_w <= 0 || raw_h <= 0 || !is_decode_allowed(type, header, raw_w, raw_h)) return null
    val sample = sample_size_for(raw_w, raw_h, Int.MAX_VALUE, max_image_pixels / 2)
    var target: File? = null
    val written = try {
        val decoded = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val clean_type = if (type == sniffed_media.png || decoded.hasAlpha()) sniffed_media.png else sniffed_media.jpeg
        val oriented = apply_matrix(decoded, orientation_matrix(read_file_orientation(file)))
        val format = if (clean_type == sniffed_media.png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val output = File(file.parentFile, file.nameWithoutExtension + "_clean." + clean_type.extension)
        target = output
        val compressed = output.outputStream().use { oriented.compress(format, reencode_quality, it) }
        oriented.recycle()
        if (compressed) export_file(output, clean_type.mime ?: "image/jpeg") else null
    } catch (e: IOException) {
        SafeLog.w("clean re-encode failed", e)
        null
    } catch (e: OutOfMemoryError) {
        SafeLog.w("clean re-encode out of memory")
        null
    }
    if (written == null && target?.exists() == true && target?.delete() != true) SafeLog.w("clean copy not deleted")
    return written
}

private fun read_file_orientation(file: File): Int = try {
    ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
} catch (e: IOException) {
    ExifInterface.ORIENTATION_NORMAL
} catch (e: RuntimeException) {
    ExifInterface.ORIENTATION_NORMAL
} catch (e: OutOfMemoryError) {
    ExifInterface.ORIENTATION_NORMAL
}

class export_file(val file: File, val mime: String)

private const val max_strip_bytes = 16L * 1024L * 1024L
private val xmp_markers = listOf("<x:xmpmeta", "http://ns.adobe.com/xap/1.0/", "XML:com.adobe.xmp").map { it.toByteArray(Charsets.ISO_8859_1) }

private fun strip_file(file: File, type: sniffed_media): Boolean = try {
    if (file.length() > max_strip_bytes) {
        false
    } else {
        val clean = when (type) {
            sniffed_media.gif -> strip_gif_metadata(file.readBytes())
            sniffed_media.webp -> strip_webp_metadata(file.readBytes())
            sniffed_media.png -> strip_png_metadata(file.readBytes())
            else -> null
        }
        if (clean == null) false else {
            file.writeBytes(clean)
            true
        }
    }
} catch (e: IOException) {
    SafeLog.w("image strip failed", e)
    false
} catch (e: OutOfMemoryError) {
    SafeLog.w("image strip out of memory")
    false
}

private fun is_upright(file: File): Boolean =
    read_file_orientation(file).let { it == ExifInterface.ORIENTATION_NORMAL || it == ExifInterface.ORIENTATION_UNDEFINED }

private fun file_has_xmp(file: File): Boolean = try {
    file.inputStream().use { stream_has_xmp(it) }
} catch (e: IOException) {
    true
}

internal fun stream_has_xmp(input: InputStream): Boolean {
    val overlap = xmp_markers.maxOf { it.size } - 1
    val buffer = ByteArray(64 * 1024 + overlap)
    var kept = 0
    while (true) {
        val read = input.read(buffer, kept, buffer.size - kept)
        if (read < 0) return false
        val filled = kept + read
        if (xmp_markers.any { marker -> index_of(buffer, filled, marker) >= 0 }) return true
        kept = minOf(overlap, filled)
        System.arraycopy(buffer, filled - kept, buffer, 0, kept)
    }
}

private fun index_of(buffer: ByteArray, length: Int, marker: ByteArray): Int {
    var i = 0
    while (i + marker.size <= length) {
        var j = 0
        while (j < marker.size && buffer[i + j] == marker[j]) j++
        if (j == marker.size) return i
        i++
    }
    return -1
}

fun prepare_export(source: File, declared_type: String): export_file? {
    val header = try {
        source.inputStream().use { input ->
            val buffer = ByteArray(sniff_header_bytes)
            val read = input.read(buffer).coerceAtLeast(0)
            buffer.copyOf(read)
        }
    } catch (e: IOException) {
        return null
    }
    val type = sniff_media(header)
    if (declared_type.startsWith("video/")) {
        val video_mime = type.mime?.takeIf { type.is_video } ?: return null
        if (type != sniffed_media.webm && !strip_mp4_metadata_file(source)) return null
        return export_file(source, video_mime)
    }
    if (!type.is_image) return null
    val mime = type.mime ?: return null
    if (type == sniffed_media.bmp) return export_file(source, mime)
    if (type == sniffed_media.gif) return if (strip_file(source, type)) export_file(source, mime) else null
    val keeps_look = is_animated_kind(type, header) || is_upright(source)
    if (keeps_look && strip_file(source, type) && !file_has_xmp(source)) return export_file(source, mime)
    if (is_exif_writable(type) && strip_in_place(source) && !file_has_xmp(source)) return export_file(source, mime)
    val clean = reencode_clean(source, type, header) ?: return null
    if (!source.delete()) SafeLog.w("unclean copy not deleted")
    return clean
}
