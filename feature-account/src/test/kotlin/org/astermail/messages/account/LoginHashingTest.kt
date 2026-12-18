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

import org.astermail.messages.account.api.AccountApiError
import org.astermail.messages.account.api.AsterAuthClient
import org.astermail.messages.account.api.AsterHttp
import org.astermail.messages.account.api.LoginHashing
import org.astermail.messages.account.api.LoginRequest
import org.astermail.messages.account.api.hex_to_bytes
import org.astermail.messages.account.api.normalize_address_ignoring_dots
import org.astermail.messages.account.api.normalize_email
import org.astermail.messages.account.api.parse_cookie_value
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class LoginHashingTest {
    private val hashing = LoginHashing()
    private val client = AsterAuthClient()

    @Test
    fun normalize_email_appends_default_domain() {
        assertEquals("alice@astermail.org", normalize_email("  Alice "))
        assertEquals("bob@example.com", normalize_email("Bob@Example.com"))
    }

    @Test
    fun dots_are_dropped_from_local_part_only() {
        assertEquals("alice@aster.mail.org", normalize_address_ignoring_dots("A.l.i.c.e@Aster.Mail.org"))
    }

    @Test
    fun user_hash_matches_known_answer() {
        assertEquals("oIMHnxpEbrcXvZXvLekzZ/jCe5sinbnF+lgzPGvjA+0=", hashing.user_hash("A.Lice@AsterMail.org "))
    }

    @Test
    fun user_hash_keeping_dots_matches_known_answer() {
        val dotted = hashing.user_hash_keeping_dots("a.lice@astermail.org")
        assertEquals("VGjR2U3BUEjMdrRT1KFXgz9HARSevzjsvhyPubFdHQ8=", dotted)
        assertNotEquals(dotted, hashing.user_hash("a.lice@astermail.org"))
    }

    @Test
    fun password_hash_matches_pbkdf2_known_answer() {
        val salt = ByteArray(32) { it.toByte() }
        val derived = hashing.derive_password_hash("correct horse battery staple".toByteArray(Charsets.UTF_8), salt)
        assertEquals(32, derived.size)
        assertEquals("3qP7P3idhxI+nUDEEtXMuKL4rkSM/gNevd0Y7sA24oM=", Base64.getEncoder().encodeToString(derived))
    }

    @Test
    fun password_hash_encodes_non_ascii_as_utf8() {
        val derived = hashing.derive_password_hash("päss wörd".toByteArray(Charsets.UTF_8), "aster-salt".toByteArray())
        assertEquals("I09XA55Gho8VVmdcUPYTsbIaOQvM204L26pjevISaFU=", Base64.getEncoder().encodeToString(derived))
    }

    @Test
    fun hex_to_bytes_round_trips() {
        assertEquals(listOf<Byte>(0, 127, -1), hex_to_bytes("007fff").toList())
    }

    @Test
    fun refresh_cookie_is_extracted_from_set_cookie() {
        val headers = listOf("csrf_token=abc; Path=/", "aster_refresh=tok123; HttpOnly; Path=/api")
        assertEquals("tok123", parse_cookie_value(headers, "aster_refresh="))
        assertNull(parse_cookie_value(headers, "missing="))
    }

    @Test
    fun login_request_serializes_native_platform() {
        val encoded = AsterHttp.json.encodeToString(
            LoginRequest.serializer(),
            LoginRequest(user_hash = "uh", password_hash = "ph", remember_me = true),
        )
        assertTrue(encoded.contains("\"user_hash\":\"uh\""))
        assertTrue(encoded.contains("\"password_hash\":\"ph\""))
        assertTrue(encoded.contains("\"client_platform\":\"android\""))
    }

    @Test
    fun user_agent_carries_the_prefix_the_edge_allows() {
        assertTrue(AsterHttp.user_agent().startsWith("AsterMail-"))
    }

    @Test
    fun edge_html_403_maps_to_blocked() {
        assertEquals(AccountApiError.Blocked, client.map_status(403, "<!doctype html><title>Request blocked</title>"))
        assertEquals(AccountApiError.Blocked, client.map_status(403, ""))
    }

    @Test
    fun backend_errors_map_to_specific_types() {
        assertEquals(
            AccountApiError.InvalidCredentials,
            client.map_status(401, "{\"error\":\"Invalid credentials\",\"code\":\"INVALID_CREDENTIALS\"}"),
        )
        assertEquals(
            AccountApiError.Suspended,
            client.map_status(403, "{\"error\":\"suspended\",\"code\":\"ACCOUNT_SUSPENDED\"}"),
        )
        assertTrue(client.map_status(429, "{\"resets_at\":\"x\"}") is AccountApiError.RateLimited)
        assertEquals(AccountApiError.Server(502), client.map_status(502, "<html></html>"))
    }
}
