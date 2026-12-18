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
import org.astermail.messages.account.api.AsterAuthClient
import org.astermail.messages.account.api.AsterHttp
import org.astermail.messages.account.api.LoginHashing
import org.astermail.messages.account.api.LoginRequest
import org.astermail.messages.account.api.LoginResponse
import org.astermail.messages.account.api.LoginResult
import org.astermail.messages.account.api.read_vault_kdf_iterations
import org.astermail.messages.account.api.vault_level_header
import org.astermail.messages.account.sync.aes_gcm_seal
import org.astermail.messages.account.sync.encode_base64
import org.astermail.messages.account.sync.preferences_key_for_identity
import org.astermail.messages.account.sync.preferences_key_from_vault
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VaultKdfTest {
    private val hashing = LoginHashing()
    private val password = "correct horse battery staple".toByteArray(Charsets.UTF_8)
    private val identity = "identity-key-material"

    private class Sealed(val vault: String, val nonce: String)

    private fun seal_vault(iterations: Int): Sealed {
        val salt = ByteArray(16) { (it + 3).toByte() }
        val nonce = ByteArray(12) { (it + 9).toByte() }
        val key = hashing.derive_password_hash(password, salt, iterations)
        val plaintext = "{\"identity_key\":\"$identity\"}".toByteArray(Charsets.UTF_8)
        val sealed = aes_gcm_seal(key, nonce, plaintext)
        return Sealed(encode_base64(salt + sealed), encode_base64(nonce))
    }

    private fun open_with(sealed: Sealed, iterations: Int): ByteArray? =
        preferences_key_from_vault(sealed.vault, sealed.nonce, password) { bytes, salt ->
            hashing.derive_password_hash(bytes, salt, iterations)
        }

    @Test
    fun reported_work_factor_maps_to_supported_values() {
        assertEquals(310000, read_vault_kdf_iterations(null))
        assertEquals(310000, read_vault_kdf_iterations(310000))
        assertEquals(600000, read_vault_kdf_iterations(600000))
    }

    @Test
    fun unsupported_work_factor_is_rejected() {
        assertNull(read_vault_kdf_iterations(0))
        assertNull(read_vault_kdf_iterations(1))
        assertNull(read_vault_kdf_iterations(100000))
        assertNull(read_vault_kdf_iterations(1200000))
        assertNull(read_vault_kdf_iterations(-310000))
    }

    @Test
    fun default_derivation_keeps_the_sign_in_work_factor() {
        val salt = ByteArray(32) { it.toByte() }
        assertArrayEquals(
            hashing.derive_password_hash(password, salt),
            hashing.derive_password_hash(password, salt, 310000),
        )
    }

    @Test
    fun strong_derivation_differs_from_legacy() {
        val salt = ByteArray(32) { it.toByte() }
        val legacy = hashing.derive_password_hash(password, salt, 310000)
        val strong = hashing.derive_password_hash(password, salt, 600000)
        assertEquals(32, strong.size)
        assertFalse(legacy.contentEquals(strong))
    }

    @Test
    fun legacy_vault_opens_with_legacy_work_factor() {
        val sealed = seal_vault(310000)
        assertArrayEquals(preferences_key_for_identity(identity), open_with(sealed, 310000))
    }

    @Test
    fun strong_vault_opens_with_strong_work_factor() {
        val sealed = seal_vault(600000)
        assertArrayEquals(preferences_key_for_identity(identity), open_with(sealed, 600000))
    }

    @Test
    fun strong_vault_does_not_open_with_legacy_work_factor() {
        val sealed = seal_vault(600000)
        assertNull(open_with(sealed, 310000))
    }

    @Test
    fun login_response_reads_reported_work_factor() {
        val body = """{"user_id":"u","username":"n","email":"e@astermail.org","csrf_token":"c","vault_kdf_iterations":600000}"""
        val parsed = AsterHttp.json.decodeFromString(LoginResponse.serializer(), body)
        assertEquals(600000, parsed.vault_kdf_iterations)
    }

    @Test
    fun login_response_without_work_factor_is_legacy() {
        val body = """{"user_id":"u","username":"n","email":"e@astermail.org","csrf_token":"c"}"""
        val parsed = AsterHttp.json.decodeFromString(LoginResponse.serializer(), body)
        assertNull(parsed.vault_kdf_iterations)
        assertEquals(310000, read_vault_kdf_iterations(parsed.vault_kdf_iterations))
    }

    private val seen = mutableListOf<Request>()

    private fun client_with(body: String): AsterAuthClient {
        val interceptor = Interceptor { chain ->
            seen.add(chain.request())
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("recorded")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        val http = OkHttpClient.Builder().addInterceptor(interceptor).build()
        return AsterAuthClient(http = http, base_url = "https://app.astermail.org", device_id = { null })
    }

    @Test
    fun salt_request_declares_vault_level() = runTest {
        client_with("""{"salt":"c2FsdA=="}""").get_user_salt("aGFzaA==")
        assertEquals("X-Aster-Vault-Level", vault_level_header)
        assertEquals("2", seen.last().header(vault_level_header))
    }

    @Test
    fun login_request_declares_vault_level_and_keeps_work_factor() = runTest {
        val body = """{"user_id":"u","username":"n","email":"e@astermail.org","csrf_token":"c","access_token":"a","refresh_token":"r","vault_kdf_iterations":600000}"""
        val result = client_with(body).login(LoginRequest("aGFzaA==", "cHc="))
        assertEquals("2", seen.last().header(vault_level_header))
        val success = result as LoginResult.Success
        assertNotNull(success.response.vault_kdf_iterations)
        assertEquals(600000, success.response.vault_kdf_iterations)
    }
}
