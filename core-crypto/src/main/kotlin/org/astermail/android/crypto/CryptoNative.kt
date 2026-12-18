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

package org.astermail.android.crypto

class NativeCryptoUnavailable(cause: Throwable) : IllegalStateException("aster_crypto_ffi is not loaded", cause)

object CryptoNative {
    private const val library_name = "aster_crypto_ffi"

    @Volatile
    private var load_failure: Throwable? = null

    private val loaded: Boolean = try {
        System.loadLibrary(library_name)
        true
    } catch (e: UnsatisfiedLinkError) {
        load_failure = e
        false
    }

    fun ensure_loaded() {
        if (!loaded) throw NativeCryptoUnavailable(load_failure ?: IllegalStateException("unknown"))
    }

    fun is_available(): Boolean = loaded

    @JvmStatic external fun derive_password_hash(password: ByteArray, salt: ByteArray, iterations: Int): ByteArray?

    @JvmStatic external fun derive_pbkdf2_hash(password: ByteArray, salt: ByteArray, iterations: Int): ByteArray?

    @JvmStatic external fun generate_identity_keypair(): ByteArray?

    @JvmStatic external fun sign_with_identity(private_key: ByteArray, message: ByteArray): ByteArray?

    @JvmStatic external fun encrypt_vault(plaintext: ByteArray, password_hash: ByteArray): ByteArray?

    @JvmStatic external fun decrypt_vault(encrypted: ByteArray, password_hash: ByteArray): ByteArray?

    @JvmStatic external fun generate_recovery_bytes(): ByteArray?

    @JvmStatic external fun hash_email(email: String): String?

    @JvmStatic external fun set_hash_email_pepper(pepper: ByteArray): Int

    @JvmStatic external fun ratchet_generate_keypair(): ByteArray?

    @JvmStatic external fun ratchet_session_init(local_private: ByteArray, remote_public: ByteArray, is_initiator: Boolean): ByteArray?

    @JvmStatic external fun ratchet_encrypt(session_state: ByteArray, plaintext: ByteArray): ByteArray?

    @JvmStatic external fun ratchet_decrypt(session_state: ByteArray, envelope: ByteArray): ByteArray?

    @JvmStatic external fun sha256_hex(input: ByteArray): String?

    @JvmStatic external fun random_bytes(length: Int): ByteArray?
}
