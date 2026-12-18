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

import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.params.HKDFParameters
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

const val AES_GCM_TAG_BITS = 128
const val AES_GCM_NONCE_BYTES = 12
const val PBKDF2_SALT_BYTES = 16
const val PBKDF2_KEY_BITS = 256

private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"

fun hkdf_sha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
    val generator = HKDFBytesGenerator(SHA256Digest())
    generator.init(HKDFParameters(ikm, salt, info))
    val out = ByteArray(length)
    generator.generateBytes(out, 0, length)
    return out
}

object PasswordKdf {
    fun derive_aes_key(
        password: CharArray,
        salt: ByteArray,
        iterations: Int,
        key_bits: Int = PBKDF2_KEY_BITS,
    ): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, key_bits)
        try {
            return SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun derive_aes_key(
        password: ByteArray,
        salt: ByteArray,
        iterations: Int,
        key_bits: Int = PBKDF2_KEY_BITS,
    ): ByteArray {
        val password_chars = String(password, Charsets.UTF_8).toCharArray()
        try {
            return derive_aes_key(password_chars, salt, iterations, key_bits)
        } finally {
            password_chars.fill('\u0000')
        }
    }

    fun derive_aes_key(
        password: String,
        salt: ByteArray,
        iterations: Int,
        key_bits: Int = PBKDF2_KEY_BITS,
    ): ByteArray {
        val password_chars = password.toCharArray()
        try {
            return derive_aes_key(password_chars, salt, iterations, key_bits)
        } finally {
            password_chars.fill('\u0000')
        }
    }
}

object AesGcm {
    fun encrypt(
        key: ByteArray,
        nonce: ByteArray,
        plaintext: ByteArray,
        aad: ByteArray? = null,
    ): ByteArray = run_cipher(Cipher.ENCRYPT_MODE, key, nonce, plaintext, aad)

    fun decrypt(
        key: ByteArray,
        nonce: ByteArray,
        ciphertext: ByteArray,
        aad: ByteArray? = null,
    ): ByteArray = run_cipher(Cipher.DECRYPT_MODE, key, nonce, ciphertext, aad)

    private fun run_cipher(
        mode: Int,
        key: ByteArray,
        nonce: ByteArray,
        input: ByteArray,
        aad: ByteArray?,
    ): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(AES_GCM_TAG_BITS, nonce))
        if (aad != null) cipher.updateAAD(aad)
        return cipher.doFinal(input)
    }
}
