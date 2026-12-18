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

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageMetadataTest {
    private fun le(value: Int) = ByteArray(4) { (value ushr (8 * it)).toByte() }
    private fun be(value: Int) = ByteArray(4) { (value ushr (24 - 8 * it)).toByte() }

    private fun webp_chunk(type: String, body: ByteArray): ByteArray =
        type.toByteArray() + le(body.size) + body + ByteArray(body.size % 2)

    private fun webp(vararg chunks: ByteArray): ByteArray {
        val body = chunks.fold(ByteArray(0)) { total, chunk -> total + chunk }
        return "RIFF".toByteArray() + le(body.size + 4) + "WEBP".toByteArray() + body
    }

    private fun flags(value: Int) = byteArrayOf(value.toByte()) + ByteArray(9)

    private fun png_chunk(type: String, body: ByteArray): ByteArray = be(body.size) + type.toByteArray() + body + ByteArray(4)

    private val png_start = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    @Test
    fun animated_webp_keeps_its_frames_and_drops_metadata() {
        val anim = webp_chunk("ANIM", ByteArray(6))
        val frame = webp_chunk("ANMF", ByteArray(17) { 5 })
        val source = webp(webp_chunk("VP8X", flags(0x1E)), anim, frame, webp_chunk("EXIF", "gps".toByteArray()), webp_chunk("XMP ", "x".toByteArray()))
        assertArrayEquals(webp(webp_chunk("VP8X", flags(0x12)), anim, frame), strip_webp_metadata(source))
    }

    @Test
    fun plain_webp_is_unchanged() {
        val source = webp(webp_chunk("VP8 ", ByteArray(9) { 2 }))
        assertArrayEquals(source, strip_webp_metadata(source))
    }

    @Test
    fun broken_webp_is_refused() {
        val source = webp(webp_chunk("VP8 ", ByteArray(30)))
        assertNull(strip_webp_metadata(source.copyOf(source.size - 4)))
        assertNull(strip_webp_metadata(webp(webp_chunk("EXIF", ByteArray(10)))))
        assertNull(strip_webp_metadata(ByteArray(40)))
    }

    @Test
    fun png_text_and_exif_are_dropped_and_animation_stays() {
        val kept = listOf("IHDR", "acTL", "tRNS", "fcTL", "IDAT", "fdAT").map { png_chunk(it, ByteArray(6) { 1 }) }
        val end = png_chunk("IEND", ByteArray(0))
        val dropped = listOf("iTXt", "tEXt", "zTXt", "eXIf").map { png_chunk(it, "XML:com.adobe.xmp".toByteArray()) }
        val source = png_start + kept[0] + dropped.reduce { a, b -> a + b } + kept.drop(1).reduce { a, b -> a + b } + end + ByteArray(20)
        assertArrayEquals(png_start + kept.reduce { a, b -> a + b } + end, strip_png_metadata(source))
    }

    @Test
    fun png_time_and_private_chunks_are_dropped() {
        val ihdr = png_chunk("IHDR", ByteArray(13))
        val idat = png_chunk("IDAT", ByteArray(4) { 2 })
        val end = png_chunk("IEND", ByteArray(0))
        val extra = png_chunk("tIME", ByteArray(7) { 3 }) + png_chunk("caBX", "credentials".toByteArray())
        assertArrayEquals(png_start + ihdr + idat + end, strip_png_metadata(png_start + ihdr + extra + idat + end))
    }

    @Test
    fun broken_png_is_refused() {
        assertNull(strip_png_metadata(png_start + png_chunk("IHDR", ByteArray(13))))
        assertNull(strip_png_metadata(png_start + be(-1) + "IDAT".toByteArray() + ByteArray(20)))
        assertEquals(null, strip_png_metadata(ByteArray(30)))
        assertTrue(strip_png_metadata(png_start + png_chunk("IEND", ByteArray(0))) != null)
    }
}
