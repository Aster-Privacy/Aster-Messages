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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

class MediaExportStripTest {
    private fun box(type: String, payload: ByteArray): ByteArray {
        val size = 8 + payload.size
        return byteArrayOf((size ushr 24).toByte(), (size ushr 16).toByte(), (size ushr 8).toByte(), size.toByte()) +
            type.toByteArray(Charsets.ISO_8859_1) + payload
    }

    private fun video(): ByteArray {
        val ftyp = box("ftyp", "isom\u0000\u0000\u0002\u0000isommp41".toByteArray(Charsets.ISO_8859_1))
        val moov = box("moov", box("mvhd", ByteArray(20)) + box("udta", box("\u00A9xyz", "+37.4220-122.0841/".toByteArray())))
        val tail = box("udta", "+51.5000-000.1200/".toByteArray())
        return ftyp + moov + box("mdat", ByteArray(16) { 3 }) + tail
    }

    private fun temp(bytes: ByteArray): File = File.createTempFile("export", ".bin").apply {
        deleteOnExit()
        writeBytes(bytes)
    }

    @Test
    fun exported_video_loses_its_location() {
        val file = temp(video())
        val export = prepare_export(file, "video/mp4")
        assertNotNull(export)
        assertEquals("video/mp4", export!!.mime)
        val text = String(file.readBytes(), Charsets.ISO_8859_1)
        assertFalse(text.contains("+37.4220"))
        assertFalse(text.contains("+51.5000"))
        assertFalse(text.contains("udta"))
        assertEquals(video().size.toLong(), file.length())
    }

    @Test
    fun package_declared_as_video_is_not_exported() {
        val zip = byteArrayOf(0x50, 0x4B, 0x03, 0x04) + ByteArray(60)
        assertNull(prepare_export(temp(zip), "video/apk"))
    }

    @Test
    fun broken_video_is_not_exported() {
        val source = video()
        assertNull(prepare_export(temp(source.copyOf(source.size - 6)), "video/mp4"))
    }

    @Test
    fun video_with_a_short_last_media_box_loses_its_location_and_is_exported() {
        val ftyp = box("ftyp", "isom\u0000\u0000\u0002\u0000isommp41".toByteArray(Charsets.ISO_8859_1))
        val moov = box("moov", box("udta", "+37.4220-122.0841/".toByteArray()))
        val source = ftyp + moov + box("mdat", ByteArray(64) { 3 })
        val file = temp(source.copyOf(source.size - 20))
        assertNotNull(prepare_export(file, "video/mp4"))
        assertFalse(String(file.readBytes(), Charsets.ISO_8859_1).contains("+37.4220"))
    }

    @Test
    fun short_media_box_without_an_index_is_not_exported() {
        val source = box("ftyp", "isom\u0000\u0000\u0002\u0000isommp41".toByteArray(Charsets.ISO_8859_1)) + box("mdat", ByteArray(64) { 3 })
        assertNull(prepare_export(temp(source.copyOf(source.size - 20)), "video/mp4"))
    }

    @Test
    fun compressed_xmp_in_a_png_is_found() {
        assertTrue(stream_has_xmp(ByteArrayInputStream("iTXtXML:com.adobe.xmp\u0000\u0001".toByteArray())))
    }

    @Test
    fun animated_webp_is_exported_as_webp_without_metadata() {
        fun le(value: Int) = ByteArray(4) { (value ushr (8 * it)).toByte() }
        fun chunk(type: String, body: ByteArray) = type.toByteArray() + le(body.size) + body
        val body = chunk("VP8X", byteArrayOf(0x1A) + ByteArray(9)) + chunk("ANMF", ByteArray(40)) + chunk("EXIF", "+37.4220".toByteArray())
        val file = temp("RIFF".toByteArray() + le(body.size + 4) + "WEBP".toByteArray() + body)
        val export = prepare_export(file, "image/webp")
        assertEquals("image/webp", export!!.mime)
        val text = String(export.file.readBytes(), Charsets.ISO_8859_1)
        assertTrue(text.contains("ANMF"))
        assertFalse(text.contains("+37.4220"))
    }

    @Test
    fun xmp_is_found_across_buffer_edges() {
        val out = ByteArrayOutputStream()
        out.write(ByteArray(64 * 1024 - 4))
        out.write("<x:xmpmeta xmlns:x=\"adobe:ns:meta/\">".toByteArray())
        assertTrue(stream_has_xmp(ByteArrayInputStream(out.toByteArray())))
        assertFalse(stream_has_xmp(ByteArrayInputStream(ByteArray(200_000) { 7 })))
    }

    @Test
    fun only_old_share_copies_are_purged() {
        assertTrue(is_stale_export("share_42.jpg", 100L, 200L))
        assertTrue(is_stale_export("share_42_clean.jpg", 100L, 200L))
        assertFalse(is_stale_export("share_42.jpg", 300L, 200L))
        assertFalse(is_stale_export("camera_1.jpg", 100L, 200L))
    }
}
