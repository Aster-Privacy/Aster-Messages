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

package org.astermail.messages.sms.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OtpCodeCacheTest {
    @Test
    fun each_message_is_scanned_once() {
        var scans = 0
        val cache = otp_code_cache(capacity = 8) { body -> scans++; if (body.contains("123456")) "123456" else null }
        val key = cache.key(1, "Your code is 123456")
        assertNull(cache.peek(key))
        repeat(5) { assertEquals("123456", cache.code(key, "Your code is 123456")) }
        assertEquals(1, scans)
        assertEquals("123456", cache.peek(key)?.code)
    }

    @Test
    fun messages_without_a_code_are_remembered_too() {
        var scans = 0
        val cache = otp_code_cache(capacity = 8) { scans++; null }
        val key = cache.key(2, "see you at noon")
        repeat(3) { assertNull(cache.code(key, "see you at noon")) }
        assertEquals(1, scans)
    }

    @Test
    fun an_edited_body_is_scanned_again_and_old_entries_are_dropped() {
        var scans = 0
        val cache = otp_code_cache(capacity = 2) { scans++; null }
        cache.code(cache.key(1, "a"), "a")
        cache.code(cache.key(1, "ab"), "ab")
        assertEquals(2, scans)
        cache.code(cache.key(2, "c"), "c")
        assertNull(cache.peek(cache.key(1, "a")))
    }
}
