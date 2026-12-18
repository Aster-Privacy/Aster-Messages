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

import android.webkit.MimeTypeMap
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MediaSniffSecurityTest {
    private val mime_map = mockk<MimeTypeMap>()

    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

    private fun text(value: String): ByteArray = value.toByteArray(Charsets.UTF_8)

    @Before
    fun set_up() {
        mockkStatic(MimeTypeMap::class)
        every { MimeTypeMap.getSingleton() } returns mime_map
        every { mime_map.getExtensionFromMimeType(any()) } returns null
    }

    @After
    fun tear_down() {
        unmockkAll()
    }

    @Test
    fun short_or_empty_headers_are_unknown() {
        listOf(ByteArray(0), bytes(0xFF), bytes(0xFF, 0xD8), bytes(0xFF, 0xD8, 0xFF)).forEach {
            val result = sniff_media(it)
            assertTrue(result == sniffed_media.unknown || result == sniffed_media.jpeg)
        }
        assertEquals(sniffed_media.unknown, sniff_media(ByteArray(0)))
        assertEquals(sniffed_media.unknown, sniff_media(bytes(0x89, 0x50, 0x4E)))
    }

    @Test
    fun svg_and_html_are_classified_as_markup_not_images() {
        listOf(
            "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>",
            "<?xml version=\"1.0\"?><svg/>",
            "  \r\n\t<html><body>",
            "\uFEFF<svg onload=alert(1)>",
            "<!DOCTYPE html>",
        ).forEach { assertEquals(it, sniffed_media.markup, sniff_media(text(it))) }
    }

    @Test
    fun declared_type_does_not_override_magic_bytes() {
        val html_with_png_name = text("<html><img src=x onerror=alert(1)>")
        assertFalse(sniff_media(html_with_png_name).is_image)
        assertFalse(sniff_media(text("GIF8")).is_image)
        assertFalse(sniff_media(text("RIFF\u0000\u0000\u0000\u0000WAVE")).is_image)
    }

    @Test
    fun polyglot_prefixes_follow_the_first_signature() {
        assertEquals(sniffed_media.jpeg, sniff_media(bytes(0xFF, 0xD8, 0xFF, 0xE0) + text("<script>")))
        assertEquals(sniffed_media.gif, sniff_media(text("GIF89a<svg onload=alert(1)>")))
    }

    @Test
    fun ftyp_without_brand_is_unknown() {
        assertEquals(sniffed_media.unknown, sniff_media(bytes(0, 0, 0, 0x18) + text("ftyp")))
        assertEquals(sniffed_media.unknown, sniff_media(bytes(0, 0, 0, 0x18) + text("ftypab")))
    }

    @Test
    fun bmp_needs_a_full_file_header() {
        assertEquals(sniffed_media.unknown, sniff_media(text("BM") + ByteArray(4)))
        assertEquals(sniffed_media.bmp, sniff_media(text("BM") + ByteArray(12)))
    }

    @Test
    fun seeded_random_headers_never_throw() {
        val random = Random(20261003)
        repeat(20_000) {
            val header = random.nextBytes(random.nextInt(0, sniff_header_bytes + 8))
            val type = sniff_media(header)
            is_animated_webp(header)
            is_animated_kind(type, header)
            assertFalse(type == sniffed_media.markup && type.is_image)
        }
    }

    @Test
    fun animated_webp_check_handles_truncated_headers() {
        val prefix = text("RIFF") + ByteArray(4) + text("WEBPVP8X")
        for (length in 0..prefix.size + 5) {
            is_animated_webp(prefix.copyOf(length))
        }
        val animated = prefix + bytes(0, 0, 0, 0, 0x02)
        assertTrue(is_animated_webp(animated))
        assertFalse(is_animated_webp(prefix + bytes(0, 0, 0, 0, 0x00)))
    }

    @Test
    fun truncated_vp8x_header_is_not_animated() {
        val prefix = text("RIFF") + ByteArray(4) + text("WEBPVP8X")
        assertFalse(is_animated_webp(prefix))
        assertFalse(is_animated_webp(prefix + bytes(0, 0, 0)))
    }

    @Test
    fun only_safe_decoders_are_marked_region_or_exif_capable() {
        assertFalse(is_region_decodable(sniffed_media.markup))
        assertFalse(is_region_decodable(sniffed_media.unknown))
        assertFalse(is_exif_writable(sniffed_media.markup))
        assertFalse(is_exif_writable(sniffed_media.unknown))
        sniffed_media.entries.filter { it.mime == null }.forEach {
            assertFalse(it.is_image)
            assertFalse(it.is_video)
        }
    }

    @Test
    fun extension_for_blank_mime_is_bin() {
        assertEquals("bin", extension_for(null))
        assertEquals("bin", extension_for(""))
        assertEquals("bin", extension_for("   "))
    }

    @Test
    fun extension_for_known_media_uses_the_sniffed_table() {
        assertEquals("jpg", extension_for("image/jpeg"))
        assertEquals("png", extension_for("image/png"))
        assertEquals("heic", extension_for("image/heif"))
        assertEquals("3gp", extension_for("video/3gpp"))
    }

    @Test
    fun extension_for_hostile_mime_types_is_alphanumeric_and_short() {
        listOf(
            "application/../../../etc/passwd",
            "image/png/../../x",
            "text/x\u0000.sh",
            "image/\u202Egnp.exe",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "image/",
            "noslash",
            "/",
            "a/" + "b".repeat(10_000),
            "a/\\..\\..\\x",
        ).forEach { mime ->
            val extension = extension_for(mime)
            assertTrue(mime.take(40), extension.isNotEmpty() && extension.length <= 8)
            assertTrue(mime.take(40), extension.all { it.isLetterOrDigit() })
        }
        assertEquals("bin", extension_for("image/"))
        assertEquals("bin", extension_for("noslash"))
        assertEquals("passwd", extension_for("application/../../../etc/passwd"))
    }

    @Test
    fun extension_for_prefers_the_platform_map() {
        every { mime_map.getExtensionFromMimeType("application/pdf") } returns "pdf"
        assertEquals("pdf", extension_for("application/pdf"))
    }

    @Test
    fun extension_for_seeded_random_mime_types_is_safe() {
        val random = Random(99)
        val pieces = listOf("/", ".", "..", "\\", "a", "Z", "0", "-", "+", ";", " ", "\u0000", "\u202E", "\u0444", "%2F")
        repeat(5_000) {
            val mime = buildString { repeat(random.nextInt(1, 30)) { append(pieces[random.nextInt(pieces.size)]) } }
            val extension = extension_for(mime)
            assertTrue(mime, extension.length in 1..8)
            assertTrue(mime, extension.all { it.isLetterOrDigit() })
        }
    }
}
