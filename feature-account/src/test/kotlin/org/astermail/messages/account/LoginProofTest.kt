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
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.astermail.messages.account.api.AsterHttp
import org.astermail.messages.account.api.AuthSaltCollisionException
import org.astermail.messages.account.api.EnrollPasswordV2Request
import org.astermail.messages.account.api.LoginPinSource
import org.astermail.messages.account.api.LoginHashing
import org.astermail.messages.account.api.LoginProof
import org.astermail.messages.account.api.LoginProofChoice
import org.astermail.messages.account.api.LoginUpgradeRequiredException
import org.astermail.messages.account.api.PendingLoginEnrollment
import org.astermail.messages.account.api.RegisterRequest
import org.astermail.messages.account.api.SaltResponse
import org.astermail.messages.account.api.Argon2Params
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.Base64

class LoginProofTest {

    private class FakePins(initial: List<String> = emptyList()) : LoginPinSource {
        var entries: List<String> = initial
        override fun is_pinned(keys: List<String>): Boolean = LoginProof.is_pinned(entries, keys)
        override fun pin(keys: List<String>) {
            entries = LoginProof.add_pins(entries, keys)
        }
    }

    private fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    private val before_cutoff = LoginProof.LOGIN_V1_CUTOFF_MS - 1
    private val after_cutoff = LoginProof.LOGIN_V1_CUTOFF_MS

    private fun sample_v1(): ByteArray = ByteArray(32) { (it * 7 + 3).toByte() }

    @Test
    fun known_answer_zero_bytes() {
        assertEquals("jMxRO7LIMGjT0gRMvr9dAN9d9Fn7ymn9FtA/9eb54ew=", b64(LoginProof.derive_v2(ByteArray(32))))
    }

    @Test
    fun known_answer_counting_bytes() {
        val ikm = ByteArray(32) { it.toByte() }
        assertEquals("PSD43cjGUexfKi8te9TGr49vnKozhILpIV2MPUOhTPc=", b64(LoginProof.derive_v2(ikm)))
    }

    @Test
    fun derive_v2_never_returns_input() {
        val v1 = sample_v1()
        val v2 = LoginProof.derive_v2(v1)
        assertEquals(32, v2.size)
        assertFalse(v1.contentEquals(v2))
        assertArrayEquals(sample_v1(), v1)
    }

    @Test
    fun cutoff_is_february_first_2027_utc() {
        assertEquals(Instant.parse("2027-02-01T00:00:00Z").toEpochMilli(), LoginProof.LOGIN_V1_CUTOFF_MS)
        assertTrue(LoginProof.v1_proofs_allowed(before_cutoff))
        assertFalse(LoginProof.v1_proofs_allowed(after_cutoff))
    }

    @Test
    fun read_kdf_version_reads_known_versions_and_refuses_others() {
        assertEquals(2, LoginProof.read_kdf_version(JsonPrimitive(2)))
        assertEquals(1, LoginProof.read_kdf_version(null))
        assertEquals(1, LoginProof.read_kdf_version(JsonNull))
        assertEquals(1, LoginProof.read_kdf_version(JsonPrimitive(1)))
        val unknown = listOf(
            JsonPrimitive("2"),
            JsonPrimitive(2.0),
            JsonPrimitive(3),
            JsonPrimitive(0),
            JsonPrimitive(true),
            JsonObject(mapOf("v" to JsonPrimitive(2))),
        )
        unknown.forEach { value ->
            assertThrows(AuthSaltCollisionException::class.java) { LoginProof.read_kdf_version(value) }
        }
    }

    @Test
    fun salt_response_reads_kdf_version_and_tolerates_absence() {
        val with_version = AsterHttp.json.decodeFromString(SaltResponse.serializer(), """{"salt":"AAAA","kdf_version":2}""")
        assertEquals(2, LoginProof.read_kdf_version(with_version.kdf_version))
        val without = AsterHttp.json.decodeFromString(SaltResponse.serializer(), """{"salt":"AAAA"}""")
        assertEquals(1, LoginProof.read_kdf_version(without.kdf_version))
        val as_string = AsterHttp.json.decodeFromString(SaltResponse.serializer(), """{"salt":"AAAA","kdf_version":"2"}""")
        assertThrows(AuthSaltCollisionException::class.java) { LoginProof.read_kdf_version(as_string.kdf_version) }
    }

    @Test
    fun enroll_request_uses_spec_field_names() {
        val body = AsterHttp.json.encodeToString(EnrollPasswordV2Request.serializer(), EnrollPasswordV2Request("a", "b"))
        assertEquals("""{"password_hash":"a","password_hash_v2":"b"}""", body)
    }

    @Test
    fun register_request_carries_password_hash_v2() {
        val request = RegisterRequest(
            username = "u",
            user_hash = "h",
            password_hash = "v1",
            password_hash_v2 = "v2",
            password_salt = "s",
            argon2_params = Argon2Params(memory = 65536, iterations = 3, parallelism = 4),
            identity_key = "i",
            signed_prekey = "p",
            signed_prekey_signature = "g",
            encrypted_vault = "e",
            vault_nonce = "n",
            email_domain = "astermail.org",
        )
        val body = AsterHttp.json.encodeToString(RegisterRequest.serializer(), request)
        assertTrue(body.contains(""""password_hash_v2":"v2""""))
    }

    @Test
    fun choose_proof_rules() {
        assertEquals(LoginProofChoice.v2, LoginProof.choose_proof(2, pinned = false, now_ms = before_cutoff))
        assertEquals(LoginProofChoice.v2, LoginProof.choose_proof(2, pinned = true, now_ms = after_cutoff))
        assertEquals(LoginProofChoice.v1, LoginProof.choose_proof(1, pinned = false, now_ms = before_cutoff))
        assertThrows(AuthSaltCollisionException::class.java) {
            LoginProof.choose_proof(1, pinned = true, now_ms = before_cutoff)
        }
        assertThrows(LoginUpgradeRequiredException::class.java) {
            LoginProof.choose_proof(1, pinned = false, now_ms = after_cutoff)
        }
    }

    @Test
    fun address_pin_keys_cover_every_hash_variant() {
        assertEquals(listOf("h:dotless", "h:dotted"), LoginProof.address_pin_keys(listOf("dotless", "dotted")))
        assertEquals(listOf("h:same"), LoginProof.address_pin_keys(listOf("same", "same", " ")))
    }

    @Test
    fun pin_keys_use_id_and_hash() {
        assertEquals(listOf("u:id1", "h:hash1"), LoginProof.pin_keys("id1", "hash1"))
        assertEquals(listOf("h:hash1"), LoginProof.pin_keys(null, "hash1"))
        assertEquals(listOf("u:id1"), LoginProof.pin_keys("id1", " "))
        assertTrue(LoginProof.pin_keys(null, null).isEmpty())
    }

    @Test
    fun pin_list_is_capped_and_keeps_most_recent() {
        var entries = emptyList<String>()
        for (i in 0 until 80) entries = LoginProof.add_pins(entries, listOf("u:id$i"))
        assertEquals(LoginProof.max_pinned_accounts, entries.size)
        assertFalse(LoginProof.is_pinned(entries, listOf("u:id0")))
        assertTrue(LoginProof.is_pinned(entries, listOf("u:id79")))
        entries = LoginProof.add_pins(entries, listOf("u:id20"))
        assertEquals("u:id20", entries.last())
        assertEquals(LoginProof.max_pinned_accounts, entries.size)
    }

    @Test
    fun pin_storage_round_trips_and_drops_corrupt_entries() {
        val entries = listOf("u:id1", "h:hash1")
        assertEquals(entries, LoginProof.parse_pins(LoginProof.serialize_pins(entries)))
        val corrupt = "u:id1\n\nx:bad\nh:\nh:has space\nu:id1\nh:hash2"
        assertEquals(listOf("u:id1", "h:hash2"), LoginProof.parse_pins(corrupt))
        assertTrue(LoginProof.parse_pins(null).isEmpty())
        assertEquals(entries, LoginProof.add_pins(entries, listOf("bogus", "")))
    }

    @Test
    fun sign_in_sends_v2_and_pins_when_server_offers_v2() {
        val pins = FakePins()
        val v1 = sample_v1()
        val result = LoginProof.select_sign_in_proof(v1, 2, listOf("h:hash1"), pins, after_cutoff)
        assertArrayEquals(LoginProof.derive_v2(sample_v1()), result.proof)
        assertFalse(result.proof.contentEquals(sample_v1()))
        assertNull(result.enrollment)
        assertTrue(pins.is_pinned(listOf("h:hash1")))
    }

    @Test
    fun sign_in_sends_v1_with_enrollment_when_unpinned() {
        val pins = FakePins()
        val result = LoginProof.select_sign_in_proof(sample_v1(), 1, listOf("h:hash1"), pins, before_cutoff)
        assertArrayEquals(sample_v1(), result.proof)
        assertNotNull(result.enrollment)
        val enrollment = result.enrollment!!
        assertArrayEquals(sample_v1(), enrollment.v1)
        assertArrayEquals(LoginProof.derive_v2(sample_v1()), enrollment.v2)
        assertFalse(pins.is_pinned(listOf("h:hash1")))
        enrollment.wipe()
        assertTrue(enrollment.v1.all { it == 0.toByte() } && enrollment.v2.all { it == 0.toByte() })
    }

    @Test
    fun v1_sign_in_on_an_unpinned_address_pins_only_after_enrollment() = runTest {
        val pins = FakePins()
        val address_keys = LoginProof.address_pin_keys(listOf("dotless", "dotted"))
        val result = LoginProof.select_sign_in_proof(sample_v1(), 1, address_keys, pins, before_cutoff)
        val enrollment = result.enrollment!!
        assertTrue(pins.entries.isEmpty())
        val session_keys = LoginProof.pin_keys("id1", "dotless")
        assertTrue(LoginProof.flush_enrollment(enrollment, session_keys, pins) { _, _ -> true })
        assertEquals(session_keys, pins.entries)
        assertThrows(AuthSaltCollisionException::class.java) {
            LoginProof.select_sign_in_proof(sample_v1(), 1, address_keys, pins, before_cutoff)
        }
    }

    @Test
    fun sign_in_refuses_older_proof_for_pinned_account() {
        val pins = FakePins(listOf("h:hash1"))
        assertThrows(AuthSaltCollisionException::class.java) {
            LoginProof.select_sign_in_proof(sample_v1(), 1, listOf("h:hash1"), pins, before_cutoff)
        }
    }

    @Test
    fun sign_in_refuses_older_proof_after_cutoff() {
        assertThrows(LoginUpgradeRequiredException::class.java) {
            LoginProof.select_sign_in_proof(sample_v1(), 1, listOf("h:hash1"), FakePins(), after_cutoff)
        }
    }

    @Test
    fun sign_in_refuses_older_proof_when_only_the_other_address_variant_is_pinned() {
        val pins = FakePins(listOf("h:dotless"))
        assertThrows(AuthSaltCollisionException::class.java) {
            LoginProof.select_sign_in_proof(sample_v1(), 1, LoginProof.address_pin_keys(listOf("dotless", "dotted")), pins, before_cutoff)
        }
    }

    @Test
    fun proof_over_the_vault_salt_never_equals_the_vault_key_after_cutoff() {
        val password = "correct horse battery".toByteArray(Charsets.UTF_8)
        val vault_salt = ByteArray(32) { (it + 1).toByte() }
        val hashing = LoginHashing()
        val vault_key = hashing.derive_password_hash(password.copyOf(), vault_salt)
        val v1 = hashing.derive_password_hash(password.copyOf(), vault_salt)
        for (offered in listOf(0, 1, 3)) {
            assertThrows(SecurityException::class.java) {
                LoginProof.select_sign_in_proof(v1.copyOf(), offered, emptyList(), FakePins(), after_cutoff)
            }
        }
        val proof = LoginProof.select_sign_in_proof(v1.copyOf(), 2, emptyList(), FakePins(), after_cutoff).proof
        assertFalse(proof.contentEquals(vault_key))
    }

    @Test
    fun enrollment_pins_only_on_success() = runTest {
        val keys = listOf("u:id1", "h:hash1")
        val failing = FakePins()
        val enrollment = PendingLoginEnrollment(sample_v1(), LoginProof.derive_v2(sample_v1()))
        assertFalse(LoginProof.flush_enrollment(enrollment, keys, failing) { _, _ -> false })
        assertFalse(LoginProof.flush_enrollment(enrollment, keys, failing) { _, _ -> throw IllegalStateException("offline") })
        assertTrue(failing.entries.isEmpty())
        val passing = FakePins()
        var sent_v1: ByteArray? = null
        var sent_v2: ByteArray? = null
        assertTrue(
            LoginProof.flush_enrollment(enrollment, keys, passing) { v1, v2 ->
                sent_v1 = v1.copyOf()
                sent_v2 = v2.copyOf()
                true
            },
        )
        assertArrayEquals(sample_v1(), sent_v1)
        assertArrayEquals(LoginProof.derive_v2(sample_v1()), sent_v2)
        assertEquals(keys, passing.entries)
    }

    @Test
    fun step_up_sends_v2_when_server_offers_v2() = runTest {
        val pins = FakePins()
        val proof = LoginProof.select_step_up_proof(sample_v1(), 2, listOf("u:id1"), pins, after_cutoff) { _, _ -> error("not called") }
        assertArrayEquals(LoginProof.derive_v2(sample_v1()), proof)
        assertTrue(pins.is_pinned(listOf("u:id1")))
    }

    @Test
    fun step_up_sends_v2_after_inline_enrollment_succeeds() = runTest {
        val pins = FakePins()
        val proof = LoginProof.select_step_up_proof(sample_v1(), 1, listOf("u:id1"), pins, before_cutoff) { _, _ -> true }
        assertArrayEquals(LoginProof.derive_v2(sample_v1()), proof)
        assertTrue(pins.is_pinned(listOf("u:id1")))
    }

    @Test
    fun step_up_falls_back_to_v1_when_enrollment_fails() = runTest {
        val pins = FakePins()
        val proof = LoginProof.select_step_up_proof(sample_v1(), 1, listOf("u:id1"), pins, before_cutoff) { _, _ -> false }
        assertArrayEquals(sample_v1(), proof)
        assertFalse(pins.is_pinned(listOf("u:id1")))
    }

    @Test
    fun step_up_refuses_older_proof_for_pinned_account() = runTest {
        val pins = FakePins(listOf("u:id1"))
        var called = false
        val failure = runCatching {
            LoginProof.select_step_up_proof(sample_v1(), 1, listOf("u:id1"), pins, before_cutoff) { _, _ -> called = true; true }
        }.exceptionOrNull()
        assertTrue(failure is AuthSaltCollisionException)
        assertFalse(called)
    }

    @Test
    fun step_up_refuses_older_proof_after_cutoff() = runTest {
        val failure = runCatching {
            LoginProof.select_step_up_proof(sample_v1(), 1, listOf("u:id1"), FakePins(), after_cutoff) { _, _ -> true }
        }.exceptionOrNull()
        assertTrue(failure is LoginUpgradeRequiredException)
    }

    @Test
    fun login_salts_outside_the_server_limits_are_refused() {
        LoginProof.require_usable_salt(ByteArray(16) { it.toByte() })
        LoginProof.require_usable_salt(ByteArray(32) { it.toByte() })
        LoginProof.require_usable_salt(ByteArray(64) { it.toByte() })
        listOf(0, 1, 4, 15, 65, 1024).forEach { size ->
            assertThrows("size $size", AuthSaltCollisionException::class.java) {
                LoginProof.require_usable_salt(ByteArray(size) { it.toByte() })
            }
        }
    }

    @Test
    fun constant_login_salts_are_refused() {
        assertThrows(AuthSaltCollisionException::class.java) { LoginProof.require_usable_salt(ByteArray(32)) }
        assertThrows(AuthSaltCollisionException::class.java) { LoginProof.require_usable_salt(ByteArray(32) { 7 }) }
    }
}
