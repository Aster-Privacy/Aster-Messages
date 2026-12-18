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

import io.mockk.unmockkAll
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.astermail.messages.account.api.AccountApiError
import org.astermail.messages.account.api.AsterAuthClient
import org.astermail.messages.account.api.LoginRequest
import org.astermail.messages.account.ui.sign_in_error_res
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.fail
import org.junit.Test

class SignInApprovalMappingTest {
    private val guard_upgrade_body =
        """{"error":"Aster Guard needs to approve this sign-in, and this app version can't show the request. Update the app to the latest version, then sign in again.","code":"CLIENT_UPGRADE_REQUIRED"}"""
    private val storage_upgrade_body =
        """{"error":"This app version can't open your account. Update to the latest version, then sign in again.","code":"CLIENT_UPGRADE_REQUIRED"}"""

    private fun client_returning(code: Int, body: String): AsterAuthClient {
        val interceptor = Interceptor { chain ->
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

    @After
    fun tear_down() {
        unmockkAll()
    }

    @Test
    fun guard_upgrade_response_maps_to_sign_in_approval() {
        val client = client_returning(200, "{}")
        assertEquals(AccountApiError.SignInApprovalRequired, client.map_status(426, guard_upgrade_body))
    }

    @Test
    fun guard_required_response_maps_to_sign_in_approval() {
        val client = client_returning(200, "{}")
        assertEquals(
            AccountApiError.SignInApprovalRequired,
            client.map_status(403, """{"error":"x","code":"GUARD_REQUIRED","details":{"request_id":"r"}}"""),
        )
    }

    @Test
    fun other_upgrade_responses_still_map_to_upgrade_required() {
        val client = client_returning(200, "{}")
        assertEquals(AccountApiError.UpgradeRequired, client.map_status(426, storage_upgrade_body))
        assertEquals(AccountApiError.UpgradeRequired, client.map_status(426, """{"code":"CLIENT_UPGRADE_REQUIRED"}"""))
        assertEquals(AccountApiError.UpgradeRequired, client.map_status(409, guard_upgrade_body))
    }

    @Test
    fun login_refused_by_guard_surfaces_the_approval_message() = runTest {
        val client = client_returning(426, guard_upgrade_body)
        val error = try {
            client.login(LoginRequest(user_hash = "h", password_hash = "p"))
            fail("expected an AccountApiError")
            null
        } catch (e: AccountApiError) {
            e
        }
        assertEquals(AccountApiError.SignInApprovalRequired, error)
        assertEquals(R.string.account_error_sign_in_approval_required, sign_in_error_res(error!!))
        assertNotEquals(R.string.account_error_upgrade_required, sign_in_error_res(error))
    }
}
