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

package org.astermail.messages.account.register.crypto

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

const val RECOVERY_CODE_SET_SIZE = 10

private const val recovery_code_alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
private const val recovery_code_segment_length = 4
private val recovery_code_segment_counts = listOf(4, 3)

fun canonicalize_recovery_code(code: String): String {
    val upper = code.uppercase(java.util.Locale.ROOT)
    val stripped = upper.filter { it in 'A'..'Z' || it in '0'..'9' }

    if (stripped.startsWith("ASTER")) {
        val body = stripped.substring(5)

        for (segment_count in recovery_code_segment_counts) {
            if (body.length != segment_count * recovery_code_segment_length) continue

            val segments = (0 until segment_count).map {
                body.substring(
                    it * recovery_code_segment_length,
                    (it + 1) * recovery_code_segment_length,
                )
            }

            return "ASTER-" + segments.joinToString("-")
        }
    }

    return upper.filter { it in 'A'..'Z' || it in '0'..'9' || it == '-' }
}

fun is_valid_recovery_code(code: String): Boolean {
    val segments = canonicalize_recovery_code(code).split("-")

    if (segments.firstOrNull() != "ASTER") return false
    if (!recovery_code_segment_counts.contains(segments.size - 1)) return false

    return segments.drop(1).all { segment ->
        segment.length == recovery_code_segment_length &&
            segment.all { it in 'A'..'Z' || it in '0'..'9' }
    }
}

fun generate_recovery_codes(count: Int = RECOVERY_CODE_SET_SIZE): List<String> {
    val random = SecureRandom()

    return (1..count).map {
        val segments = (1..4).map {
            (1..recovery_code_segment_length)
                .map { recovery_code_alphabet[random.nextInt(recovery_code_alphabet.length)] }
                .joinToString("")
        }

        "ASTER-" + segments.joinToString("-")
    }
}

fun hash_recovery_code(code: String): String =
    Base64.encodeToString(raw_recovery_code_hash(code), Base64.NO_WRAP)

fun raw_recovery_code_hash(code: String): ByteArray {
    val canonical = canonicalize_recovery_code(code)

    return MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
}

fun recovery_code_verifier(raw_hash: ByteArray): ByteArray =
    RECOVERY_VERIFIER_PREFIX + recovery_code_digest(raw_hash)

fun derive_code_verifier(raw_hash: ByteArray, verifier_salt: ByteArray): ByteArray {
    val password = recovery_code_digest(raw_hash).joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }

    return PasswordKdf.derive_aes_key(password, verifier_salt, REGISTRATION_KDF_ITERATIONS)
}

fun salted_recovery_verifier(code_verifier: ByteArray, verifier_salt: ByteArray): ByteArray {
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update(SALTED_VERIFIER_DOMAIN.toByteArray(Charsets.UTF_8))
    digest.update(verifier_salt)
    digest.update(code_verifier)

    return SALTED_VERIFIER_PREFIX + verifier_salt + digest.digest()
}

fun matches_stored_recovery_code(code: String, stored: ByteArray): Boolean {
    val raw_hash = raw_recovery_code_hash(code)
    val expected = if (is_salted_verifier(stored)) {
        val salt_start = SALTED_VERIFIER_PREFIX.size
        val verifier_salt = stored.copyOfRange(salt_start, salt_start + PBKDF2_SALT_BYTES)
        salted_recovery_verifier(derive_code_verifier(raw_hash, verifier_salt), verifier_salt)
    } else if (stored.size == raw_hash.size) {
        raw_hash
    } else {
        recovery_code_verifier(raw_hash)
    }

    return MessageDigest.isEqual(expected, stored)
}

private fun is_salted_verifier(stored: ByteArray): Boolean =
    stored.size == SALTED_VERIFIER_PREFIX.size + PBKDF2_SALT_BYTES + RECOVERY_DIGEST_BYTES &&
        stored.copyOf(SALTED_VERIFIER_PREFIX.size).contentEquals(SALTED_VERIFIER_PREFIX)

private fun recovery_code_digest(raw_hash: ByteArray): ByteArray {
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update(RECOVERY_VERIFIER_DOMAIN.toByteArray(Charsets.UTF_8))
    digest.update(raw_hash)

    return digest.digest()
}

private const val RECOVERY_DIGEST_BYTES = 32
private const val RECOVERY_VERIFIER_DOMAIN = "aster-recovery-verifier-v2"
private const val SALTED_VERIFIER_DOMAIN = "aster-recovery-verifier-v3"
private val RECOVERY_VERIFIER_PREFIX = "ARV2".toByteArray(Charsets.US_ASCII)
private val SALTED_VERIFIER_PREFIX = "ARV3".toByteArray(Charsets.US_ASCII)
