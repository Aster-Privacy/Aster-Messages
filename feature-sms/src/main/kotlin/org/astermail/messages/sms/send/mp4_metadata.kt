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

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

private val mp4_parent_boxes = setOf("moov", "trak")
private val mp4_private_boxes = setOf("udta", "meta", "uuid", "XMP_")
private const val mp4_max_depth = 4
private const val mp4_max_moov_bytes = 32L * 1024L * 1024L

fun is_iso_media(bytes: ByteArray): Boolean = bytes.size >= 12 && box_type(bytes, 4) == "ftyp"

fun strip_mp4_metadata(bytes: ByteArray): ByteArray? {
    if (!is_iso_media(bytes)) return null
    val out = bytes.copyOf()
    return if (clear_boxes(out, 0, out.size.toLong(), 0)) out else null
}

private fun box_type(bytes: ByteArray, at: Int): String? {
    if (at < 0 || at + 4 > bytes.size) return null
    val chars = CharArray(4) { (bytes[at + it].toInt() and 0xFF).toChar() }
    return String(chars)
}

private fun read_u32(bytes: ByteArray, at: Int): Long =
    ((bytes[at].toLong() and 0xFF) shl 24) or ((bytes[at + 1].toLong() and 0xFF) shl 16) or
        ((bytes[at + 2].toLong() and 0xFF) shl 8) or (bytes[at + 3].toLong() and 0xFF)

private fun read_u64(bytes: ByteArray, at: Int): Long = (read_u32(bytes, at) shl 32) or read_u32(bytes, at + 4)

private fun clear_boxes(bytes: ByteArray, start: Int, end: Long, depth: Int): Boolean {
    if (depth > mp4_max_depth) return true
    var offset = start.toLong()
    while (offset + 8 <= end) {
        val at = offset.toInt()
        var size = read_u32(bytes, at)
        var header = 8L
        if (size == 1L) {
            if (offset + 16 > end) return false
            size = read_u64(bytes, at + 8)
            header = 16L
        } else if (size == 0L) {
            size = end - offset
        }
        if (size < header || size > end - offset) return false
        val type = box_type(bytes, at + 4) ?: return false
        if (type in mp4_private_boxes) {
            "free".forEachIndexed { index, c -> bytes[at + 4 + index] = c.code.toByte() }
            bytes.fill(0, (offset + header).toInt(), (offset + size).toInt())
        } else if (type in mp4_parent_boxes) {
            if (!clear_boxes(bytes, (offset + header).toInt(), offset + size, depth + 1)) return false
        }
        offset += size
    }
    return true
}

fun strip_mp4_metadata_file(file: File): Boolean {
    try {
        RandomAccessFile(file, "rw").use { raf ->
            val length = raf.length()
            if (length < 12) return false
            val head = ByteArray(16)
            raf.seek(0)
            raf.readFully(head, 0, 8)
            if (box_type(head, 4) != "ftyp") return false
            var offset = 0L
            var has_index = false
            while (offset + 8 <= length) {
                raf.seek(offset)
                raf.readFully(head, 0, 8)
                var size = read_u32(head, 0)
                var header = 8L
                if (size == 1L) {
                    if (offset + 16 > length) return false
                    raf.readFully(head, 8, 8)
                    size = read_u64(head, 8)
                    header = 16L
                } else if (size == 0L) {
                    size = length - offset
                }
                if (size < header) return false
                val type = box_type(head, 4) ?: return false
                if (size > length - offset) return has_index && type == "mdat"
                if (type in mp4_private_boxes) {
                    raf.seek(offset + 4)
                    raf.write("free".toByteArray(Charsets.ISO_8859_1))
                    zero_range(raf, offset + header, size - header)
                } else if (type == "moov") {
                    if (size > mp4_max_moov_bytes) return false
                    val box = ByteArray(size.toInt())
                    raf.seek(offset)
                    raf.readFully(box)
                    if (!clear_boxes(box, header.toInt(), size, 1)) return false
                    raf.seek(offset)
                    raf.write(box)
                    has_index = true
                }
                offset += size
            }
            return true
        }
    } catch (e: IOException) {
        return false
    }
}

private fun zero_range(raf: RandomAccessFile, start: Long, count: Long) {
    val zeros = ByteArray(64 * 1024)
    var left = count
    raf.seek(start)
    while (left > 0) {
        val n = minOf(left, zeros.size.toLong()).toInt()
        raf.write(zeros, 0, n)
        left -= n
    }
}
