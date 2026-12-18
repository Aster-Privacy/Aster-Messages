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

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.astermail.messages.account.api.AccountApiError
import org.astermail.messages.account.api.AsterAuthClient
import org.astermail.messages.account.api.LoginRequest
import org.astermail.messages.account.api.LoginResult
import org.astermail.messages.account.api.TotpLoginVerifyRequest
import org.astermail.messages.account.api.device_id_header
import org.astermail.messages.account.api.generate_device_id
import org.astermail.messages.account.api.is_valid_device_id
import org.astermail.messages.account.ui.is_backup_code_length
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AsterAuthClientTest {
    private class RecordedCall(val request: Request, val body: String)

    private class Canned(val code: Int, val body: String, val set_cookies: List<String> = emptyList())

    private val recorded = mutableListOf<RecordedCall>()
    private val parser = Json { ignoreUnknownKeys = true }

    private fun client_with(canned: Canned, device: String? = valid_device): AsterAuthClient {
        val interceptor = Interceptor { chain ->
            val request = chain.request()
            val buffer = Buffer()
            request.body?.writeTo(buffer)
            recorded.add(RecordedCall(request, buffer.readUtf8()))
            val builder = Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(canned.code)
                .message("recorded")
                .body(canned.body.toResponseBody("application/json".toMediaType()))
            canned.set_cookies.forEach { builder.addHeader("Set-Cookie", it) }
            builder.build()
        }
        val http = OkHttpClient.Builder().addInterceptor(interceptor).build()
        return AsterAuthClient(http = http, base_url = "https://app.astermail.org", device_id = { device })
    }

    private fun last(): RecordedCall = recorded.last()

    private fun body_json(): JsonObject = parser.parseToJsonElement(last().body).jsonObject

    private suspend fun expect_error(block: suspend () -> Unit): AccountApiError {
        try {
            block()
        } catch (e: AccountApiError) {
            return e
        }
        fail("expected an AccountApiError")
        throw IllegalStateException()
    }

    @Test
    fun salt_request_matches_backend_route_and_headers() = runTest {
        val client = client_with(Canned(200, """{"salt":"c2FsdA=="}"""))
        val response = client.get_user_salt("aGFzaA==")
        assertEquals("c2FsdA==", response.salt)
        val call = last()
        assertEquals("POST", call.request.method)
        assertEquals("/api/core/v1/auth/salt", call.request.url.encodedPath)
        assertEquals("aGFzaA==", body_json()["user_hash"]!!.jsonPrimitive.content)
        assertNull(call.request.header("Authorization"))
        assertNull(call.request.header("Cookie"))
        assertNull(call.request.header("X-CSRF-Token"))
        assertEquals(valid_device, call.request.header(device_id_header))
        assertTrue(call.request.header("User-Agent")!!.startsWith("AsterMail-"))
        assertEquals("https://app.astermail.org/", call.request.header("Referer"))
    }

    @Test
    fun login_sends_native_platform_and_trusted_device_cookie() = runTest {
        val client = client_with(Canned(200, recorded_login_response))
        val result = client.login(LoginRequest("aGFzaA==", "cHc=", remember_me = true), trusted_device_token = "td.token-1")
        val json = body_json()
        assertEquals("/api/core/v1/auth/login", last().request.url.encodedPath)
        assertEquals("android", json["client_platform"]!!.jsonPrimitive.content)
        assertTrue(json["remember_me"]!!.jsonPrimitive.boolean)
        assertEquals("aster_td=td.token-1", last().request.header("Cookie"))
        val success = result as LoginResult.Success
        assertEquals("b2a1c7de-6a3f-4c8e-9a51-2f0d3f7e8c11", success.response.user_id)
        assertEquals("access.jwt", success.response.access_token)
        assertEquals("refresh.jwt", success.response.refresh_token)
        assertEquals("1789000000:session.sig", success.response.csrf_token)
    }

    @Test
    fun login_falls_back_to_refresh_cookie_when_body_omits_it() = runTest {
        val body = recorded_login_response.replace(",\"refresh_token\":\"refresh.jwt\"", "")
        val client = client_with(Canned(200, body, listOf("aster_refresh=cookie.jwt; Path=/; HttpOnly; Secure")))
        val success = client.login(LoginRequest("aGFzaA==", "cHc=")) as LoginResult.Success
        assertEquals("cookie.jwt", success.response.refresh_token)
    }

    @Test
    fun login_detects_totp_challenge() = runTest {
        val client = client_with(
            Canned(200, """{"totp_required":true,"pending_login_token":"pending.jwt","available_methods":["totp","webauthn"]}"""),
        )
        val result = client.login(LoginRequest("aGFzaA==", "cHc="))
        assertEquals("pending.jwt", (result as LoginResult.TotpRequired).challenge.pending_login_token)
    }

    @Test
    fun login_passes_security_key_only_challenge_to_passkey_flow() = runTest {
        val client = client_with(
            Canned(200, """{"totp_required":true,"pending_login_token":"pending.jwt","available_methods":["webauthn"]}"""),
        )
        val challenge = (client.login(LoginRequest("aGFzaA==", "cHc=")) as LoginResult.TotpRequired).challenge
        assertEquals("pending.jwt", challenge.pending_login_token)
        assertEquals(listOf("webauthn"), challenge.available_methods)
    }

    @Test
    fun login_reads_backup_code_flag_and_leaves_it_unknown_when_missing() = runTest {
        val with_flag = client_with(
            Canned(200, """{"totp_required":true,"pending_login_token":"pending.jwt","available_methods":["webauthn"],"backup_code_available":false}"""),
        )
        val flagged = (with_flag.login(LoginRequest("aGFzaA==", "cHc=")) as LoginResult.TotpRequired).challenge
        assertEquals(false, flagged.backup_code_available)
        val without_flag = client_with(
            Canned(200, """{"totp_required":true,"pending_login_token":"pending.jwt","available_methods":["webauthn"]}"""),
        )
        val unflagged = (without_flag.login(LoginRequest("aGFzaA==", "cHc=")) as LoginResult.TotpRequired).challenge
        assertEquals(null, unflagged.backup_code_available)
    }

    @Test
    fun totp_verify_uses_verify_route_and_reads_trusted_device_cookie() = runTest {
        val client = client_with(
            Canned(200, recorded_login_response, listOf("aster_td=trusted.value; Path=/api/core/v1/auth; HttpOnly; Secure")),
        )
        val result = client.verify_totp_login(
            TotpLoginVerifyRequest(
                code = "123456",
                pending_login_token = "pending.jwt",
                trust_device = true,
                remember_me = true,
                device_label = "Pixel 9",
            ),
        )
        assertEquals("/api/core/v1/auth/totp/verify", last().request.url.encodedPath)
        val json = body_json()
        assertEquals("123456", json["code"]!!.jsonPrimitive.content)
        assertEquals("pending.jwt", json["pending_login_token"]!!.jsonPrimitive.content)
        assertTrue(json["trust_device"]!!.jsonPrimitive.boolean)
        assertTrue(json["remember_me"]!!.jsonPrimitive.boolean)
        assertEquals("Pixel 9", json["device_label"]!!.jsonPrimitive.content)
        assertEquals("trusted.value", result.trusted_device_token)
        assertEquals("refresh.jwt", result.response.refresh_token)
    }

    @Test
    fun backup_code_uses_backup_route() = runTest {
        val client = client_with(Canned(200, recorded_login_response))
        client.verify_totp_login(TotpLoginVerifyRequest(code = "ABCD-EFGH-JKMN", pending_login_token = "p"), backup_code = true)
        assertEquals("/api/core/v1/auth/totp/backup-code", last().request.url.encodedPath)
    }

    @Test
    fun refresh_sends_body_token_user_and_csrf() = runTest {
        val client = client_with(Canned(200, """{"csrf_token":"new.csrf","access_token":"new.access","refresh_token":"new.refresh"}"""))
        val response = client.refresh("old.refresh", "old.csrf", "b2a1c7de-6a3f-4c8e-9a51-2f0d3f7e8c11")
        val call = last()
        assertEquals("/api/core/v1/auth/refresh", call.request.url.encodedPath)
        val json = body_json()
        assertEquals("old.refresh", json["refresh_token"]!!.jsonPrimitive.content)
        assertEquals("b2a1c7de-6a3f-4c8e-9a51-2f0d3f7e8c11", json["expected_user_id"]!!.jsonPrimitive.content)
        assertEquals("old.csrf", call.request.header("X-CSRF-Token"))
        assertEquals("csrf_token=old.csrf", call.request.header("Cookie"))
        assertNull(call.request.header("Authorization"))
        assertEquals("new.access", response.access_token)
        assertEquals("new.refresh", response.refresh_token)
    }

    @Test
    fun refresh_omits_blank_user_id() = runTest {
        val client = client_with(Canned(200, """{"csrf_token":"c","access_token":"a"}"""))
        client.refresh("r", null, "")
        assertFalse(body_json().containsKey("expected_user_id"))
    }

    @Test
    fun logout_sends_bearer_and_csrf() = runTest {
        val client = client_with(Canned(200, "{}"))
        client.logout("access.jwt", "csrf.value")
        val call = last()
        assertEquals("/api/core/v1/auth/logout", call.request.url.encodedPath)
        assertEquals("Bearer access.jwt", call.request.header("Authorization"))
        assertEquals("csrf.value", call.request.header("X-CSRF-Token"))
    }

    @Test
    fun invalid_device_id_is_not_sent() = runTest {
        val client = client_with(Canned(200, """{"salt":"c2FsdA=="}"""), device = "short")
        client.get_user_salt("aGFzaA==")
        assertNull(last().request.header(device_id_header))
    }

    @Test
    fun recorded_error_shapes_map_to_specific_errors() = runTest {
        val cases = listOf(
            Canned(400, """{"error":"Invalid verification code","code":"INVALID_TWO_FACTOR_CODE"}""") to
                AccountApiError.InvalidTwoFactorCode,
            Canned(400, """{"error":"Invalid backup code","code":"INVALID_BACKUP_CODE"}""") to
                AccountApiError.InvalidBackupCode,
            Canned(400, """{"error":"That code was already used.","code":"TOTP_CODE_REPLAYED"}""") to
                AccountApiError.TwoFactorCodeReused,
            Canned(400, """{"error":"Sign-in session expired.","code":"PENDING_LOGIN_EXPIRED"}""") to
                AccountApiError.PendingLoginExpired,
            Canned(403, """{"error":"Device limit","code":"PLAN_LIMIT_EXCEEDED","details":{"effective_max":1}}""") to
                AccountApiError.PlanLimit,
            Canned(403, """{"error":"Check your email","code":"PENDING_EMAIL_VERIFICATION"}""") to
                AccountApiError.PendingVerification,
            Canned(403, """{"error":"Account temporarily locked.","code":"ACCOUNT_LOCKED"}""") to
                AccountApiError.AccountLocked,
            Canned(401, """{"error":"Invalid or expired token","code":"INVALID_TOKEN"}""") to
                AccountApiError.Unauthorized,
            Canned(403, """{"error":"CSRF token required","code":"CSRF_INVALID"}""") to
                AccountApiError.Blocked,
        )
        for ((canned, expected) in cases) {
            val client = client_with(canned)
            assertEquals(expected, expect_error { client.login(LoginRequest("aGFzaA==", "cHc=")) })
        }
        val limited_body =
            """{"error":"Too many failed login attempts","code":"RATE_LIMIT_EXCEEDED","resets_at":"2026-10-02T12:00:00+00:00"}"""
        val limited = expect_error { client_with(Canned(429, limited_body)).login(LoginRequest("aGFzaA==", "cHc=")) }
        assertEquals(AccountApiError.RateLimited("2026-10-02T12:00:00+00:00"), limited)
    }

    @Test
    fun malformed_success_body_is_unreadable() = runTest {
        val error = expect_error { client_with(Canned(200, "<html></html>")).login(LoginRequest("aGFzaA==", "cHc=")) }
        assertTrue(error is AccountApiError.Unreadable)
    }

    @Test
    fun generated_device_ids_pass_backend_validation() {
        repeat(20) { assertTrue(is_valid_device_id(generate_device_id())) }
        assertFalse(is_valid_device_id("short"))
        assertFalse(is_valid_device_id("aaaaaaaaaaaaaaaa:bad chars!"))
        assertFalse(is_valid_device_id("a".repeat(129)))
        assertFalse(is_valid_device_id(null))
    }

    @Test
    fun backup_codes_accept_current_and_legacy_lengths() {
        assertTrue(is_backup_code_length("ABCD-EFGH-JKMN"))
        assertTrue(is_backup_code_length("ABCDEFGH"))
        assertFalse(is_backup_code_length("ABCDEFG"))
        assertFalse(is_backup_code_length("ABCDEFGHJK"))
    }

    private companion object {
        const val valid_device = "0123456789abcdef0123456789abcdef"
        const val recorded_login_response =
            "{\"user_id\":\"b2a1c7de-6a3f-4c8e-9a51-2f0d3f7e8c11\",\"username\":\"alex\",\"email\":\"alex@astermail.org\"," +
                "\"csrf_token\":\"1789000000:session.sig\",\"encrypted_vault\":\"dmF1bHQ=\",\"vault_nonce\":\"bm9uY2U=\"," +
                "\"access_token\":\"access.jwt\",\"needs_prekey_replenishment\":false,\"refresh_token\":\"refresh.jwt\"}"
    }
}
