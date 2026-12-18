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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MmsProviderReaderTest {

    @Test
    fun text_column_wins_when_present() {
        val text = MmsProviderReader.text_from_part("hello", "text/plain") { error("must not load") }
        assertEquals("hello", text)
    }

    @Test
    fun long_part_stored_as_data_is_read_from_stream() {
        val long_body = "x".repeat(5_000)
        val text = MmsProviderReader.text_from_part(null, "text/plain; charset=utf-8") { long_body.toByteArray(Charsets.UTF_8) }
        assertEquals(long_body, text)
    }

    @Test
    fun blank_column_falls_back_to_stream() {
        val text = MmsProviderReader.text_from_part("   ", "text/plain") { "body".toByteArray() }
        assertEquals("body", text)
    }

    @Test
    fun declared_charset_is_honored() {
        val body = "café"
        val text = MmsProviderReader.text_from_part(null, "text/plain; charset=\"ISO-8859-1\"") { body.toByteArray(Charsets.ISO_8859_1) }
        assertEquals(body, text)
    }

    @Test
    fun unknown_charset_falls_back_to_utf8() {
        val text = MmsProviderReader.text_from_part(null, "text/plain; charset=nope") { "ok".toByteArray() }
        assertEquals("ok", text)
    }

    @Test
    fun missing_data_and_column_yield_null() {
        assertNull(MmsProviderReader.text_from_part(null, "text/plain") { null })
        assertNull(MmsProviderReader.text_from_part(null, "text/plain") { ByteArray(0) })
        assertNull(MmsProviderReader.text_from_part(null, "text/plain") { "  \n".toByteArray() })
    }

    @Test
    fun stream_failure_does_not_crash() {
        assertNull(MmsProviderReader.text_from_part(null, "text/plain") { throw IllegalStateException("gone") })
    }

    @Test
    fun subject_is_joined_with_text() {
        assertEquals("body", MmsProviderReader.join_subject_and_text(null, "body"))
        assertEquals("subject", MmsProviderReader.join_subject_and_text(" subject ", ""))
        assertEquals("subject\nbody", MmsProviderReader.join_subject_and_text("subject", "body"))
    }
}
