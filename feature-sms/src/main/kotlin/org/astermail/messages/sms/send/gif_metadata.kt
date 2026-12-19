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

import java.io.ByteArrayOutputStream

private val gif_kept_applications = setOf("NETSCAPE2.0", "ANIMEXTS1.0")
private const val gif_comment_label = 0xFE
private const val gif_application_label = 0xFF

fun strip_gif_metadata(bytes: ByteArray): ByteArray? {
    if (bytes.size < 13) return null
    val signature = String(bytes, 0, 6, Charsets.ISO_8859_1)
    if (signature != "GIF87a" && signature != "GIF89a") return null
    val out = ByteArrayOutputStream(bytes.size)
    var at = 13
    val packed = bytes[10].toInt() and 0xFF
    if ((packed and 0x80) != 0) at += 3 * (1 shl ((packed and 0x07) + 1))
    if (at > bytes.size) return null
    out.write(bytes, 0, at)
    while (at < bytes.size) {
        when (bytes[at].toInt() and 0xFF) {
            0x3B -> {
                out.write(0x3B)
                return out.toByteArray()
            }
            0x21 -> {
                if (at + 2 > bytes.size) return null
                val label = bytes[at + 1].toInt() and 0xFF
                val end = skip_sub_blocks(bytes, at + 2) ?: return null
                if (keep_extension(bytes, at, label)) out.write(bytes, at, end - at)
                at = end
            }
            0x2C -> {
                if (at + 10 > bytes.size) return null
                val local = bytes[at + 9].toInt() and 0xFF
                var data = at + 10
                if ((local and 0x80) != 0) data += 3 * (1 shl ((local and 0x07) + 1))
                if (data + 1 > bytes.size) return null
                val end = skip_sub_blocks(bytes, data + 1) ?: return null
                out.write(bytes, at, end - at)
                at = end
            }
            else -> return null
        }
    }
    return null
}

private fun keep_extension(bytes: ByteArray, at: Int, label: Int): Boolean = when (label) {
    gif_comment_label -> false
    gif_application_label -> {
        val size = bytes[at + 2].toInt() and 0xFF
        size == 11 && at + 14 <= bytes.size && String(bytes, at + 3, 11, Charsets.ISO_8859_1) in gif_kept_applications
    }
    else -> true
}

private fun skip_sub_blocks(bytes: ByteArray, start: Int): Int? {
    var at = start
    while (true) {
        if (at >= bytes.size) return null
        val length = bytes[at].toInt() and 0xFF
        at += 1
        if (length == 0) return at
        at += length
    }
}
