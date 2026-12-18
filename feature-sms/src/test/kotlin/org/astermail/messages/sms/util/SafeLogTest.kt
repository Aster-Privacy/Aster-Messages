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

import android.util.Log
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkAll
import io.mockk.verify
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeLogTest {
    @After
    fun tear_down() {
        unmockkAll()
    }

    @Test
    fun redact_address_handles_missing_values() {
        assertEquals("<none>", SafeLog.redact_address(null))
        assertEquals("<none>", SafeLog.redact_address(""))
        assertEquals("<none>", SafeLog.redact_address("   "))
    }

    @Test
    fun redact_address_hides_short_values_entirely() {
        listOf("1", "12", "123", "abc", "+1 2", "short@example.com", "١٢٣").forEach {
            assertEquals(it, "<short>", SafeLog.redact_address(it))
        }
    }

    @Test
    fun redact_address_keeps_only_the_last_two_digits() {
        assertEquals("…01", SafeLog.redact_address("+1 555 555 0101"))
        assertEquals("…99", SafeLog.redact_address("(555) 555-0199"))
        assertEquals("…34", SafeLog.redact_address("1234"))
    }

    @Test
    fun redact_address_never_leaks_more_than_two_digits_for_random_numbers() {
        val random = Random(20261003)
        repeat(5_000) {
            val digits = buildString { repeat(random.nextInt(4, 20)) { append(random.nextInt(10)) } }
            val decorated = digits.map { if (random.nextInt(5) == 0) "$it-" else "$it" }.joinToString("")
            val redacted = SafeLog.redact_address("+$decorated")
            assertEquals(3, redacted.length)
            assertTrue(redacted.startsWith("…"))
            assertEquals(digits.takeLast(2), redacted.drop(1))
        }
    }

    @Test
    fun redact_address_drops_letters_from_email_style_addresses() {
        val redacted = SafeLog.redact_address("user5555@example.com")
        assertEquals("…55", redacted)
        assertFalse(redacted.contains("user"))
        assertFalse(redacted.contains("example"))
    }

    @Test
    fun redact_address_ignores_bidi_and_null_characters() {
        assertEquals("…01", SafeLog.redact_address("‮+1555\u0000555⁦0101"))
    }

    @Test
    fun log_calls_use_a_fixed_tag_and_pass_the_message_through() {
        mockkStatic(Log::class)
        val tag = slot<String>()
        every { Log.d(capture(tag), any()) } returns 0
        every { Log.w(any<String>(), any<String>()) } returns 0
        every { Log.w(any<String>(), any<String>(), any()) } returns 0
        every { Log.e(any<String>(), any<String>()) } returns 0
        every { Log.e(any<String>(), any<String>(), any()) } returns 0
        val error = IllegalStateException("boom")
        SafeLog.d("debug")
        SafeLog.w("warn")
        SafeLog.w("warn with error", error)
        SafeLog.e("error")
        SafeLog.e("error with error", error)
        assertEquals("AsterMessages", tag.captured)
        verify { Log.w("AsterMessages", "warn") }
        verify { Log.w("AsterMessages", "warn with error: IllegalStateException") }
        verify { Log.e("AsterMessages", "error") }
        verify { Log.e("AsterMessages", "error with error: IllegalStateException") }
        verify(exactly = 0) { Log.w(any<String>(), any<String>(), any()) }
        verify(exactly = 0) { Log.e(any<String>(), any<String>(), any()) }
    }

    @Test
    fun error_messages_and_causes_never_reach_the_log() {
        val inner = IllegalArgumentException("body=secret text from +15555550100")
        val outer = java.io.IOException("import stopped at <sms address=\"+15555550100\">", inner)
        val line = SafeLog.with_error("import stopped early", outer)
        assertEquals("import stopped early: IOException < IllegalArgumentException", line)
        assertFalse(line.contains("5555"))
        assertFalse(line.contains("secret"))
    }

    @Test
    fun logging_without_android_does_not_throw() {
        SafeLog.d("x")
        SafeLog.w("x")
        SafeLog.w("x", RuntimeException())
        SafeLog.e("x")
        SafeLog.e("x", RuntimeException())
    }
}
