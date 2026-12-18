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

const val GUARD_DEVICE_TYPE_MOBILE = "mobile"
const val GUARD_ENVELOPE_VERSION = 2

@Serializable
data class GuardChallenge(
    val request_id: String,
    val guard_token: String,
    val expires_at: String = "",
    val user_id: String? = null,
    val methods: List<String> = emptyList(),
)

@Serializable
data class GuardDeviceKeys(
    val ed25519_pk: String,
    val mlkem_pk: String,
    val x25519_pk: String,
    val action_pk: String,
    val device_type: String = GUARD_DEVICE_TYPE_MOBILE,
    val name: String,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class GuardSignInBegin(
    val device: GuardDeviceKeys,
    @EncodeDefault val envelope_versions: List<Int> = listOf(GUARD_ENVELOPE_VERSION),
    val number_hash: String,
)

@Serializable
data class GuardSignInBeginResponse(
    val status: String,
    val expires_at: String = "",
)

@Serializable
data class GuardSignInStatus(
    val status: String,
    val expires_at: String = "",
    val apply_after: String? = null,
)

@Serializable
data class GuardSignInGuard(
    val device_id: String,
    val code_secret_sealed: String,
    val approval_envelope: String? = null,
)

data class GuardSignInComplete(
    val login: LoginResponse,
    val guard: GuardSignInGuard?,
    val trusted_device_token: String? = null,
)

@Serializable
data class GuardRescueStarted(
    val rescue_id: String,
    val apply_after: String = "",
)

@Serializable
data class GuardRescueStatus(
    val status: String,
    val apply_after: String = "",
)

@Serializable
internal data class GuardCodeBody(val code: String)

@Serializable
internal data class GuardRescueBody(val rescue_code: String)

interface GuardSignInApi {
    suspend fun sign_in_begin(token: String, request: GuardSignInBegin): GuardSignInBeginResponse
    suspend fun sign_in_status(token: String): GuardSignInStatus
    suspend fun sign_in_code(token: String, code: String): GuardSignInStatus
    suspend fun sign_in_complete(token: String): GuardSignInComplete
    suspend fun sign_in_rescue(token: String, rescue_code: String): GuardRescueStarted
    suspend fun rescue_status(rescue_id: String): GuardRescueStatus
}
