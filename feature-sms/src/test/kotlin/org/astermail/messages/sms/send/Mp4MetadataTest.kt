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

import org.astermail.messages.sms.mms.MmsSender
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class Mp4MetadataTest {
    private fun box(type: String, vararg children: ByteArray, payload: ByteArray = ByteArray(0)): ByteArray {
        val body = ByteArrayOutputStream()
        children.forEach { body.write(it) }
        body.write(payload)
        val size = 8 + body.size()
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf((size ushr 24).toByte(), (size ushr 16).toByte(), (size ushr 8).toByte(), size.toByte()))
        out.write(type.toByteArray(Charsets.ISO_8859_1))
        out.write(body.toByteArray())
        return out.toByteArray()
    }

    private val location = "+37.4220-122.0841/".toByteArray()

    private fun sample(): ByteArray {
        val ftyp = box("ftyp", payload = "isom\u0000\u0000\u0002\u0000isommp41".toByteArray(Charsets.ISO_8859_1))
        val udta = box("udta", box("\u00A9xyz", payload = location))
        val meta = box("meta", payload = "com.apple.quicktime.location.ISO6709".toByteArray())
        val trak = box("trak", box("tkhd", payload = ByteArray(16)), box("udta", payload = location))
        val moov = box("moov", box("mvhd", payload = ByteArray(20)), udta, meta, trak)
        val mdat = box("mdat", payload = ByteArray(32) { 7 })
        return ftyp + moov + mdat
    }

    private fun types(bytes: ByteArray): String = String(bytes, Charsets.ISO_8859_1)

    @Test
    fun location_boxes_are_blanked_without_moving_offsets() {
        val source = sample()
        val clean = strip_mp4_metadata(source)
        assertNotNull(clean)
        assertEquals(source.size, clean!!.size)
        val text = types(clean)
        assertFalse(text.contains("udta"))
        assertFalse(text.contains("meta"))
        assertFalse(text.contains("+37.4220"))
        assertFalse(text.contains("ISO6709"))
        assertTrue(text.contains("mvhd"))
        assertTrue(text.contains("tkhd"))
        assertTrue(text.contains("mdat"))
        assertArrayEquals(source.copyOfRange(source.size - 40, source.size), clean.copyOfRange(clean.size - 40, clean.size))
    }

    @Test
    fun non_iso_video_is_refused() {
        val webm = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()) + ByteArray(40)
        assertNull(strip_mp4_metadata(webm))
    }

    @Test
    fun box_running_past_the_end_is_refused() {
        val source = sample()
        assertNull(strip_mp4_metadata(source.copyOf(source.size - 10)))
    }

    @Test
    fun heic_with_generic_type_is_treated_as_an_image() {
        val header = box("ftyp", payload = "heic\u0000\u0000\u0000\u0000mif1heic".toByteArray(Charsets.ISO_8859_1))
        assertEquals("image/heif", MmsSender.resolve_media_type("application/octet-stream", header))
    }

    @Test
    fun video_with_generic_type_is_treated_as_a_video() {
        val header = box("ftyp", payload = "qt  \u0000\u0000\u0000\u0000qt  ".toByteArray(Charsets.ISO_8859_1))
        assertEquals("video/mp4", MmsSender.resolve_media_type("application/octet-stream", header))
    }

    @Test
    fun declared_media_type_is_kept() {
        val header = box("ftyp", payload = "isom\u0000\u0000\u0000\u0000isom".toByteArray(Charsets.ISO_8859_1))
        assertEquals("video/quicktime", MmsSender.resolve_media_type("video/quicktime", header))
        assertEquals("text/x-vcard", MmsSender.resolve_media_type("text/x-vcard", "BEGIN:VCARD".toByteArray()))
    }
}
