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

enum class sniffed_media(val mime: String?, val extension: String?, val is_image: Boolean, val is_video: Boolean) {
    jpeg("image/jpeg", "jpg", true, false),
    png("image/png", "png", true, false),
    gif("image/gif", "gif", true, false),
    webp("image/webp", "webp", true, false),
    heif("image/heif", "heic", true, false),
    avif("image/avif", "avif", true, false),
    bmp("image/bmp", "bmp", true, false),
    mp4("video/mp4", "mp4", false, true),
    three_gp("video/3gpp", "3gp", false, true),
    webm("video/webm", "webm", false, true),
    markup(null, null, false, false),
    unknown(null, null, false, false),
}

const val sniff_header_bytes = 64

private val heif_brands = setOf("heic", "heix", "hevc", "hevx", "heim", "heis", "mif1", "msf1")
private val avif_brands = setOf("avif", "avis")
private val three_gp_brands = setOf("3gp4", "3gp5", "3gp6", "3gp7", "3g2a", "3g2b", "3g2c")

private fun ByteArray.u8(index: Int): Int = if (index < size) this[index].toInt() and 0xFF else -1

private fun ByteArray.ascii(start: Int, length: Int): String? {
    if (start + length > size) return null
    val chars = CharArray(length) { this[start + it].toInt().and(0xFF).toChar() }
    return String(chars)
}

private fun ByteArray.starts_with(vararg values: Int): Boolean = values.indices.all { u8(it) == values[it] }

fun sniff_media(header: ByteArray): sniffed_media {
    if (header.size < 4) return sniffed_media.unknown
    if (header.starts_with(0xFF, 0xD8, 0xFF)) return sniffed_media.jpeg
    if (header.starts_with(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) return sniffed_media.png
    val six = header.ascii(0, 6)
    if (six == "GIF87a" || six == "GIF89a") return sniffed_media.gif
    if (header.size > 20 && header.ascii(0, 4) == "RIFF" && header.ascii(8, 4) == "WEBP") return sniffed_media.webp
    if (header.ascii(4, 4) == "ftyp") {
        val brand = header.ascii(8, 4)?.lowercase() ?: return sniffed_media.unknown
        return when (brand) {
            in heif_brands -> sniffed_media.heif
            in avif_brands -> sniffed_media.avif
            in three_gp_brands -> sniffed_media.three_gp
            else -> sniffed_media.mp4
        }
    }
    if (header.starts_with(0x1A, 0x45, 0xDF, 0xA3)) return sniffed_media.webm
    if (header.starts_with(0x42, 0x4D) && header.size >= 14) return sniffed_media.bmp
    if (looks_like_markup(header)) return sniffed_media.markup
    return sniffed_media.unknown
}

private fun looks_like_markup(header: ByteArray): Boolean {
    var index = if (header.starts_with(0xEF, 0xBB, 0xBF)) 3 else 0
    while (index < header.size) {
        val value = header.u8(index)
        if (value == 0x20 || value == 0x09 || value == 0x0A || value == 0x0D) {
            index++
            continue
        }
        return value == '<'.code
    }
    return false
}

fun is_animated_webp(header: ByteArray): Boolean =
    header.size > 20 && header.ascii(0, 4) == "RIFF" && header.ascii(8, 4) == "WEBP" && header.ascii(12, 4) == "VP8X" && (header.u8(20) and 0x02) != 0

fun is_animated_kind(type: sniffed_media, header: ByteArray): Boolean =
    type == sniffed_media.gif || (type == sniffed_media.webp && is_animated_webp(header))

private fun needs_full_canvas(type: sniffed_media, header: ByteArray): Boolean = when (type) {
    sniffed_media.gif, sniffed_media.avif -> true
    sniffed_media.webp -> header.ascii(12, 4) != "VP8 "
    else -> false
}

fun is_decode_allowed(type: sniffed_media, header: ByteArray, width: Int, height: Int): Boolean {
    val cap = if (needs_full_canvas(type, header)) max_full_canvas_pixels else max_sampled_pixels
    return width.toLong() * height.toLong() <= cap
}

fun is_region_decodable(type: sniffed_media): Boolean =
    type == sniffed_media.jpeg || type == sniffed_media.png || type == sniffed_media.webp || type == sniffed_media.heif

fun is_exif_writable(type: sniffed_media): Boolean =
    type == sniffed_media.jpeg || type == sniffed_media.png || type == sniffed_media.webp
