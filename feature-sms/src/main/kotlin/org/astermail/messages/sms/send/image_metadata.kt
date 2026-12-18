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

private val webp_kept_chunks = setOf("VP8X", "VP8 ", "VP8L", "ALPH", "ANIM", "ANMF", "ICCP")
private val png_kept_chunks = setOf("IHDR", "PLTE", "IDAT", "IEND", "tRNS", "gAMA", "cHRM", "sRGB", "iCCP", "sBIT", "pHYs", "acTL", "fcTL", "fdAT", "cICP")
private val png_signature = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
private const val webp_metadata_flags = 0x0C

private fun ascii_at(bytes: ByteArray, at: Int): String = String(bytes, at, 4, Charsets.ISO_8859_1)

private fun u8(bytes: ByteArray, at: Int): Long = bytes[at].toLong() and 0xFF

private fun u32_le(bytes: ByteArray, at: Int): Long =
    u8(bytes, at) or (u8(bytes, at + 1) shl 8) or (u8(bytes, at + 2) shl 16) or (u8(bytes, at + 3) shl 24)

private fun u32_be(bytes: ByteArray, at: Int): Long =
    (u8(bytes, at) shl 24) or (u8(bytes, at + 1) shl 16) or (u8(bytes, at + 2) shl 8) or u8(bytes, at + 3)

fun strip_webp_metadata(bytes: ByteArray): ByteArray? {
    if (bytes.size < 20 || ascii_at(bytes, 0) != "RIFF" || ascii_at(bytes, 8) != "WEBP") return null
    val end = u32_le(bytes, 4) + 8
    if (end < 20 || end > bytes.size) return null
    val out = ByteArrayOutputStream(bytes.size)
    out.write(bytes, 0, 12)
    var has_image = false
    var at = 12
    while (at + 8 <= end) {
        val type = ascii_at(bytes, at)
        val size = u32_le(bytes, at + 4)
        if (size > end - at - 8) return null
        val next = minOf(at + 8 + size + (size and 1), end).toInt()
        if (type in webp_kept_chunks) {
            if (type != "VP8X" && type != "ICCP") has_image = true
            val start = out.size()
            out.write(bytes, at, next - at)
            if ((out.size() - start) % 2 != 0) out.write(0)
        }
        at = next
    }
    if (!has_image) return null
    val clean = out.toByteArray()
    val riff_size = clean.size - 8
    for (index in 0..3) clean[4 + index] = (riff_size ushr (8 * index)).toByte()
    if (clean.size > 20 && ascii_at(clean, 12) == "VP8X") {
        clean[20] = (clean[20].toInt() and webp_metadata_flags.inv()).toByte()
    }
    return clean
}

fun strip_png_metadata(bytes: ByteArray): ByteArray? {
    if (bytes.size < 8 || png_signature.indices.any { bytes[it] != png_signature[it] }) return null
    val out = ByteArrayOutputStream(bytes.size)
    out.write(bytes, 0, 8)
    var at = 8
    while (at + 12 <= bytes.size) {
        val size = u32_be(bytes, at)
        if (size > bytes.size - at - 12) return null
        val type = ascii_at(bytes, at + 4)
        val length = size.toInt() + 12
        if (type in png_kept_chunks) out.write(bytes, at, length)
        if (type == "IEND") return out.toByteArray()
        at += length
    }
    return null
}
