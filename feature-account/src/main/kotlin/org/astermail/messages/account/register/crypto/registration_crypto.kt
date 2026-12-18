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
import org.astermail.messages.account.api.RecoveryShareData
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom

const val REGISTRATION_KDF_ITERATIONS = 310000

private const val vault_backup_info = "Aster Mail_Recovery_Vault_v1"

private val secure_random = SecureRandom()

class RegistrationIdentityKeypair(val public_key: ByteArray, val private_key: ByteArray)

class RegistrationVaultEnvelope(val encrypted_vault: ByteArray, val vault_nonce: ByteArray)

class RegistrationVaultBackup(val encrypted_data: String, val nonce: String, val salt: String)

fun registration_b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

fun generate_identity_keypair_struct(): RegistrationIdentityKeypair {
    val seed = ByteArray(32)
    secure_random.nextBytes(seed)
    val private_params = Ed25519PrivateKeyParameters(seed, 0)
    val public_params = private_params.generatePublicKey()
    val private_key = private_params.encoded
    val public_key = public_params.encoded
    seed.fill(0)
    return RegistrationIdentityKeypair(public_key = public_key, private_key = private_key)
}

fun sign_with_identity(private_key: ByteArray, message: ByteArray): ByteArray {
    val params = Ed25519PrivateKeyParameters(private_key, 0)
    val signer = Ed25519Signer()
    signer.init(true, params)
    signer.update(message, 0, message.size)
    return signer.generateSignature()
}

fun encrypt_vault_with_password(plaintext: ByteArray, password: ByteArray): RegistrationVaultEnvelope {
    val salt = ByteArray(PBKDF2_SALT_BYTES).also { secure_random.nextBytes(it) }
    val nonce = ByteArray(AES_GCM_NONCE_BYTES).also { secure_random.nextBytes(it) }
    val key_bytes = PasswordKdf.derive_aes_key(password, salt, REGISTRATION_KDF_ITERATIONS, PBKDF2_KEY_BITS)
    val ciphertext = try {
        AesGcm.encrypt(key_bytes, nonce, plaintext)
    } finally {
        key_bytes.fill(0)
    }
    return RegistrationVaultEnvelope(encrypted_vault = salt + ciphertext, vault_nonce = nonce)
}

fun build_vault_json(
    identity_private_key_b64: String,
    signed_prekey_private_b64: String,
    recovery_codes: List<String>,
    armored_private_key: String,
): String {
    val obj = JSONObject()
    obj.put("version", 1)
    obj.put("identity_private_key", identity_private_key_b64)
    obj.put("signed_prekey_private", signed_prekey_private_b64)
    obj.put("created_at", System.currentTimeMillis() / 1000L)
    if (recovery_codes.isNotEmpty()) {
        val array = JSONArray()
        recovery_codes.forEach { array.put(it) }
        obj.put("recovery_codes", array)
    }
    obj.put("identity_key", armored_private_key)
    return obj.toString()
}

fun encrypt_pgp_private_key_for_server(armored_private_key: String, password: String): Pair<String, String> {
    val password_chars = password.toCharArray()
    try {
        val rng = SecureRandom()
        val salt = ByteArray(PBKDF2_SALT_BYTES).also { rng.nextBytes(it) }
        val nonce = ByteArray(AES_GCM_NONCE_BYTES).also { rng.nextBytes(it) }
        val derived = PasswordKdf.derive_aes_key(password_chars, salt, REGISTRATION_KDF_ITERATIONS)
        val ciphertext = try {
            AesGcm.encrypt(derived, nonce, armored_private_key.toByteArray(Charsets.UTF_8))
        } finally {
            derived.fill(0)
        }
        return registration_b64(salt + ciphertext) to registration_b64(nonce)
    } finally {
        password_chars.fill(' ')
    }
}

fun backup_vault_bytes(vault: JSONObject, passphrase: ByteArray): ByteArray {
    val chars = passphrase_chars(passphrase)
    try {
        return build_backup_vault(vault, chars).toString().toByteArray(Charsets.UTF_8)
    } finally {
        chars.fill('\u0000')
        passphrase.fill(0)
    }
}

fun generate_recovery_verifier_salt(): ByteArray =
    ByteArray(PBKDF2_SALT_BYTES).also { secure_random.nextBytes(it) }

fun generate_recovery_share(code: String, recovery_key: ByteArray, verifier_salt: ByteArray): RecoveryShareData {
    val code_hash = hash_recovery_code(code)
    val salt = ByteArray(PBKDF2_SALT_BYTES).also { secure_random.nextBytes(it) }
    val nonce = ByteArray(AES_GCM_NONCE_BYTES).also { secure_random.nextBytes(it) }
    val derived = PasswordKdf.derive_aes_key(canonicalize_recovery_code(code), salt, REGISTRATION_KDF_ITERATIONS)
    val encrypted = try {
        AesGcm.encrypt(derived, nonce, recovery_key)
    } finally {
        derived.fill(0)
    }
    return RecoveryShareData(
        code_hash = code_hash,
        code_salt = registration_b64(salt),
        encrypted_recovery_key = registration_b64(encrypted),
        recovery_key_nonce = registration_b64(nonce),
        verifier_salt = registration_b64(verifier_salt),
        code_verifier = registration_b64(derive_code_verifier(raw_recovery_code_hash(code), verifier_salt)),
    )
}

fun encrypt_vault_backup(vault: ByteArray, recovery_key: ByteArray): RegistrationVaultBackup {
    val salt = ByteArray(PBKDF2_SALT_BYTES).also { secure_random.nextBytes(it) }
    val nonce = ByteArray(AES_GCM_NONCE_BYTES).also { secure_random.nextBytes(it) }
    val derived = hkdf_sha256(recovery_key, salt, vault_backup_info.toByteArray(Charsets.UTF_8), 32)
    val encrypted = try {
        AesGcm.encrypt(derived, nonce, vault)
    } finally {
        derived.fill(0)
    }
    return RegistrationVaultBackup(
        encrypted_data = registration_b64(encrypted),
        nonce = registration_b64(nonce),
        salt = registration_b64(salt),
    )
}
