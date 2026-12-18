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

package org.astermail.messages.sms.ui.composer

import android.content.ActivityNotFoundException
import org.astermail.android.design.components.app_toast
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.TransferableContent
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.R
import org.astermail.messages.sms.mms.MmsFiles
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.ui.media.pasted_media_kind
import org.astermail.messages.sms.ui.media.read_header
import org.astermail.messages.sms.ui.media.sender_granted_read

private const val max_received_bytes = 25L * 1024L * 1024L
private const val picker_guard_ms = 800L
private const val recent_gif_limit = 48
private val accepted_media = listOf("image/gif", "image/png", "image/webp", "image/jpeg", "video/mp4")
private val mms_part_uri: Uri by lazy { Uri.parse("content://mms/part") }

private val copy_sequence = AtomicInteger()

private val private_authorities = setOf(
    "mms", "sms", "mms-sms", "telephony", "icc", "call_log", "contacts", "com.android.contacts",
    "com.android.calendar", "user_dictionary", "settings", "downloads",
)

fun pasted_media_allowed(scheme: String?, authority: String?, own_package: String): Boolean {
    if (!scheme.equals("content", ignoreCase = true)) return false
    if (authority.isNullOrBlank()) return false
    val host = authority.substringAfterLast('@').lowercase(Locale.ROOT)
    if (host.isEmpty() || host in private_authorities) return false
    val own = own_package.lowercase(Locale.ROOT)
    return host != own && !host.startsWith("$own.")
}

private fun discard_copy(file: File?) {
    if (file != null && file.exists() && !file.delete()) SafeLog.w("rich content file not deleted")
}

private fun copy_to_cache(context: Context, source: Uri): String? {
    var target: File? = null
    return try {
        val input = context.contentResolver.openInputStream(source) ?: return null
        val file = input.use { stream ->
            val header = read_header(stream)
            val kind = pasted_media_kind(header) ?: throw IOException("rich content type not supported")
            val file = MmsFiles.file(context, "rich_${System.currentTimeMillis()}_${copy_sequence.incrementAndGet()}.${kind.extension}")
            target = file
            var total = header.size.toLong()
            file.outputStream().use { out ->
                out.write(header)
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > max_received_bytes) throw IOException("rich content too large")
                    out.write(buffer, 0, read)
                }
            }
            file
        }
        MmsFiles.shared_uri(context, file)?.toString()
    } catch (e: IOException) {
        SafeLog.w("rich content copy failed", e)
        discard_copy(target)
        null
    } catch (e: SecurityException) {
        SafeLog.w("rich content not readable", e)
        discard_copy(target)
        null
    } catch (e: RuntimeException) {
        SafeLog.w("rich content provider failed", e)
        discard_copy(target)
        null
    }
}

@Composable
fun remember_composer_media_import(on_attachment: (String) -> Unit): (Uri, String?) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(on_attachment)
    return remember(context, scope) {
        { uri: Uri, _: String? ->
            scope.launch {
                val local = withContext(Dispatchers.IO) { copy_to_cache(context.applicationContext, uri) }
                if (local != null) {
                    latest(local)
                } else {
                    app_toast.show(context.applicationContext, R.string.composer_attach_failed)
                }
            }
            Unit
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun mime_of(content: TransferableContent, uri: Uri, context: Context): String? {
    val description = content.clipMetadata.clipDescription
    val declared = accepted_media.firstOrNull { description.hasMimeType(it) }
    return declared ?: context.contentResolver.getType(uri)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.composer_content_receiver(on_media: ((Uri, String?) -> Unit)?): Modifier {
    if (on_media == null) return this
    val context = LocalContext.current
    val latest by rememberUpdatedState(on_media)
    val listener = remember(context) {
        ReceiveContentListener { content ->
            val has_media = content.hasMediaType(MediaType.Image) || content.hasMediaType(MediaType("video/*"))
            if (!has_media) return@ReceiveContentListener content
            content.consume { item ->
                val uri = item.uri ?: return@consume false
                if (!pasted_media_allowed(uri.scheme, uri.authority, context.packageName)) return@consume false
                if (!sender_granted_read(context, uri)) return@consume false
                val mime = try {
                    mime_of(content, uri, context)
                } catch (e: RuntimeException) {
                    SafeLog.w("rich content type unavailable", e)
                    null
                }
                if (mime == null || accepted_media.none { it == mime }) return@consume false
                latest(uri, mime)
                true
            }
        }
    }
    return this.contentReceiver(listener)
}

@Composable
fun remember_gif_picker(on_attachment: (String) -> Unit): () -> Unit {
    val latest by rememberUpdatedState(on_attachment)
    val guard = remember { LongArray(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        guard[0] = 0L
        if (uri != null) latest(uri.toString())
    }
    return remember(launcher) {
        {
            val now = SystemClock.elapsedRealtime()
            if (now - guard[0] > picker_guard_ms) {
                guard[0] = now
                try {
                    launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.SingleMimeType("image/gif")))
                } catch (e: ActivityNotFoundException) {
                    guard[0] = 0L
                    SafeLog.w("gif picker unavailable", e)
                }
            }
        }
    }
}

fun load_recent_gifs(context: Context, limit: Int = recent_gif_limit): List<String> {
    val found = ArrayList<String>()
    try {
        context.contentResolver.query(
            mms_part_uri,
            arrayOf("_id"),
            "ct = ?",
            arrayOf("image/gif"),
            "_id DESC",
        )?.use { cursor ->
            val id_column = cursor.getColumnIndex("_id")
            if (id_column < 0) return found
            while (cursor.moveToNext() && found.size < limit) {
                found.add(Uri.withAppendedPath(mms_part_uri, cursor.getLong(id_column).toString()).toString())
            }
        }
    } catch (e: SecurityException) {
        SafeLog.w("recent gif query denied", e)
    } catch (e: IllegalArgumentException) {
        SafeLog.w("recent gif query failed", e)
    } catch (e: IllegalStateException) {
        SafeLog.w("recent gif query failed", e)
    }
    return found
}
