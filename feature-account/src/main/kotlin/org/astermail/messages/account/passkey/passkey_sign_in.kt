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

package org.astermail.messages.account.passkey

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.exceptions.domerrors.NotAllowedError
import androidx.credentials.exceptions.domerrors.SecurityError
import androidx.credentials.exceptions.publickeycredential.GetPublicKeyCredentialDomException
import org.astermail.messages.account.api.AccountApiError
import org.astermail.messages.account.api.WebAuthnAssertionData
import org.astermail.messages.account.api.WebAuthnAssertionOptions
import org.astermail.messages.account.api.WebAuthnAssertionVerifyRequest
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class PasskeyCancelledException : Exception("passkey cancelled")

class PasskeyUnavailableException(cause: Throwable? = null) : Exception("passkey unavailable", cause)

class PasskeyFailedException(cause: Throwable? = null) : Exception("passkey failed", cause)

const val passkey_challenge_expired_message = "Challenge expired"

fun is_passkey_challenge_expired(cause: Throwable): Boolean =
    cause is AccountApiError.Validation && cause.detail.equals(passkey_challenge_expired_message, ignoreCase = true)

fun assertion_request_json(options: WebAuthnAssertionOptions): String {
    val allow = JSONArray()
    options.allowCredentials.forEach { credential ->
        allow.put(JSONObject().put("type", credential.type).put("id", credential.id))
    }
    return JSONObject()
        .put("challenge", options.challenge)
        .put("timeout", options.timeout)
        .put("rpId", options.rpId)
        .put("allowCredentials", allow)
        .put("userVerification", options.userVerification)
        .toString()
}

fun assertion_verify_request(
    response_json: String,
    options: WebAuthnAssertionOptions,
    pending_login_token: String,
    trust_device: Boolean,
    device_label: String?,
): WebAuthnAssertionVerifyRequest {
    val parsed = try {
        JSONObject(response_json)
    } catch (e: JSONException) {
        throw PasskeyFailedException(e)
    }
    val inner = parsed.optJSONObject("response") ?: throw PasskeyFailedException()
    val raw_id = parsed.optString("rawId").ifBlank { parsed.optString("id") }
    val credential_id = parsed.optString("id").ifBlank { raw_id }
    val authenticator_data = inner.optString("authenticatorData")
    val client_data_json = inner.optString("clientDataJSON")
    val signature = inner.optString("signature")
    if (raw_id.isBlank() || authenticator_data.isBlank() || client_data_json.isBlank() || signature.isBlank()) {
        throw PasskeyFailedException()
    }
    return WebAuthnAssertionVerifyRequest(
        id = credential_id,
        raw_id = raw_id,
        response = WebAuthnAssertionData(
            authenticator_data = authenticator_data,
            client_data_json = client_data_json,
            signature = signature,
        ),
        challenge_token = options.challenge_token,
        pending_login_token = pending_login_token,
        trust_device = trust_device,
        device_label = device_label,
        remember_me = true,
    )
}

fun map_get_credential_failure(failure: Throwable): Exception = when (failure) {
    is GetCredentialCancellationException -> PasskeyCancelledException()
    is NoCredentialException -> PasskeyUnavailableException(failure)
    is GetCredentialProviderConfigurationException -> PasskeyUnavailableException(failure)
    is GetCredentialUnsupportedException -> PasskeyUnavailableException(failure)
    is GetPublicKeyCredentialDomException -> when (failure.domError) {
        is NotAllowedError -> PasskeyCancelledException()
        is SecurityError -> PasskeyUnavailableException(failure)
        else -> PasskeyFailedException(failure)
    }
    is NoClassDefFoundError -> PasskeyUnavailableException(failure)
    else -> PasskeyFailedException(failure)
}

tailrec fun Context.passkey_host_activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.passkey_host_activity()
    else -> null
}

suspend fun request_passkey_assertion(context: Context, options: WebAuthnAssertionOptions): String {
    val host = context.passkey_host_activity() ?: context
    val request = GetCredentialRequest(listOf(GetPublicKeyCredentialOption(assertion_request_json(options))))
    val credential = try {
        CredentialManager.create(host).getCredential(host, request).credential
    } catch (failure: GetCredentialException) {
        throw map_get_credential_failure(failure)
    } catch (failure: NoClassDefFoundError) {
        throw map_get_credential_failure(failure)
    }
    val public_key = credential as? PublicKeyCredential ?: throw PasskeyFailedException()
    return public_key.authenticationResponseJson
}
