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
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import org.astermail.messages.sms.util.SafeLog
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

object MmsFiles {
    private const val directory = "mms"
    private val phone_packages = listOf("com.android.phone", "com.android.mms.service")

    fun authority(context: Context): String = "${context.packageName}.mms"

    fun file(context: Context, name: String): File {
        val dir = File(context.cacheDir, directory)
        if (!dir.exists() && !dir.mkdirs()) SafeLog.w("mms cache dir missing")
        return File(dir, name)
    }

    fun write(context: Context, name: String, bytes: ByteArray): File? {
        val target = file(context, name)
        return try {
            target.outputStream().use { it.write(bytes) }
            target
        } catch (e: IOException) {
            SafeLog.e("mms file write failed", e)
            null
        }
    }

    const val max_pdu_bytes = 8 * 1024 * 1024

    fun read(file: File, limit: Int = max_pdu_bytes): ByteArray? = try {
        if (!file.exists()) {
            null
        } else if (file.length() > limit) {
            SafeLog.w("mms file over size limit")
            null
        } else {
            file.inputStream().use { read_capped(it, limit, truncate = false) }
        }
    } catch (e: IOException) {
        SafeLog.e("mms file read failed", e)
        null
    }

    fun read_capped(input: InputStream, limit: Int, truncate: Boolean): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            if (total + n > limit) {
                if (!truncate) return null
                out.write(buffer, 0, limit - total)
                break
            }
            total += n
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    fun phone_grant_flags(writable: Boolean): Int =
        if (writable) Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION else Intent.FLAG_GRANT_READ_URI_PERMISSION

    fun shared_uri(context: Context, file: File): Uri? = try {
        FileProvider.getUriForFile(context, authority(context), file)
    } catch (e: IllegalArgumentException) {
        SafeLog.e("file provider path not configured", e)
        null
    }

    fun phone_uri(context: Context, file: File, writable: Boolean): Uri? = try {
        val uri = FileProvider.getUriForFile(context, authority(context), file)
        val flags = phone_grant_flags(writable)
        phone_packages.forEach { pkg ->
            try {
                context.grantUriPermission(pkg, uri, flags)
            } catch (e: SecurityException) {
                SafeLog.w("uri grant denied for phone process", e)
            } catch (e: IllegalArgumentException) {
                SafeLog.w("uri grant failed for phone process", e)
            }
        }
        uri
    } catch (e: IllegalArgumentException) {
        SafeLog.e("file provider path not configured", e)
        null
    }

    fun release(context: Context, file: File?) {
        val uri = file?.let {
            try {
                FileProvider.getUriForFile(context, authority(context), it)
            } catch (e: IllegalArgumentException) {
                null
            }
        }
        release(context, uri, file)
    }

    fun release(context: Context, uri: Uri?, file: File?) {
        if (uri != null) {
            try {
                context.revokeUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } catch (e: SecurityException) {
                SafeLog.w("uri revoke denied", e)
            }
        }
        if (file != null && file.exists() && !file.delete()) SafeLog.w("mms temp file not deleted")
        if (file != null) {
            val marker = handed_marker(file)
            if (marker.exists() && !marker.delete()) SafeLog.w("mms marker not deleted")
        }
    }

    const val handed_suffix = ".handed"

    fun handed_marker(file: File): File = File(file.parentFile, file.name + handed_suffix)

    fun mark_handed(file: File) {
        try {
            if (!handed_marker(file).createNewFile()) SafeLog.w("mms marker exists")
        } catch (e: java.io.IOException) {
            SafeLog.w("mms marker not written", e)
        }
    }

    fun is_send_file_for(name: String, message_id: Long): Boolean =
        name.startsWith("send_${message_id}_") && name.endsWith(".pdu")

    enum class send_state { none, waiting, expired }

    const val send_timeout_ms = 900_000L

    fun send_state_for(newest_age_ms: Long?, timeout_ms: Long = send_timeout_ms): send_state = when {
        newest_age_ms == null -> send_state.none
        newest_age_ms < timeout_ms -> send_state.waiting
        else -> send_state.expired
    }

    fun newest_handed_age(entries: Map<String, Long>, message_id: Long, now_ms: Long): Long? {
        val newest = entries.filter { (name, _) -> is_send_file_for(name, message_id) && (name + handed_suffix) in entries }
            .values.maxOrNull() ?: return null
        return (now_ms - newest).coerceAtLeast(0L)
    }

    fun send_in_flight(context: Context, message_id: Long, now_ms: Long = System.currentTimeMillis()): send_state {
        val entries = File(context.cacheDir, directory).listFiles()?.associate { it.name to it.lastModified() } ?: emptyMap()
        return send_state_for(newest_handed_age(entries, message_id, now_ms))
    }

    fun clear_send_files(context: Context, message_id: Long) {
        File(context.cacheDir, directory).listFiles()?.forEach { child ->
            if (is_send_file_for(child.name, message_id)) release(context, child)
        }
    }

    fun purge_stale(context: Context, referenced: Set<String> = emptySet(), older_than_ms: Long = 86_400_000L) {
        val dir = File(context.cacheDir, directory)
        val cutoff = System.currentTimeMillis() - older_than_ms
        dir.listFiles()?.forEach { child ->
            if (!should_purge(child.name, child.lastModified(), cutoff, referenced)) return@forEach
            if (!child.delete()) SafeLog.w("stale mms file not deleted")
        }
    }

    fun should_purge(name: String, last_modified: Long, cutoff: Long, referenced: Set<String>): Boolean =
        last_modified < cutoff && name !in referenced

    fun referenced_names(uris: Collection<String>): Set<String> =
        uris.mapNotNull { file_name_of(it) }.toSet()

    fun file_name_of(uri: String): String? {
        val path = uri.substringBefore('?').substringBefore('#').trimEnd('/')
        return path.substringAfterLast('/').takeIf { it.isNotEmpty() }
    }
}
