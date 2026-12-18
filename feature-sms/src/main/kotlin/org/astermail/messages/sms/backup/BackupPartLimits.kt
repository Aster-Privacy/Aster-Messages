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

package org.astermail.messages.sms.backup

object BackupPartLimits {
    const val max_part_bytes = 5L * 1024L * 1024L
    const val max_message_bytes = 20L * 1024L * 1024L
    const val max_text_chars = 128 * 1024

    fun decoded_size(data: String): Long {
        val padding = data.takeLast(2).count { it == '=' }
        return (data.length.toLong() / 4L) * 3L - padding
    }

    fun admit(parts: List<BackupMmsPart>): List<BackupMmsPart> {
        var total = 0L
        return parts.mapNotNull { part ->
            val text = part.text?.take(max_text_chars)
            val data = part.data
            val size = data?.let { decoded_size(it) } ?: 0L
            val fits = data != null && size <= max_part_bytes && total + size <= max_message_bytes
            if (fits) total += size
            when {
                data == null || fits -> part.copy(text = text)
                text != null -> part.copy(text = text, data = null)
                else -> null
            }
        }
    }
}
