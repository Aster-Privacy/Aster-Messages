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

package org.astermail.messages.sms.schedule

import android.content.Context
import android.net.Uri
import org.astermail.messages.sms.util.SafeLog
import java.io.File
import java.io.IOException

object ScheduledAttachments {
    private const val directory = "scheduled"
    private const val max_name_length = 64

    fun dir(context: Context, id: Long): File = File(File(context.filesDir, directory), id.toString())

    fun adopt(context: Context, id: Long, attachments: List<String>): List<String> {
        if (attachments.isEmpty()) return attachments
        val target_dir = dir(context, id)
        if (!target_dir.exists() && !target_dir.mkdirs()) {
            SafeLog.w("scheduled attachment dir missing")
            return attachments
        }
        return attachments.mapIndexed { index, raw -> adopt_one(context, target_dir, index, raw) ?: raw }
    }

    fun is_owned(dir_path: String, raw: String): Boolean {
        if (!raw.startsWith("file:")) return false
        val path = Uri.parse(raw).path ?: return false
        val normalized = File(path).normalize().path
        return normalized.startsWith(File(dir_path).normalize().path + File.separator)
    }

    fun missing(attachments: List<String>): Boolean = attachments.any { raw ->
        raw.startsWith("file:") && Uri.parse(raw).path?.let { !File(it).exists() } != false
    }

    fun release(context: Context, id: Long) {
        val target = dir(context, id)
        if (target.exists() && !target.deleteRecursively()) SafeLog.w("scheduled attachment dir not deleted")
    }

    fun file_name(index: Int, last_segment: String?): String {
        val cleaned = last_segment.orEmpty()
            .substringAfterLast('/')
            .filter { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' }
            .trimStart('.')
            .takeLast(max_name_length)
        return "${index}_" + cleaned.ifEmpty { "attachment" }
    }

    private fun adopt_one(context: Context, target_dir: File, index: Int, raw: String): String? {
        if (is_owned(target_dir.absolutePath, raw)) return raw
        val source = Uri.parse(raw)
        val target = File(target_dir, file_name(index, source.lastPathSegment))
        return try {
            val copied = context.contentResolver.openInputStream(source)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
                true
            } ?: false
            if (copied) Uri.fromFile(target).toString() else null
        } catch (e: IOException) {
            SafeLog.w("scheduled attachment copy failed", e)
            null
        } catch (e: SecurityException) {
            SafeLog.w("scheduled attachment copy denied", e)
            null
        } catch (e: IllegalArgumentException) {
            SafeLog.w("scheduled attachment uri invalid", e)
            null
        }
    }
}
