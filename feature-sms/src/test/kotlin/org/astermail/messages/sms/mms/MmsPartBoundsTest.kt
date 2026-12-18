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

package org.astermail.messages.sms.mms

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class MmsPartBoundsTest {
    @Test
    fun capped_read_refuses_oversized_stream() {
        val data = ByteArray(100_000) { 1 }
        assertNull(MmsFiles.read_capped(ByteArrayInputStream(data), 50_000, truncate = false))
    }

    @Test
    fun capped_read_truncates_when_asked() {
        val data = ByteArray(100_000) { (it % 7).toByte() }
        val out = MmsFiles.read_capped(ByteArrayInputStream(data), 50_000, truncate = true)
        assertNotNull(out)
        assertEquals(50_000, out!!.size)
        assertArrayEquals(data.copyOf(50_000), out)
    }

    @Test
    fun capped_read_keeps_small_stream() {
        val data = "hello".toByteArray()
        assertArrayEquals(data, MmsFiles.read_capped(ByteArrayInputStream(data), 50_000, truncate = false))
    }

    @Test
    fun loaded_text_part_is_bounded() {
        val huge = "a".repeat(MmsText.max_text_chars * 3)
        val from_bytes = MmsProviderReader.text_from_part(null, "text/plain") { huge.toByteArray() }
        val from_column = MmsProviderReader.text_from_part(huge, "text/plain") { null }
        assertEquals(MmsText.max_text_chars, from_bytes!!.length)
        assertEquals(MmsText.max_text_chars, from_column!!.length)
    }

    @Test
    fun long_subject_is_cut_in_summary() {
        val summary = MmsText.summarize("s".repeat(100_000), emptyList())
        assertTrue(summary.text.length <= MmsText.max_subject_chars)
    }

    @Test
    fun subject_is_cut_before_storing() {
        assertEquals(MmsText.max_subject_chars, MmsText.bounded_subject("s".repeat(10_000))!!.length)
        assertEquals("short", MmsText.bounded_subject("short"))
        assertNull(MmsText.bounded_subject(null))
    }

    @Test
    fun oversized_text_part_is_stored_as_a_file() {
        val huge = "b".repeat(MmsText.max_text_chars + 1)
        assertNull(stored_inline_text(huge, huge.toByteArray(), "text/plain", Charsets.UTF_8))
        val html = ByteArray(MmsText.max_text_bytes + 1) { 'c'.code.toByte() }
        assertNull(stored_inline_text(null, html, "text/html", Charsets.UTF_8))
    }

    @Test
    fun normal_text_part_is_stored_inline() {
        assertEquals("hi", stored_inline_text("hi", "hi".toByteArray(), "text/plain", Charsets.UTF_8))
        assertEquals("<p>x</p>", stored_inline_text(null, "<p>x</p>".toByteArray(), "text/html", Charsets.UTF_8))
        assertNull(stored_inline_text(null, ByteArray(4), "image/png", Charsets.UTF_8))
    }
}
