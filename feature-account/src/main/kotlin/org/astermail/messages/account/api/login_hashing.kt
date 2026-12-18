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

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.Arrays
import java.util.Base64
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

const val login_pbkdf2_iterations = 310000

const val vault_kdf_default_iterations = 310000

const val vault_kdf_strong_iterations = 600000

const val vault_level_header = "X-Aster-Vault-Level"

const val vault_level_supported = "2"

fun read_vault_kdf_iterations(value: Int?): Int? = when (value) {
    null, vault_kdf_default_iterations -> vault_kdf_default_iterations
    vault_kdf_strong_iterations -> vault_kdf_strong_iterations
    else -> null
}

private const val login_hash_bits = 256

private const val default_domain = "astermail.org"

fun normalize_email(input: String): String {
    val trimmed = input.trim().lowercase(Locale.ROOT)
    return if (trimmed.contains('@')) trimmed else "$trimmed@$default_domain"
}

fun normalize_address_ignoring_dots(address: String): String {
    val lowered = address.lowercase(Locale.ROOT).trim()
    val at = lowered.lastIndexOf('@')
    if (at == -1) return lowered.replace(".", "")
    return lowered.substring(0, at).replace(".", "") + lowered.substring(at)
}

fun hex_to_bytes(hex: String): ByteArray {
    require(hex.length % 2 == 0) { "hex length must be even" }
    return ByteArray(hex.length / 2) { index ->
        hex.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
}

class LoginHashing {
    fun user_hash(email: String): String = sha256_base64(normalize_address_ignoring_dots(email))

    fun user_hash_keeping_dots(email: String): String = sha256_base64(email.lowercase(Locale.ROOT).trim())

    private fun sha256_base64(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(digest)
    }

    fun derive_password_hash(
        password: ByteArray,
        salt: ByteArray,
        iterations: Int = login_pbkdf2_iterations,
    ): ByteArray {
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
        val buffer: CharBuffer = decoder.decode(ByteBuffer.wrap(password))
        val chars = CharArray(buffer.remaining())
        buffer.get(chars)
        if (buffer.hasArray()) Arrays.fill(buffer.array(), '\u0000')
        val spec = PBEKeySpec(chars, salt, iterations, login_hash_bits)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            Arrays.fill(chars, '\u0000')
        }
    }
}
