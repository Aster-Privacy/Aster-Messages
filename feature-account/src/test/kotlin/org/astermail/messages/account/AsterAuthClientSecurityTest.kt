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

import android.util.Log
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import java.io.IOException
import kotlin.random.Random
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.astermail.messages.account.api.AccountApiError
import org.astermail.messages.account.api.AsterAuthClient
import org.astermail.messages.account.api.AsterHttp
import org.astermail.messages.account.api.LoginRequest
import org.astermail.messages.account.api.LoginResult
import org.astermail.messages.account.api.device_id_header
import org.astermail.messages.account.api.parse_cookie_value
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AsterAuthClientSecurityTest {
    private class Canned(val code: Int, val body: String, val set_cookies: List<String> = emptyList())

    private val requests = mutableListOf<Request>()
    private val valid_device = "0123456789abcdef0123456789abcdef"
    private val login_body = """{"user_id":"u1","username":"user","email":"user@example.com","csrf_token":"csrf555","access_token":"acc555"}"""

    private fun client_with(canned: Canned, device: String? = valid_device): AsterAuthClient {
        val interceptor = Interceptor { chain ->
            val request = chain.request()
            requests.add(request)
            val builder = Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(canned.code)
                .message("recorded")
                .body(canned.body.toResponseBody("application/json".toMediaType()))
            canned.set_cookies.forEach { builder.addHeader("Set-Cookie", it) }
            builder.build()
        }
        return AsterAuthClient(OkHttpClient.Builder().addInterceptor(interceptor).build(), "https://app.astermail.org", { device })
    }

    private fun failing_client(error: IOException): AsterAuthClient {
        val interceptor = Interceptor { chain ->
            requests.add(chain.request())
            throw error
        }
        return AsterAuthClient(OkHttpClient.Builder().addInterceptor(interceptor).build(), "https://app.astermail.org", { valid_device })
    }

    private suspend fun expect_error(block: suspend () -> Unit): AccountApiError {
        try {
            block()
        } catch (e: AccountApiError) {
            return e
        }
        fail("expected an AccountApiError")
        throw IllegalStateException()
    }

    private fun capture_logs(): MutableList<String> {
        val messages = mutableListOf<String>()
        mockkStatic(Log::class)
        every { Log.d(any<String>(), any<String>()) } answers { messages.add(secondArg()); 0 }
        every { Log.w(any<String>(), any<String>()) } answers { messages.add(secondArg()); 0 }
        every { Log.w(any<String>(), any<String>(), any()) } answers { messages.add(secondArg()); 0 }
        every { Log.e(any<String>(), any<String>()) } answers { messages.add(secondArg()); 0 }
        every { Log.e(any<String>(), any<String>(), any()) } answers { messages.add(secondArg()); 0 }
        return messages
    }

    @After
    fun tear_down() {
        unmockkAll()
    }

    @Test
    fun cookie_value_is_read_from_a_standard_header() {
        assertEquals("tok555", parse_cookie_value(listOf("aster_refresh=tok555; Path=/; HttpOnly; Secure"), "aster_refresh="))
        assertEquals("tok555", parse_cookie_value(listOf("a=b; aster_refresh=tok555"), "aster_refresh="))
        assertEquals("tok555", parse_cookie_value(listOf("a=b, aster_refresh=tok555"), "aster_refresh="))
    }

    @Test
    fun cookie_value_ignores_prefix_lookalikes() {
        assertEquals("good", parse_cookie_value(listOf("xaster_refresh=evil; aster_refresh=good"), "aster_refresh="))
        assertNull(parse_cookie_value(listOf("xaster_refresh=evil"), "aster_refresh="))
        assertNull(parse_cookie_value(listOf("Path=/aster_refresh=evil"), "aster_refresh="))
        assertNull(parse_cookie_value(listOf("aster_refresh_old=evil"), "aster_refresh="))
        assertNull(parse_cookie_value(listOf("note=\"aster_refresh=evil\""), "aster_refresh="))
    }

    @Test
    fun cookie_value_skips_empty_values_and_missing_headers() {
        assertNull(parse_cookie_value(emptyList(), "aster_refresh="))
        assertNull(parse_cookie_value(listOf(""), "aster_refresh="))
        assertNull(parse_cookie_value(listOf("aster_refresh=; Max-Age=0"), "aster_refresh="))
        assertEquals("second", parse_cookie_value(listOf("aster_refresh=; Max-Age=0", "aster_refresh=second"), "aster_refresh="))
    }

    @Test
    fun cookie_value_stops_at_separators_and_whitespace() {
        assertEquals("abc", parse_cookie_value(listOf("aster_refresh=abc def"), "aster_refresh="))
        assertEquals("abc", parse_cookie_value(listOf("aster_refresh=abc,aster_td=zzz"), "aster_refresh="))
        assertEquals("abc", parse_cookie_value(listOf("aster_refresh=abc\r\nInjected: 1"), "aster_refresh="))
    }

    @Test
    fun cookie_value_never_contains_separators_for_seeded_random_headers() {
        val random = Random(20261003)
        val pieces = listOf("aster_refresh=", "aster_td=", ";", ",", " ", "\t", "\r\n", "=", "a", "Z", "9", "x", "Path=/", "\u0000", "é", "\"")
        repeat(5_000) {
            val headers = List(random.nextInt(0, 4)) { buildString { repeat(random.nextInt(0, 30)) { append(pieces[random.nextInt(pieces.size)]) } } }
            val value = parse_cookie_value(headers, "aster_refresh=")
            if (value != null) {
                assertTrue(value.isNotEmpty())
                assertFalse(headers.toString(), value.any { it == ';' || it == ',' || it.isWhitespace() })
            }
        }
    }

    @Test
    fun map_status_prefers_known_server_codes() {
        val client = client_with(Canned(200, "{}"))
        val cases = mapOf(
            "ACCOUNT_SUSPENDED" to AccountApiError.Suspended,
            "INVALID_CREDENTIALS" to AccountApiError.InvalidCredentials,
            "ACCOUNT_LOCKED" to AccountApiError.AccountLocked,
            "PENDING_EMAIL_VERIFICATION" to AccountApiError.PendingVerification,
            "VERIFICATION_REQUIRED" to AccountApiError.PendingVerification,
            "PLAN_LIMIT_EXCEEDED" to AccountApiError.PlanLimit,
            "ALREADY_SIGNED_IN_ON_DEVICE" to AccountApiError.AlreadySignedIn,
            "IP_NOT_ALLOWED" to AccountApiError.NetworkNotAllowed,
            "CLIENT_UPGRADE_REQUIRED" to AccountApiError.UpgradeRequired,
            "INVALID_TWO_FACTOR_CODE" to AccountApiError.InvalidTwoFactorCode,
            "INVALID_OR_EXPIRED_CODE" to AccountApiError.InvalidTwoFactorCode,
            "INVALID_BACKUP_CODE" to AccountApiError.InvalidBackupCode,
            "TOTP_CODE_REPLAYED" to AccountApiError.TwoFactorCodeReused,
            "PENDING_LOGIN_EXPIRED" to AccountApiError.PendingLoginExpired,
            "CAPTCHA_FAILED" to AccountApiError.CaptchaRequired,
            "CAPTCHA_REQUIRED" to AccountApiError.CaptchaRequired,
            "STEP_UP_REQUIRED" to AccountApiError.Blocked,
            "FORBIDDEN" to AccountApiError.Blocked,
        )
        cases.forEach { (code, expected) ->
            listOf(400, 401, 403, 429, 500).forEach { status ->
                assertEquals("$code $status", expected, client.map_status(status, """{"code":"$code"}"""))
            }
        }
        assertEquals(
            AccountApiError.RateLimited("2026-10-03T00:00:00Z"),
            client.map_status(400, """{"code":"RATE_LIMIT_EXCEEDED","resets_at":"2026-10-03T00:00:00Z"}"""),
        )
    }

    @Test
    fun map_status_falls_back_to_the_http_status() {
        val client = client_with(Canned(200, "{}"))
        assertEquals(AccountApiError.Validation("invalid request"), client.map_status(400, ""))
        assertEquals(AccountApiError.Validation("bad field"), client.map_status(422, """{"error":"bad field"}"""))
        assertEquals(AccountApiError.Unauthorized, client.map_status(401, "not json"))
        assertEquals(AccountApiError.Blocked, client.map_status(403, "<html>blocked</html>"))
        assertEquals(AccountApiError.Blocked, client.map_status(403, """{"error":"nope"}"""))
        assertEquals(AccountApiError.Suspended, client.map_status(403, """{"error":"Account SUSPENDED"}"""))
        assertEquals(AccountApiError.RateLimited(null), client.map_status(429, ""))
        assertEquals(AccountApiError.Server(503), client.map_status(503, ""))
        assertEquals(AccountApiError.Unknown(418, "TEAPOT"), client.map_status(418, """{"code":"TEAPOT"}"""))
    }

    @Test
    fun map_status_ignores_non_string_fields_and_odd_bodies() {
        val client = client_with(Canned(200, "{}"))
        assertEquals(AccountApiError.Unauthorized, client.map_status(401, """{"code":5}"""))
        assertEquals(AccountApiError.Unauthorized, client.map_status(401, """{"code":{"x":"ACCOUNT_SUSPENDED"}}"""))
        assertEquals(AccountApiError.Unauthorized, client.map_status(401, """["ACCOUNT_SUSPENDED"]"""))
        assertEquals(AccountApiError.Unauthorized, client.map_status(401, "null"))
        assertEquals(AccountApiError.RateLimited(null), client.map_status(429, """{"resets_at":7}"""))
        assertEquals(AccountApiError.Server(500), client.map_status(500, "{".repeat(50_000)))
    }

    @Test
    fun map_status_never_throws_for_seeded_random_bodies() {
        val client = client_with(Canned(200, "{}"))
        val random = Random(7)
        val pieces = listOf("{", "}", "[", "]", "\"", ":", ",", "code", "error", "resets_at", "ACCOUNT_SUSPENDED", "null", "1", " ", "\\", "\u0000", "é")
        repeat(3_000) {
            val body = buildString { repeat(random.nextInt(0, 30)) { append(pieces[random.nextInt(pieces.size)]) } }
            val status = random.nextInt(100, 600)
            assertTrue(body, runCatching { client.map_status(status, body) }.isSuccess)
        }
    }

    @Test
    fun unsafe_csrf_values_are_never_sent() = runTest {
        listOf("a; admin=1", "a,b", "a b", "a\r\nX-Injected: 1", "tok\u0000", "tökén", "").forEach { csrf ->
            requests.clear()
            client_with(Canned(200, """{"csrf_token":"c","access_token":"a"}""")).refresh("refresh555", csrf)
            val request = requests.single()
            assertNull(csrf, request.header("X-CSRF-Token"))
            assertNull(csrf, request.header("Cookie"))
        }
    }

    @Test
    fun safe_csrf_is_sent_as_header_and_cookie() = runTest {
        client_with(Canned(200, """{"csrf_token":"c","access_token":"a"}""")).refresh("refresh555", "csrf-555_ok")
        val request = requests.single()
        assertEquals("csrf-555_ok", request.header("X-CSRF-Token"))
        assertEquals("csrf_token=csrf-555_ok", request.header("Cookie"))
    }

    @Test
    fun unsafe_trusted_device_tokens_are_never_sent() = runTest {
        listOf("td; admin=1", "td,x", "td x", "td\r\nX: 1", "").forEach { token ->
            requests.clear()
            val result = client_with(Canned(200, login_body, listOf("aster_td=renewed"))).login(LoginRequest("h", "p"), token)
            assertNull(token, requests.single().header("Cookie"))
            assertNull(token, (result as LoginResult.Success).trusted_device_token)
        }
    }

    @Test
    fun hostile_device_ids_are_never_sent() = runTest {
        listOf("short", "a".repeat(129), "0123456789abcdef\r\nX: 1", "0123456789abcdef 0", "0123456789abcdéf", "").forEach { device ->
            requests.clear()
            client_with(Canned(200, """{"salt":"s"}"""), device).get_user_salt("hash")
            assertNull(device, requests.single().header(device_id_header))
        }
    }

    @Test
    fun header_injection_in_an_access_token_never_reaches_the_wire() = runTest {
        val outcome = runCatching { client_with(Canned(200, "{}")).logout("acc\r\nX-Injected: 1", "csrf555") }
        requests.forEach { request ->
            assertNull(request.header("X-Injected"))
            assertFalse(request.header("Authorization").orEmpty().contains('\n'))
        }
        assertTrue(outcome.isFailure || requests.isNotEmpty())
    }

    @Test
    fun malformed_success_bodies_become_unreadable() = runTest {
        listOf("", "null", "[]", "[1,2]", "{", "\"text\"", """{"totp_required":true}""", """{"user_id":"u1"}""").forEach { body ->
            val error = expect_error { client_with(Canned(200, body)).login(LoginRequest("h", "p")) }
            assertEquals(body, AccountApiError.Unreadable(200), error)
        }
    }

    @Test
    fun transport_failures_become_network_errors() = runTest {
        val error = expect_error { failing_client(IOException("reset")).get_user_salt("hash") }
        assertEquals(AccountApiError.Network, error)
    }

    @Test
    fun huge_error_bodies_are_mapped_without_crashing() = runTest {
        val body = "{\"code\":\"ACCOUNT_LOCKED\",\"error\":\"" + "x".repeat(2_000_000) + "\"}"
        assertEquals(AccountApiError.AccountLocked, expect_error { client_with(Canned(423, body)).get_user_salt("hash") })
    }

    @Test
    fun errors_never_log_tokens_or_bodies() = runTest {
        val messages = capture_logs()
        val secret_body = "{\"code\":\"EVIL\\r\\nINJECT secret-body-555\",\"error\":\"secret-detail-555\"}"
        expect_error { client_with(Canned(401, secret_body)).logout("access-secret-555", "csrf-secret-555") }
        expect_error { client_with(Canned(500, secret_body)).refresh("refresh-secret-555", "csrf-secret-555") }
        expect_error { failing_client(IOException("refresh-secret-555")).refresh("refresh-secret-555", "csrf-secret-555") }
        assertTrue(messages.isNotEmpty())
        messages.forEach { message ->
            listOf("access-secret-555", "csrf-secret-555", "refresh-secret-555", "secret-body-555", "secret-detail-555", "INJECT", "\n")
                .forEach { assertFalse(message, message.contains(it)) }
        }
    }

    @Test
    fun successful_sign_in_never_logs_credentials() = runTest {
        val messages = capture_logs()
        client_with(Canned(200, login_body, listOf("aster_refresh=refresh-secret-555"))).login(LoginRequest("user-hash-555", "password-hash-555"))
        messages.forEach { message ->
            listOf("user-hash-555", "password-hash-555", "refresh-secret-555", "acc555", "csrf555").forEach { assertFalse(message, message.contains(it)) }
        }
    }

    @Test
    fun error_messages_never_carry_the_response_body() = runTest {
        listOf(401, 403, 429, 500, 503, 418).forEach { status ->
            val error = expect_error { client_with(Canned(status, """{"error":"secret-detail-555"}""")).get_user_salt("hash") }
            assertFalse("$status", error.message.orEmpty().contains("secret-detail-555"))
        }
    }

    @Test
    fun unusable_access_tokens_are_refused_before_any_request() = runTest {
        listOf("acc\r\nX-Injected: 1", "acc\u0000", "t\u00f6k\u00e9n", "acc 555", "a".repeat(8_193)).forEach { token ->
            requests.clear()
            val error = expect_error { client_with(Canned(200, "{}")).get_profile(token) }
            assertEquals(token, AccountApiError.Unauthorized, error)
            assertTrue(token, requests.isEmpty())
        }
    }

    @Test
    fun sign_in_responses_with_unusable_tokens_are_unreadable() = runTest {
        val bodies = listOf(
            """{"user_id":"u1","username":"user","email":"user@example.com","csrf_token":"csrf555","access_token":"acc\r\nX: 1"}""",
            """{"user_id":"u1","username":"user","email":"user@example.com","csrf_token":"csrf555","access_token":"t\u00f6k"}""",
            """{"user_id":"u1","username":"user","email":"user@example.com","csrf_token":"c;x","access_token":"acc555"}""",
            """{"user_id":"u1","username":"user","email":"user@example.com","csrf_token":"csrf555","access_token":"acc555","refresh_token":"r\n"}""",
        )
        bodies.forEach { body ->
            assertEquals(body, AccountApiError.Unreadable(200), expect_error { client_with(Canned(200, body)).login(LoginRequest("h", "p")) })
        }
        val refresh_body = """{"csrf_token":"c","access_token":"acc\u0001"}"""
        assertEquals(AccountApiError.Unreadable(200), expect_error { client_with(Canned(200, refresh_body)).refresh("refresh555", "csrf555") })
    }

    @Test
    fun oversized_success_bodies_are_unreadable() = runTest {
        val body = login_body.dropLast(1) + ",\"pad\":\"" + "x".repeat(5_000_000) + "\"}"
        assertEquals(AccountApiError.Unreadable(200), expect_error { client_with(Canned(200, body)).login(LoginRequest("h", "p")) })
    }

    @Test
    fun oversized_error_bodies_fall_back_to_the_status() = runTest {
        val body = "{\"code\":\"ACCOUNT_LOCKED\",\"error\":\"" + "x".repeat(5_000_000) + "\"}"
        assertEquals(AccountApiError.Server(503), expect_error { client_with(Canned(503, body)).get_user_salt("hash") })
    }

    @Test
    fun deeply_nested_error_bodies_are_mapped_by_status() {
        val client = client_with(Canned(200, "{}"))
        assertEquals(AccountApiError.Server(500), client.map_status(500, "[".repeat(200_000)))
        assertEquals(AccountApiError.Server(500), client.map_status(500, "{\"a\":".repeat(100_000)))
    }

    @Test
    fun account_client_never_follows_redirects() {
        val client = AsterHttp.build_client()
        assertFalse(client.followRedirects)
        assertFalse(client.followSslRedirects)
    }
}
