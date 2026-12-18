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
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.astermail.messages.account.api.AccountApiError
import org.astermail.messages.account.api.AsterAuthClient
import org.astermail.messages.account.api.LoginRequest
import org.astermail.messages.account.api.TotpLoginVerifyRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.fail
import org.junit.Test

class SignInGuardCapabilityTest {
    private val requests = mutableListOf<Request>()

    private val guard_required_body =
        """{"error":"approval needed","code":"GUARD_REQUIRED","details":{"request_id":"00112233-4455-6677-8899-aabbccddeeff","guard_token":"gt-1","expires_at":"2026-12-08T10:05:00Z","user_id":"u-1","methods":["number","code"]}}"""

    private fun client_returning(code: Int, body: String): AsterAuthClient {
        val interceptor = Interceptor { chain ->
            requests.add(chain.request())
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("recorded")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        return AsterAuthClient(OkHttpClient.Builder().addInterceptor(interceptor).build(), "https://app.astermail.org", { "0123456789abcdef0123456789abcdef" })
    }

    private suspend fun error_of(block: suspend () -> Unit): AccountApiError = try {
        block()
        fail("expected an AccountApiError")
        throw IllegalStateException()
    } catch (e: AccountApiError) {
        e
    }

    @Test
    fun password_login_declares_sign_in_approval_support() = runTest {
        val client = client_returning(403, guard_required_body)
        error_of { client.login(LoginRequest(user_hash = "h", password_hash = "p")) }
        assertEquals("1", requests.single().header("x-aster-guard"))
    }

    @Test
    fun two_factor_verify_declares_sign_in_approval_support() = runTest {
        val client = client_returning(403, guard_required_body)
        error_of { client.verify_totp_login(TotpLoginVerifyRequest(code = "123456", pending_login_token = "t")) }
        assertEquals("1", requests.single().header("x-aster-guard"))
    }

    @Test
    fun guard_challenge_starts_the_approval_step_instead_of_a_dead_end() = runTest {
        val client = client_returning(403, guard_required_body)
        val error = error_of { client.login(LoginRequest(user_hash = "h", password_hash = "p")) }
        assertNotEquals(AccountApiError.SignInApprovalRequired, error)
        assertEquals("GuardRequired", error.javaClass.simpleName)
    }
}
