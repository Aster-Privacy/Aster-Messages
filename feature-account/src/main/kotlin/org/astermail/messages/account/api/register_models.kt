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

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable

@Serializable
data class Argon2Params(
    val memory: Int,
    val iterations: Int,
    val parallelism: Int,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ClientPgpKeyData(
    val fingerprint: String,
    val key_id: String,
    val public_key_armored: String,
    val encrypted_private_key: String,
    val private_key_nonce: String,
    @EncodeDefault val algorithm: String = "ecc_curve25519",
    @EncodeDefault val key_size: Int = 256,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RegisterRequest(
    val username: String,
    val user_hash: String,
    val password_hash: String,
    val password_hash_v2: String? = null,
    val password_salt: String,
    val argon2_params: Argon2Params,
    val identity_key: String,
    val signed_prekey: String,
    val signed_prekey_signature: String,
    val encrypted_vault: String,
    val vault_nonce: String,
    val display_name: String? = null,
    val profile_color: String? = null,
    val email_domain: String? = null,
    val remember_me: Boolean? = null,
    val captcha_token: String? = null,
    val referral_code: String? = null,
    val pgp_key: ClientPgpKeyData? = null,
    @EncodeDefault val client_platform: String = "android",
)

@Serializable
data class RegisterResponse(
    val user_id: String,
    val username: String,
    val email: String,
    val csrf_token: String,
    val access_token: String? = null,
    val refresh_token: String? = null,
    val recovery_email_required: Boolean = false,
)

@Serializable
data class RecoveryShareData(
    val code_hash: String,
    val code_salt: String,
    val encrypted_recovery_key: String,
    val recovery_key_nonce: String,
    val verifier_salt: String,
    val code_verifier: String,
)

@Serializable
data class SaveRecoveryBackupRequest(
    val recovery_shares: List<RecoveryShareData>,
    val encrypted_vault_backup: String,
    val vault_backup_nonce: String,
    val recovery_key_salt: String,
    val step_up_token: String? = null,
    val password_hash: String? = null,
    val totp_code: String? = null,
    val encrypted_vault: String? = null,
    val vault_nonce: String? = null,
    val vault_format: Int? = null,
)

@Serializable
data class SaveRecoveryBackupResponse(
    val success: Boolean = false,
)

@Serializable
data class SaveRecoveryEmailRequest(
    val encrypted_email: String,
    val email_nonce: String,
    val email_hash: String,
    val plaintext_email: String,
    val password_hash: String? = null,
    val totp_code: String? = null,
)
