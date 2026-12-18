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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class GifMetadataTest {
    private fun ascii(text: String): ByteArray = text.toByteArray(Charsets.ISO_8859_1)

    private fun sub_blocks(data: ByteArray): ByteArray = byteArrayOf(data.size.toByte()) + data + byteArrayOf(0)

    private val header = ascii("GIF89a") + byteArrayOf(1, 0, 1, 0, 0x80.toByte(), 0, 0) + ByteArray(6)
    private val loop = byteArrayOf(0x21, 0xFF.toByte(), 11) + ascii("NETSCAPE2.0") + sub_blocks(byteArrayOf(1, 0, 0))
    private val xmp = byteArrayOf(0x21, 0xFF.toByte(), 11) + ascii("XMP DataXMP") + sub_blocks(ascii("<x:xmpmeta>GPS 37.42</x:xmpmeta>"))
    private val comment = byteArrayOf(0x21, 0xFE.toByte()) + sub_blocks(ascii("taken at home"))
    private val image = byteArrayOf(0x2C, 0, 0, 0, 0, 1, 0, 1, 0, 0, 2) + sub_blocks(byteArrayOf(0x4C, 0x01))

    private fun gif(vararg parts: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(header)
        parts.forEach { out.write(it) }
        out.write(0x3B)
        return out.toByteArray()
    }

    @Test
    fun comment_and_xmp_are_removed_and_looping_is_kept() {
        val clean = strip_gif_metadata(gif(loop, xmp, comment, image))
        assertNotNull(clean)
        val text = String(clean!!, Charsets.ISO_8859_1)
        assertFalse(text.contains("xmpmeta"))
        assertFalse(text.contains("taken at home"))
        assertTrue(text.contains("NETSCAPE2.0"))
        assertArrayEquals(gif(loop, image), clean)
    }

    @Test
    fun truncated_or_foreign_data_is_refused() {
        val source = gif(loop, xmp, image)
        assertNull(strip_gif_metadata(source.copyOf(source.size - 4)))
        assertNull(strip_gif_metadata(ascii("not a gif at all, just text")))
        assertNull(strip_gif_metadata(ByteArray(0)))
    }
}
