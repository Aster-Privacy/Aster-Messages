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

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.mms.MmsFiles
import org.astermail.messages.sms.model.Attachment
import org.astermail.messages.sms.util.SafeLog

private const val export_max_bytes = 100L * 1024L * 1024L
private const val saved_directory = "Messages"

private fun declared_extension(content_type: String): String =
    MimeTypeMap.getSingleton().getExtensionFromMimeType(content_type)
        ?: content_type.substringAfterLast('/', "bin").filter { it.isLetterOrDigit() }.take(8).ifEmpty { "bin" }

internal fun extension_for(mime: String?): String {
    if (mime.isNullOrBlank()) return "bin"
    return sniffed_media.entries.firstOrNull { it.mime == mime }?.extension ?: declared_extension(mime)
}

private fun stream_capped(input: InputStream, output: OutputStream, limit: Long): Boolean {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var total = 0L
    while (true) {
        val read = input.read(buffer)
        if (read < 0) return true
        total += read
        if (total > limit) return false
        output.write(buffer, 0, read)
    }
}

private fun discard(file: File) {
    if (file.exists() && !file.delete()) SafeLog.w("export copy not deleted")
}

private const val export_keep_ms = 10L * 60L * 1000L

internal fun is_stale_export(name: String, last_modified: Long, cutoff: Long): Boolean =
    name.startsWith("share_") && last_modified < cutoff

private fun purge_old_exports(context: Context) {
    val cutoff = System.currentTimeMillis() - export_keep_ms
    MmsFiles.file(context, "share_probe").parentFile?.listFiles()?.forEach { child ->
        if (is_stale_export(child.name, child.lastModified(), cutoff) && !child.delete()) SafeLog.w("old export not deleted")
    }
}

suspend fun copy_for_export(context: Context, attachment: Attachment): export_file? = withContext(Dispatchers.IO) {
    purge_old_exports(context)
    val target = MmsFiles.file(context, "share_${attachment.part_id}.${declared_extension(attachment.content_type)}")
    try {
        val within_cap = context.contentResolver.openInputStream(Uri.parse(attachment.uri))?.use { input ->
            target.outputStream().use { output -> stream_capped(input, output, export_max_bytes) }
        } ?: return@withContext null
        if (!within_cap) {
            SafeLog.w("attachment copy over cap")
            discard(target)
            return@withContext null
        }
        prepare_export(target, attachment.content_type) ?: run {
            discard(target)
            null
        }
    } catch (e: IOException) {
        SafeLog.w("attachment copy failed", e)
        discard(target)
        null
    } catch (e: SecurityException) {
        SafeLog.w("attachment copy denied", e)
        discard(target)
        null
    }
}

fun export_uri(context: Context, file: File): Uri? = try {
    FileProvider.getUriForFile(context, MmsFiles.authority(context), file)
} catch (e: IllegalArgumentException) {
    SafeLog.w("file provider path not configured", e)
    null
}

suspend fun share_media(context: Context, attachment: Attachment): Boolean {
    val export = copy_for_export(context, attachment) ?: return false
    val uri = export_uri(context, export.file) ?: return false
    val send = Intent(Intent.ACTION_SEND)
        .setType(export.mime)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    val chooser = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return try {
        context.startActivity(chooser)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}

suspend fun copy_media(context: Context, attachment: Attachment, label: String): Boolean {
    val export = copy_for_export(context, attachment) ?: return false
    if (!export.mime.startsWith("image/")) return false
    val uri = export_uri(context, export.file) ?: return false
    return org.astermail.messages.sms.util.sensitive_clipboard.copy_clip(context, ClipData.newUri(context.contentResolver, label, uri))
}

suspend fun save_media(context: Context, attachment: Attachment): Boolean {
    val export = copy_for_export(context, attachment) ?: return false
    return withContext(Dispatchers.IO) {
        val is_video = export.mime.startsWith("video/")
        val collection = if (is_video) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val folder = if (is_video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "messages_${attachment.part_id}.${extension_for(export.mime)}")
            put(MediaStore.MediaColumns.MIME_TYPE, export.mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/$saved_directory")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val target = try {
            resolver.insert(collection, values)
        } catch (e: IllegalArgumentException) {
            SafeLog.w("media store insert rejected", e)
            null
        } catch (e: SecurityException) {
            SafeLog.w("media store insert denied", e)
            null
        } ?: return@withContext false
        try {
            val written = export.file.inputStream().use { input ->
                resolver.openOutputStream(target)?.use { output -> input.copyTo(output) } != null
            }
            if (!written) {
                resolver.delete(target, null, null)
                return@withContext false
            }
            resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            true
        } catch (e: IOException) {
            SafeLog.w("media save failed", e)
            resolver.delete(target, null, null)
            false
        } catch (e: SecurityException) {
            SafeLog.w("media save denied", e)
            resolver.delete(target, null, null)
            false
        } finally {
            discard(export.file)
        }
    }
}

class media_details(val size_bytes: Long?, val width: Int, val height: Int, val mime: String?)

suspend fun read_media_details(context: Context, attachment: Attachment): media_details = withContext(Dispatchers.IO) {
    val uri = Uri.parse(attachment.uri)
    val size = try {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize.takeIf { bytes -> bytes > 0L } }
    } catch (e: IOException) {
        null
    } catch (e: RuntimeException) {
        null
    }
    val header = read_media_header(context, uri)
    val mime = header?.type?.mime ?: attachment.content_type.takeIf { it.startsWith("video/") }
    var width = 0
    var height = 0
    try {
        if (header?.type?.is_image == true) {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            width = options.outWidth.coerceAtLeast(0)
            height = options.outHeight.coerceAtLeast(0)
        } else if (attachment.content_type.startsWith("video/")) {
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(context, uri)
                val raw_w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val raw_h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                val (w, h) = oriented_size(raw_w, raw_h, rotation)
                width = w
                height = h
            }
        }
    } catch (e: IOException) {
        SafeLog.w("media details unavailable", e)
    } catch (e: RuntimeException) {
        SafeLog.w("media details rejected", e)
    }
    media_details(size, width, height, mime)
}
