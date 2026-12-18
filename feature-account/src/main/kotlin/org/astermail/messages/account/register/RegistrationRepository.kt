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

package org.astermail.messages.account.register

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.astermail.messages.account.AccountRepository
import org.astermail.messages.account.AccountState
import org.astermail.messages.account.api.Argon2Params
import org.astermail.messages.account.api.AsterAuthClient
import org.astermail.messages.account.api.ClientPgpKeyData
import org.astermail.messages.account.api.LoginHashing
import org.astermail.messages.account.api.LoginProof
import org.astermail.messages.account.api.LoginResponse
import org.astermail.messages.account.api.PendingLoginEnrollment
import org.astermail.messages.account.api.RegisterRequest
import org.astermail.messages.account.api.RegisterResponse
import org.astermail.messages.account.api.SaveRecoveryBackupRequest
import org.astermail.messages.account.api.SaveRecoveryEmailRequest
import org.astermail.messages.account.register.crypto.PasswordKdf
import org.astermail.messages.account.register.crypto.PgpKeyGenerator
import org.astermail.messages.account.register.crypto.PgpKeyPairResult
import org.astermail.messages.account.register.crypto.REGISTRATION_KDF_ITERATIONS
import org.astermail.messages.account.register.crypto.backup_vault_bytes
import org.astermail.messages.account.register.crypto.build_vault_json
import org.astermail.messages.account.register.crypto.encrypt_pgp_private_key_for_server
import org.astermail.messages.account.register.crypto.encrypt_recovery_email
import org.astermail.messages.account.register.crypto.encrypt_vault_backup
import org.astermail.messages.account.register.crypto.encrypt_vault_with_password
import org.astermail.messages.account.register.crypto.generate_identity_keypair_struct
import org.astermail.messages.account.register.crypto.generate_recovery_codes
import org.astermail.messages.account.register.crypto.generate_recovery_share
import org.astermail.messages.account.register.crypto.generate_recovery_verifier_salt
import org.astermail.messages.account.register.crypto.hash_recovery_email
import org.astermail.messages.account.register.crypto.normalize_recovery_email
import org.astermail.messages.account.register.crypto.registration_b64
import org.astermail.messages.account.register.crypto.sign_with_identity
import org.astermail.messages.sms.util.SafeLog
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

class RegistrationResult(
    val recovery_codes: List<String>,
    val recovery_backup_saved: Boolean,
    val recovery_email_required: Boolean,
    val session_adopted: Boolean,
)

sealed class RegistrationError(message: String) : Exception(message) {
    object UnsupportedDomain : RegistrationError("unsupported email domain")

    object KeyGenerationFailed : RegistrationError("key generation failed")

    object SessionUnavailable : RegistrationError("registration session unavailable")
}

private class RegisteredSession(
    val email: String,
    val access_token: String,
    val csrf_token: String,
    val identity_key: String,
    val adopted: Boolean,
)

class RegistrationRepository(
    private val repo: AccountRepository,
    private val client: AsterAuthClient,
) {
    private val hashing = LoginHashing()
    private val pending_recovery_backup = AtomicReference<SaveRecoveryBackupRequest?>(null)
    private val registered_session = AtomicReference<RegisteredSession?>(null)

    suspend fun register(
        email: String,
        password: String,
        captcha_token: String? = null,
        display_name: String? = null,
    ): Result<RegistrationResult> = try {
        Result.success(
            withContext(Dispatchers.Default) {
                register_account(email, password, captcha_token, display_name)
            },
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SafeLog.w("registration failed: ${e.javaClass.simpleName}")
        Result.failure(e)
    }

    private suspend fun register_account(
        email: String,
        password: String,
        captcha_token: String?,
        display_name: String?,
    ): RegistrationResult {
        val trimmed = email.trim().lowercase(Locale.ROOT)
        val at_index = trimmed.indexOf('@')
        val username = if (at_index > 0) trimmed.substring(0, at_index) else trimmed
        val email_domain = if (at_index > 0) trimmed.substring(at_index + 1) else "astermail.org"
        if (email_domain != "astermail.org" && email_domain != "aster.cx") {
            throw RegistrationError.UnsupportedDomain
        }
        val canonical_email = "$username@$email_domain"

        val user_hash = hashing.user_hash(canonical_email)

        val salt_bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val password_bytes = password.toByteArray(Charsets.UTF_8)
        val password_hash_bytes = try {
            PasswordKdf.derive_aes_key(
                password_bytes,
                salt_bytes,
                REGISTRATION_KDF_ITERATIONS,
                256,
            )
        } finally {
            password_bytes.fill(0)
        }
        val password_hash_v2_bytes = LoginProof.derive_v2(password_hash_bytes)

        val recovery_key = ByteArray(32)
        val secrets = ArrayList<ByteArray>(3)
        try {
            val identity = generate_identity_keypair_struct().also { secrets.add(it.private_key) }
            val prekey = generate_identity_keypair_struct().also { secrets.add(it.private_key) }
            val signature = sign_with_identity(identity.private_key, prekey.public_key).also { secrets.add(it) }

            val pgp_keys = generate_signup_pgp_keys(username, canonical_email, password)
                ?: throw RegistrationError.KeyGenerationFailed

            val recovery_codes = generate_recovery_codes()
            SecureRandom().nextBytes(recovery_key)

            val vault_json = build_vault_json(
                identity_private_key_b64 = registration_b64(identity.private_key),
                signed_prekey_private_b64 = registration_b64(prekey.private_key),
                recovery_codes = recovery_codes,
                armored_private_key = pgp_keys.armored_private_key,
            )
            val vault_plaintext = vault_json.toByteArray(Charsets.UTF_8)
            val raw_password_bytes = password.toByteArray(Charsets.UTF_8)
            val vault_envelope = try {
                encrypt_vault_with_password(vault_plaintext, raw_password_bytes)
            } finally {
                raw_password_bytes.fill(0)
                vault_plaintext.fill(0)
            }
            val encrypted_vault_b64 = registration_b64(vault_envelope.encrypted_vault)
            val vault_nonce_b64 = registration_b64(vault_envelope.vault_nonce)

            val client_pgp_key = runCatching {
                val (encrypted_private_key, private_key_nonce) =
                    encrypt_pgp_private_key_for_server(pgp_keys.armored_private_key, password)
                ClientPgpKeyData(
                    fingerprint = pgp_keys.fingerprint.uppercase(Locale.ROOT),
                    key_id = pgp_keys.key_id.uppercase(Locale.ROOT),
                    public_key_armored = pgp_keys.armored_public_key,
                    encrypted_private_key = encrypted_private_key,
                    private_key_nonce = private_key_nonce,
                )
            }.getOrNull()

            val register_resp = client.register(
                RegisterRequest(
                    username = username,
                    display_name = display_name?.trim()?.takeIf { it.isNotEmpty() },
                    user_hash = user_hash,
                    password_hash = registration_b64(password_hash_bytes),
                    password_hash_v2 = registration_b64(password_hash_v2_bytes),
                    password_salt = registration_b64(salt_bytes),
                    argon2_params = Argon2Params(memory = 65536, iterations = 3, parallelism = 4),
                    identity_key = registration_b64(pgp_keys.armored_public_key.toByteArray(Charsets.UTF_8)),
                    signed_prekey = registration_b64(prekey.public_key),
                    signed_prekey_signature = registration_b64(signature),
                    encrypted_vault = encrypted_vault_b64,
                    vault_nonce = vault_nonce_b64,
                    email_domain = email_domain,
                    remember_me = true,
                    captcha_token = captcha_token,
                    pgp_key = client_pgp_key,
                ),
            )

            val access = register_resp.access_token?.takeIf { it.isNotEmpty() }
                ?: throw RegistrationError.SessionUnavailable

            val adopted = adopt_session(
                register_resp,
                password,
                encrypted_vault_b64,
                vault_nonce_b64,
                user_hash,
                PendingLoginEnrollment(password_hash_bytes, password_hash_v2_bytes),
            )
            registered_session.set(
                RegisteredSession(
                    email = register_resp.email,
                    access_token = access,
                    csrf_token = register_resp.csrf_token,
                    identity_key = pgp_keys.armored_private_key,
                    adopted = adopted,
                ),
            )

            val vault_for_backup = backup_vault_bytes(
                JSONObject(vault_json),
                password.toByteArray(Charsets.UTF_8),
            )
            val vault_backup = try {
                encrypt_vault_backup(vault_for_backup, recovery_key)
            } finally {
                vault_for_backup.fill(0)
            }
            val verifier_salt = generate_recovery_verifier_salt()
            val recovery_shares = recovery_codes.map { code ->
                generate_recovery_share(code, recovery_key, verifier_salt)
            }

            val backup_request = SaveRecoveryBackupRequest(
                recovery_shares = recovery_shares,
                encrypted_vault_backup = vault_backup.encrypted_data,
                vault_backup_nonce = vault_backup.nonce,
                recovery_key_salt = vault_backup.salt,
            )
            val recovery_backup_saved = upload_recovery_backup(backup_request)

            return RegistrationResult(
                recovery_codes = recovery_codes,
                recovery_backup_saved = recovery_backup_saved,
                recovery_email_required = register_resp.recovery_email_required,
                session_adopted = adopted,
            )
        } finally {
            secrets.forEach { it.fill(0) }
            password_hash_bytes.fill(0)
            password_hash_v2_bytes.fill(0)
            recovery_key.fill(0)
        }
    }

    private suspend fun adopt_session(
        response: RegisterResponse,
        password: String,
        encrypted_vault_b64: String,
        vault_nonce_b64: String,
        user_hash: String,
        enrollment: PendingLoginEnrollment,
    ): Boolean {
        val completed = repo.complete_registration(
            LoginResponse(
                user_id = response.user_id,
                username = response.username,
                email = response.email,
                csrf_token = response.csrf_token,
                access_token = response.access_token,
                refresh_token = response.refresh_token,
                encrypted_vault = encrypted_vault_b64,
                vault_nonce = vault_nonce_b64,
            ),
            password,
            user_hash,
            enrollment,
        )
        if (completed.isFailure) {
            SafeLog.w("registration session not adopted: ${completed.exceptionOrNull()?.javaClass?.simpleName}")
            return false
        }
        return is_active_account(response.email)
    }

    private fun is_active_account(email: String): Boolean {
        val state = repo.state.value
        return state is AccountState.signed_in && state.email_display.equals(email, ignoreCase = true)
    }

    private fun generate_signup_pgp_keys(
        username: String,
        canonical_email: String,
        password: String,
    ): PgpKeyPairResult? {
        repeat(signup_pgp_keygen_attempts) {
            val passphrase_chars = password.toCharArray()
            try {
                return PgpKeyGenerator.generate(username, canonical_email, passphrase_chars)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
            } finally {
                passphrase_chars.fill(' ')
            }
        }
        return null
    }

    private suspend fun send_recovery_backup(request: SaveRecoveryBackupRequest) {
        val session = registered_session.get() ?: throw RegistrationError.SessionUnavailable
        if (session.adopted && is_active_account(session.email)) {
            repo.with_session { access, csrf -> client.save_recovery_backup(access, csrf, request) }
        } else {
            client.save_recovery_backup(session.access_token, session.csrf_token, request)
        }
    }

    private suspend fun upload_recovery_backup(request: SaveRecoveryBackupRequest): Boolean {
        repeat(recovery_backup_attempts) { attempt ->
            val uploaded = runCatching { send_recovery_backup(request) }
            if (uploaded.isSuccess) {
                pending_recovery_backup.set(null)
                return true
            }
            val failure = uploaded.exceptionOrNull()
            if (failure is CancellationException) throw failure
            SafeLog.w("recovery backup upload failed: ${failure?.javaClass?.simpleName}")
            if (attempt < recovery_backup_attempts - 1) {
                delay(recovery_backup_retry_delay_ms * (attempt + 1))
            }
        }
        pending_recovery_backup.set(request)
        return false
    }

    suspend fun retry_recovery_backup(): Boolean {
        val pending = pending_recovery_backup.get() ?: return true
        return upload_recovery_backup(pending)
    }

    suspend fun save_recovery_email(email: String): Result<String> = try {
        val session = registered_session.get() ?: throw RegistrationError.SessionUnavailable
        val normalized = normalize_recovery_email(email)
        val request = withContext(Dispatchers.Default) {
            val encrypted = encrypt_recovery_email(normalized, session.identity_key)
            SaveRecoveryEmailRequest(
                encrypted_email = encrypted.ciphertext_b64,
                email_nonce = encrypted.nonce_b64,
                email_hash = hash_recovery_email(normalized),
                plaintext_email = normalized,
                password_hash = null,
                totp_code = null,
            )
        }
        if (session.adopted && is_active_account(session.email)) {
            repo.with_session { access, csrf -> client.save_recovery_email(access, csrf, request) }
        } else {
            client.save_recovery_email(session.access_token, session.csrf_token, request)
        }
        Result.success(normalized)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SafeLog.w("recovery email save failed: ${e.javaClass.simpleName}")
        Result.failure(e)
    }

    fun clear() {
        pending_recovery_backup.set(null)
        registered_session.set(null)
    }

    private companion object {
        const val signup_pgp_keygen_attempts = 3
        const val recovery_backup_attempts = 3
        const val recovery_backup_retry_delay_ms = 1_200L
    }
}
