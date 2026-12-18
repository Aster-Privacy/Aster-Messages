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

package org.astermail.messages.account

import java.security.SecureRandom
import kotlin.random.Random
import org.astermail.messages.account.api.generate_device_id
import org.astermail.messages.account.api.is_valid_device_id
import org.astermail.messages.account.lock.lock_timeout_ms
import org.astermail.messages.account.lock.should_lock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountSecurityHelpersTest {
    private class fixed_random(private val value: Byte) : SecureRandom() {
        override fun nextBytes(bytes: ByteArray) {
            bytes.fill(value)
        }
    }

    @Test
    fun device_id_length_boundaries() {
        assertFalse(is_valid_device_id("a".repeat(15)))
        assertTrue(is_valid_device_id("a".repeat(16)))
        assertTrue(is_valid_device_id("a".repeat(128)))
        assertFalse(is_valid_device_id("a".repeat(129)))
        assertFalse(is_valid_device_id(null))
        assertFalse(is_valid_device_id(""))
    }

    @Test
    fun device_id_allows_only_url_safe_ascii() {
        assertTrue(is_valid_device_id("AZaz09_-AZaz09_-"))
        listOf(" ", "\n", "\r", "\t", "\u0000", ";", ",", "=", ".", "/", "+", "é", "٣", "０", "‮").forEach { bad ->
            assertFalse("start $bad", is_valid_device_id(bad + "a".repeat(20)))
            assertFalse("middle $bad", is_valid_device_id("a".repeat(10) + bad + "a".repeat(10)))
            assertFalse("end $bad", is_valid_device_id("a".repeat(20) + bad))
        }
    }

    @Test
    fun device_id_is_valid_for_seeded_random_candidates_only_when_well_formed() {
        val random = Random(20261003)
        val alphabet = "abcXYZ019_-;: \n\u0000é."
        repeat(5_000) {
            val candidate = buildString { repeat(random.nextInt(0, 140)) { append(alphabet[random.nextInt(alphabet.length)]) } }
            val expected = candidate.length in 16..128 && candidate.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' || it == '-' }
            assertEquals(candidate, expected, is_valid_device_id(candidate))
        }
    }

    @Test
    fun generated_device_id_is_hex_of_the_random_bytes() {
        assertEquals("ab".repeat(16), generate_device_id(fixed_random(0xAB.toByte())))
        assertEquals("00".repeat(16), generate_device_id(fixed_random(0)))
        assertEquals("ff".repeat(16), generate_device_id(fixed_random(-1)))
    }

    @Test
    fun generated_device_ids_are_valid_and_unique() {
        val ids = HashSet<String>()
        repeat(2_000) {
            val id = generate_device_id()
            assertEquals(32, id.length)
            assertTrue(id, is_valid_device_id(id))
            assertTrue(id.all { it in '0'..'9' || it in 'a'..'f' })
            ids.add(id)
        }
        assertEquals(2_000, ids.size)
    }

    @Test
    fun redact_email_keeps_only_the_first_letter_and_domain() {
        assertEquals("u…@example.com", redact_email("user@example.com"))
        assertEquals("a…@example.com", redact_email("a@example.com"))
        assertEquals("f…@sub.example.com", redact_email("first.last+tag@sub.example.com"))
    }

    @Test
    fun redact_email_hides_values_without_a_local_part() {
        listOf("", "user", "@example.com", "@", "user.example.com").forEach { assertEquals(it, "<redacted>", redact_email(it)) }
    }

    @Test
    fun redact_email_never_leaks_the_local_part_for_seeded_random_input() {
        val random = Random(42)
        val alphabet = "abcdefghijklmnopqrstuvwxyz0123456789._+-"
        repeat(3_000) {
            val local = buildString { repeat(random.nextInt(1, 40)) { append(alphabet[random.nextInt(alphabet.length)]) } }
            val redacted = redact_email("$local@example.com")
            assertEquals(local.take(1) + "…@example.com", redacted)
            if (local.length > 3) assertFalse(redacted.contains(local.drop(1)))
        }
    }

    @Test
    fun redact_email_does_not_split_a_surrogate_pair() {
        val redacted = redact_email("😀x@example.com")
        assertFalse(Character.isHighSurrogate(redacted.first()) && !Character.isLowSurrogate(redacted[1]))
    }

    @Test
    fun lock_never_triggers_without_a_background_time() {
        val random = Random(1)
        repeat(1_000) {
            assertFalse(should_lock(null, random.nextLong(), random.nextLong(0, Long.MAX_VALUE)))
        }
    }

    @Test
    fun lock_triggers_at_and_after_the_timeout() {
        val since = 1_000_000L
        assertFalse(should_lock(since, since + lock_timeout_ms - 1))
        assertTrue(should_lock(since, since + lock_timeout_ms))
        assertTrue(should_lock(since, since + lock_timeout_ms * 1_000))
        assertTrue(should_lock(since, since, 0))
    }

    @Test
    fun lock_is_monotonic_in_elapsed_time() {
        val random = Random(20261003)
        repeat(5_000) {
            val since = random.nextLong(0, 1L shl 40)
            val timeout = random.nextLong(0, 10L * 60_000L)
            val now = since + random.nextLong(0, 20L * 60_000L)
            val later = now + random.nextLong(0, 60_000L)
            if (should_lock(since, now, timeout)) assertTrue(should_lock(since, later, timeout))
            assertEquals(now - since >= timeout, should_lock(since, now, timeout))
        }
    }
}
