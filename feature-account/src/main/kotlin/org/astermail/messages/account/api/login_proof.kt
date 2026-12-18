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

package org.astermail.messages.account.api

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.astermail.messages.account.register.crypto.hkdf_sha256

class LoginUpgradeRequiredException(message: String) : SecurityException(message)

class AuthSaltCollisionException(message: String) : SecurityException(message)

const val login_salt_min_bytes = 16
const val login_salt_max_bytes = 64

interface LoginPinSource {
    fun is_pinned(keys: List<String>): Boolean
    fun pin(keys: List<String>)
}

enum class LoginProofChoice { v1, v2 }

class PendingLoginEnrollment(v1: ByteArray, v2: ByteArray) {
    val v1: ByteArray = v1.copyOf()
    val v2: ByteArray = v2.copyOf()

    fun wipe() {
        v1.fill(0)
        v2.fill(0)
    }
}

class SignInProof(val proof: ByteArray, val enrollment: PendingLoginEnrollment?)

object LoginProof {
    const val LOGIN_V1_CUTOFF_MS = 1_801_440_000_000L
    const val max_pinned_accounts = 64
    const val proof_bytes = 32
    private const val pin_separator = "\n"
    private val v2_info = "aster-login-v2".toByteArray(Charsets.UTF_8)

    fun derive_v2(v1: ByteArray): ByteArray = hkdf_sha256(v1, ByteArray(0), v2_info, proof_bytes)

    fun read_kdf_version(value: JsonElement?): Int {
        if (value == null || value is JsonNull) return 1
        val number = (value as? JsonPrimitive)?.takeUnless { it.isString }?.content
        return when (number) {
            "1" -> 1
            "2" -> 2
            else -> throw AuthSaltCollisionException("server sent an unknown login proof version")
        }
    }

    fun user_hash_pin_key(user_hash: String): String = "h:$user_hash"

    fun user_id_pin_key(user_id: String): String = "u:$user_id"

    fun pin_keys(user_id: String?, user_hash: String?): List<String> = listOfNotNull(
        user_id?.takeIf { it.isNotBlank() }?.let(::user_id_pin_key),
        user_hash?.takeIf { it.isNotBlank() }?.let(::user_hash_pin_key),
    )

    fun address_pin_keys(user_hashes: List<String>): List<String> =
        user_hashes.filter { it.isNotBlank() }.distinct().map(::user_hash_pin_key)

    fun require_usable_salt(salt: ByteArray) {
        if (salt.size !in login_salt_min_bytes..login_salt_max_bytes) {
            throw AuthSaltCollisionException("server sent a login salt of unusable length")
        }
        if (salt.all { it == salt[0] }) throw AuthSaltCollisionException("server sent a constant login salt")
    }

    fun v1_proofs_allowed(now_ms: Long): Boolean = now_ms < LOGIN_V1_CUTOFF_MS

    fun choose_proof(kdf_version: Int, pinned: Boolean, now_ms: Long): LoginProofChoice {
        if (kdf_version == 2) return LoginProofChoice.v2
        if (pinned) throw AuthSaltCollisionException("server offered the older login proof for a pinned account")
        if (!v1_proofs_allowed(now_ms)) throw LoginUpgradeRequiredException("account must move to the current login proof")
        return LoginProofChoice.v1
    }

    fun is_valid_pin_entry(entry: String): Boolean {
        if (entry.length < 3 || entry.length > 256) return false
        if (!entry.startsWith("h:") && !entry.startsWith("u:")) return false
        return entry.none { it.isWhitespace() || it.isISOControl() }
    }

    fun parse_pins(stored: String?): List<String> {
        if (stored.isNullOrEmpty()) return emptyList()
        return stored.split(pin_separator)
            .filter(::is_valid_pin_entry)
            .distinct()
            .takeLast(max_pinned_accounts)
    }

    fun serialize_pins(entries: List<String>): String = entries.joinToString(pin_separator)

    fun add_pins(entries: List<String>, keys: List<String>): List<String> {
        val fresh = keys.filter(::is_valid_pin_entry).distinct()
        if (fresh.isEmpty()) return entries
        return (entries.filter { it !in fresh } + fresh).takeLast(max_pinned_accounts)
    }

    fun is_pinned(entries: List<String>, keys: List<String>): Boolean = keys.any { it in entries }

    fun select_sign_in_proof(
        v1: ByteArray,
        kdf_version: Int,
        pin_keys: List<String>,
        pins: LoginPinSource,
        now_ms: Long,
    ): SignInProof {
        return when (choose_proof(kdf_version, pins.is_pinned(pin_keys), now_ms)) {
            LoginProofChoice.v2 -> {
                pins.pin(pin_keys)
                SignInProof(derive_v2(v1), null)
            }
            LoginProofChoice.v1 -> {
                val v2 = derive_v2(v1)
                val enrollment = PendingLoginEnrollment(v1, v2)
                v2.fill(0)
                SignInProof(v1.copyOf(), enrollment)
            }
        }
    }

    suspend fun select_step_up_proof(
        v1: ByteArray,
        kdf_version: Int,
        pin_keys: List<String>,
        pins: LoginPinSource,
        now_ms: Long,
        enroll: suspend (ByteArray, ByteArray) -> Boolean,
    ): ByteArray {
        return when (choose_proof(kdf_version, pins.is_pinned(pin_keys), now_ms)) {
            LoginProofChoice.v2 -> {
                pins.pin(pin_keys)
                derive_v2(v1)
            }
            LoginProofChoice.v1 -> {
                val v2 = derive_v2(v1)
                if (run_enroll(enroll, v1, v2)) {
                    pins.pin(pin_keys)
                    v2
                } else {
                    v2.fill(0)
                    v1.copyOf()
                }
            }
        }
    }

    suspend fun flush_enrollment(
        enrollment: PendingLoginEnrollment,
        pin_keys: List<String>,
        pins: LoginPinSource,
        enroll: suspend (ByteArray, ByteArray) -> Boolean,
    ): Boolean {
        val enrolled = run_enroll(enroll, enrollment.v1, enrollment.v2)
        if (enrolled) pins.pin(pin_keys)
        return enrolled
    }

    private suspend fun run_enroll(
        enroll: suspend (ByteArray, ByteArray) -> Boolean,
        v1: ByteArray,
        v2: ByteArray,
    ): Boolean = try {
        enroll(v1, v2)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Throwable) {
        false
    }
}
