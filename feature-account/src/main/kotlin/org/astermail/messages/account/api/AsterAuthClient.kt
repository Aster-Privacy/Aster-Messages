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

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.astermail.messages.sms.util.SafeLog
import java.io.IOException
import org.astermail.messages.account.passkey.json_depth_within
import org.astermail.messages.account.passkey.reply_max_depth

@Serializable
data class SaltRequest(val user_hash: String)

@Serializable
data class SaltResponse(
    val salt: String,
    val kdf_version: JsonElement? = null,
)

@Serializable
data class EnrollPasswordV2Request(
    val password_hash: String,
    val password_hash_v2: String,
)

@Serializable
data class EnrollPasswordV2Response(
    val kdf_version: JsonElement? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class LoginRequest(
    val user_hash: String,
    val password_hash: String,
    val remember_me: Boolean? = null,
    val captcha_token: String? = null,
    @EncodeDefault val client_platform: String = "android",
)

@Serializable
data class LoginResponse(
    val user_id: String,
    val username: String,
    val email: String,
    val csrf_token: String,
    val access_token: String? = null,
    val refresh_token: String? = null,
    val is_suspended: Boolean? = null,
    val encrypted_vault: String? = null,
    val vault_nonce: String? = null,
    val vault_kdf_iterations: Int? = null,
)

@Serializable
data class TotpChallengeResponse(
    val totp_required: Boolean = false,
    val pending_login_token: String,
    val available_methods: List<String> = emptyList(),
    val backup_code_available: Boolean? = null,
)

@Serializable
data class WebAuthnAssertionInitiateRequest(val pending_login_token: String)

@Serializable
data class WebAuthnAllowedCredential(
    val type: String = "public-key",
    val id: String,
)

@Serializable
data class WebAuthnAssertionOptions(
    val challenge: String,
    val challenge_token: String,
    val rpId: String,
    val allowCredentials: List<WebAuthnAllowedCredential> = emptyList(),
    val timeout: Long = 60000,
    val userVerification: String = "required",
)

@Serializable
data class WebAuthnAssertionData(
    val authenticator_data: String,
    val client_data_json: String,
    val signature: String,
)

@Serializable
data class WebAuthnAssertionVerifyRequest(
    val id: String,
    val raw_id: String,
    val response: WebAuthnAssertionData,
    val type: String = "public-key",
    val challenge_token: String,
    val pending_login_token: String,
    val trust_device: Boolean = false,
    val device_label: String? = null,
    val remember_me: Boolean = false,
)

@Serializable
data class EncryptedPreferencesPayload(
    val encrypted_preferences: String? = null,
    val preferences_nonce: String? = null,
)

@Serializable
data class UserProfile(
    val user_id: String = "",
    val username: String = "",
    val email: String = "",
    val display_name: String? = null,
    val profile_color: String? = null,
    val profile_picture: String? = null,
)

@Serializable
data class SubscriptionPlan(
    val name: String? = null,
    val code: String? = null,
    val price_cents: Int = 0,
)

@Serializable
data class SubscriptionInfo(
    val plan_name: String? = null,
    val status: String? = null,
    val amount: Int = 0,
    val plan: SubscriptionPlan? = null,
) {
    val plan_code: String? get() = (plan?.code ?: plan?.name ?: plan_name)?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

    val is_paid: Boolean
        get() {
            val price = if (amount > 0) amount else plan?.price_cents ?: 0
            return price > 0 && status?.trim()?.lowercase() !in inactive_subscription_statuses
        }
}

private val inactive_subscription_statuses = setOf("canceled", "cancelled", "incomplete_expired", "unpaid")

@Serializable
data class TotpLoginVerifyRequest(
    val code: String,
    val pending_login_token: String,
    val trust_device: Boolean = false,
    val remember_me: Boolean = false,
    val device_label: String? = null,
)

@Serializable
data class RefreshResponse(
    val csrf_token: String,
    val access_token: String,
    val refresh_token: String? = null,
)

@Serializable
data class NativeRefreshRequest(
    val refresh_token: String? = null,
    val expected_user_id: String? = null,
)

@Serializable
data class UserPreferencesPayload(
    val theme: String = "system",
    val color_theme: String = "default",
    val theme_sync_enabled_android: Boolean = true,
    val theme_android: String = "",
    val color_theme_android: String = "",
    val high_contrast: Boolean = false,
)

sealed interface LoginResult {
    data class Success(val response: LoginResponse, val trusted_device_token: String? = null) : LoginResult

    data class TotpRequired(val challenge: TotpChallengeResponse) : LoginResult
}

sealed class AccountApiError(message: String) : Exception(message) {
    object Network : AccountApiError("network error")

    object Unauthorized : AccountApiError("unauthorized")

    object InvalidCredentials : AccountApiError("invalid credentials")

    object Suspended : AccountApiError("account suspended")

    object Blocked : AccountApiError("request blocked")

    object CaptchaRequired : AccountApiError("captcha required")

    data class RateLimited(val resets_at: String?) : AccountApiError("rate limited")

    data class Validation(val detail: String) : AccountApiError(detail)

    data class Server(val code: Int) : AccountApiError("server error $code")

    object AccountLocked : AccountApiError("account locked")

    object PendingVerification : AccountApiError("email verification pending")

    object PlanLimit : AccountApiError("plan limit reached")

    object AlreadySignedIn : AccountApiError("already signed in on this device")

    object NetworkNotAllowed : AccountApiError("network not allowed")

    object UpgradeRequired : AccountApiError("client upgrade required")

    object SignInApprovalRequired : AccountApiError("sign-in approval required")

    class GuardRequired(val challenge: GuardChallenge) : AccountApiError("sign-in approval required")

    data class GuardRetry(val code: String, val retry_after_secs: Long) : AccountApiError("sign-in approval busy")

    object GuardRequestGone : AccountApiError("sign-in approval request gone")

    object GuardWrongCode : AccountApiError("sign-in approval code rejected")

    object GuardRescueInvalid : AccountApiError("rescue code rejected")

    data class GuardDevicePending(val activates_at: String) : AccountApiError("device pending")

    object GuardDisabled : AccountApiError("sign-in approval unavailable")

    object InvalidTwoFactorCode : AccountApiError("invalid two-factor code")

    object InvalidBackupCode : AccountApiError("invalid backup code")


    object TwoFactorCodeReused : AccountApiError("two-factor code reused")

    object PendingLoginExpired : AccountApiError("pending sign-in expired")

    data class Unreadable(val code: Int) : AccountApiError("unreadable response $code")

    data class Unknown(val code: Int, val server_code: String?) : AccountApiError("unexpected status $code")
}

class TotpRequiredException : Exception("totp required")

class AsterAuthClient(
    private val http: OkHttpClient = AsterHttp.build_client(),
    private val base_url: String = AsterHttp.base_url,
    private val device_id: () -> String? = { null },
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : GuardSignInApi {
    private val json = AsterHttp.json
    private val json_media = "application/json; charset=utf-8".toMediaType()

    suspend fun get_user_salt(user_hash: String): SaltResponse {
        val body = json.encodeToString(SaltRequest.serializer(), SaltRequest(user_hash))
        return execute(post("$auth_base/salt", body, csrf = null, access = null)) { decode(SaltResponse.serializer(), it) }
    }

    suspend fun login(request: LoginRequest, trusted_device_token: String? = null): LoginResult {
        val body = json.encodeToString(LoginRequest.serializer(), request)
        val cookie = trusted_device_token?.takeIf { it.isNotEmpty() && is_safe_cookie_value(it) }?.let { "$trusted_device_cookie=$it" }
        return execute(post("$auth_base/login", body, csrf = null, access = null, cookie = cookie, guard_capable = true)) { response ->
            val text = body_text(response)
            val parsed = parse_object(text)
            if (parsed != null && parsed.containsKey("totp_required")) {
                LoginResult.TotpRequired(json.decodeFromString(TotpChallengeResponse.serializer(), text))
            } else {
                val login = json.decodeFromString(LoginResponse.serializer(), text)
                val set_cookies = response.headers("Set-Cookie")
                val refresh = login.refresh_token ?: parse_cookie_value(set_cookies, "aster_refresh=")
                require_safe_session(login.csrf_token, login.access_token, refresh)
                val renewed = if (cookie != null) parse_cookie_value(set_cookies, "$trusted_device_cookie=") else null
                LoginResult.Success(login.copy(refresh_token = refresh), renewed)
            }
        }
    }

    suspend fun verify_totp_login(request: TotpLoginVerifyRequest, backup_code: Boolean = false): LoginResult.Success {
        val body = json.encodeToString(TotpLoginVerifyRequest.serializer(), request)
        val path = if (backup_code) "$auth_base/totp/backup-code" else "$auth_base/totp/verify"
        return execute(post(path, body, csrf = null, access = null, guard_capable = true)) { second_factor_success(it) }
    }

    suspend fun begin_webauthn(pending_login_token: String): WebAuthnAssertionOptions {
        val body = json.encodeToString(
            WebAuthnAssertionInitiateRequest.serializer(),
            WebAuthnAssertionInitiateRequest(pending_login_token),
        )
        val request = post("$auth_base/hardware-keys/assert/initiate", body, csrf = null, access = null, origin = webauthn_origin)
        return execute(request) { decode(WebAuthnAssertionOptions.serializer(), it) }
    }

    suspend fun verify_webauthn(request: WebAuthnAssertionVerifyRequest): LoginResult.Success {
        val body = json.encodeToString(WebAuthnAssertionVerifyRequest.serializer(), request)
        val call = post(
            "$auth_base/hardware-keys/assert/verify",
            body,
            csrf = null,
            access = null,
            origin = webauthn_origin,
            guard_capable = true,
        )
        return execute(call) { second_factor_success(it) }
    }

    override suspend fun sign_in_begin(token: String, request: GuardSignInBegin): GuardSignInBeginResponse {
        val body = json.encodeToString(GuardSignInBegin.serializer(), request)
        return execute(guard_post("/sign-in/begin", token, body)) { decode(GuardSignInBeginResponse.serializer(), it) }
    }

    override suspend fun sign_in_status(token: String): GuardSignInStatus =
        execute(base_request("$guard_base/sign-in/status", null).header(guard_token_header, token).get().build()) {
            decode(GuardSignInStatus.serializer(), it)
        }

    override suspend fun sign_in_code(token: String, code: String): GuardSignInStatus {
        val body = json.encodeToString(GuardCodeBody.serializer(), GuardCodeBody(code))
        return execute(guard_post("/sign-in/code", token, body)) { decode(GuardSignInStatus.serializer(), it) }
    }

    override suspend fun sign_in_complete(token: String): GuardSignInComplete =
        execute(guard_post("/sign-in/complete", token, "{}")) { response ->
            val text = body_text(response)
            val login = json.decodeFromString(LoginResponse.serializer(), text)
            val set_cookies = response.headers("Set-Cookie")
            val refresh = login.refresh_token ?: parse_cookie_value(set_cookies, "aster_refresh=")
            require_safe_session(login.csrf_token, login.access_token, refresh)
            val trusted = parse_cookie_value(set_cookies, "$trusted_device_cookie=")
            val guard = (parse_object(text)?.get("guard") as? JsonObject)?.let {
                runCatching { json.decodeFromJsonElement(GuardSignInGuard.serializer(), it) }.getOrNull()
            }
            GuardSignInComplete(login.copy(refresh_token = refresh), guard, trusted)
        }

    override suspend fun sign_in_rescue(token: String, rescue_code: String): GuardRescueStarted {
        val body = json.encodeToString(GuardRescueBody.serializer(), GuardRescueBody(rescue_code))
        return execute(guard_post("/sign-in/rescue", token, body)) { decode(GuardRescueStarted.serializer(), it) }
    }

    override suspend fun rescue_status(rescue_id: String): GuardRescueStatus {
        val url = "$base_url$guard_base/sign-in/rescue/status".toHttpUrl().newBuilder()
            .addQueryParameter("id", rescue_id)
            .build()
        val request = base_request("$guard_base/sign-in/rescue/status", null).url(url).get().build()
        return execute(request) { decode(GuardRescueStatus.serializer(), it) }
    }

    private fun guard_post(path: String, token: String, body: String): Request =
        base_request("$guard_base$path", null)
            .header(guard_token_header, token)
            .post(body.toRequestBody(json_media))
            .build()

    private fun second_factor_success(response: Response): LoginResult.Success {
        val text = body_text(response)
        val login = json.decodeFromString(LoginResponse.serializer(), text)
        val set_cookies = response.headers("Set-Cookie")
        val refresh = login.refresh_token ?: parse_cookie_value(set_cookies, "aster_refresh=")
        require_safe_session(login.csrf_token, login.access_token, refresh)
        val trusted = parse_cookie_value(set_cookies, "$trusted_device_cookie=")
        return LoginResult.Success(login.copy(refresh_token = refresh), trusted)
    }

    suspend fun refresh(refresh_token: String?, csrf: String?, expected_user_id: String? = null): RefreshResponse {
        val body = json.encodeToString(
            NativeRefreshRequest.serializer(),
            NativeRefreshRequest(refresh_token, expected_user_id?.takeIf { it.isNotBlank() }),
        )
        return execute(post("$auth_base/refresh", body, csrf = csrf, access = null)) { response ->
            val text = body_text(response)
            val parsed = json.decodeFromString(RefreshResponse.serializer(), text)
            val rotated = parsed.refresh_token ?: parse_cookie_value(response.headers("Set-Cookie"), "aster_refresh=")
            require_safe_session(parsed.csrf_token, parsed.access_token, rotated)
            parsed.copy(refresh_token = rotated)
        }
    }

    suspend fun logout(access: String, csrf: String?) {
        execute(post("$auth_base/logout", "{}", csrf = csrf, access = access)) { }
    }

    suspend fun get_encrypted_preferences(access: String): EncryptedPreferencesPayload =
        execute(get(preferences_path, access)) { decode(EncryptedPreferencesPayload.serializer(), it) }

    suspend fun put_encrypted_preferences(access: String, csrf: String?, payload: EncryptedPreferencesPayload) {
        val body = json.encodeToString(EncryptedPreferencesPayload.serializer(), payload)
        execute(send("PUT", preferences_path, body, csrf = csrf, access = access)) { }
    }

    suspend fun get_profile(access: String): UserProfile =
        execute(get("$auth_base/me", access)) { decode(UserProfile.serializer(), it) }

    suspend fun enroll_password_v2(
        access: String,
        csrf: String?,
        request: EnrollPasswordV2Request,
    ): EnrollPasswordV2Response {
        val body = json.encodeToString(EnrollPasswordV2Request.serializer(), request)
        return execute(post("$auth_base/me/password-v2", body, csrf = csrf, access = access)) {
            decode(EnrollPasswordV2Response.serializer(), it)
        }
    }

    suspend fun get_subscription(access: String): SubscriptionInfo =
        execute(get(subscription_path, access)) { decode(SubscriptionInfo.serializer(), it) }

    suspend fun register(request: RegisterRequest): RegisterResponse {
        val body = json.encodeToString(RegisterRequest.serializer(), request)
        return execute(post("$auth_base/register", body, csrf = null, access = null)) { response ->
            val text = body_text(response)
            val parsed = json.decodeFromString(RegisterResponse.serializer(), text)
            val refresh = parsed.refresh_token ?: parse_cookie_value(response.headers("Set-Cookie"), "aster_refresh=")
            require_safe_session(parsed.csrf_token, parsed.access_token, refresh)
            parsed.copy(refresh_token = refresh)
        }
    }

    suspend fun save_recovery_backup(
        access: String,
        csrf: String?,
        request: SaveRecoveryBackupRequest,
    ): SaveRecoveryBackupResponse {
        val body = json.encodeToString(SaveRecoveryBackupRequest.serializer(), request)
        return execute(post("$recovery_base/backup", body, csrf = csrf, access = access)) {
            decode(SaveRecoveryBackupResponse.serializer(), it)
        }
    }

    suspend fun save_recovery_email(access: String, csrf: String?, request: SaveRecoveryEmailRequest) {
        val body = json.encodeToString(SaveRecoveryEmailRequest.serializer(), request)
        execute(send("PUT", "$recovery_base/email", body, csrf = csrf, access = access)) { }
    }

    private fun base_request(path: String, access: String?): Request.Builder {
        val builder = Request.Builder()
            .url("$base_url$path")
            .header("User-Agent", AsterHttp.user_agent())
            .header("Referer", "$base_url/")
            .header("Accept", "application/json")
            .header(vault_level_header, vault_level_supported)
        device_id()?.takeIf { is_valid_device_id(it) }?.let { builder.header(device_id_header, it) }
        if (!access.isNullOrEmpty()) {
            if (!is_safe_token(access)) throw AccountApiError.Unauthorized
            builder.header("Authorization", "Bearer $access")
        }
        return builder
    }

    private fun get(path: String, access: String?): Request = base_request(path, access).get().build()

    private fun post(
        path: String,
        body: String,
        csrf: String?,
        access: String?,
        cookie: String? = null,
        origin: String? = null,
        guard_capable: Boolean = false,
    ): Request = send("POST", path, body, csrf, access, cookie, origin, guard_capable)

    private fun send(
        method: String,
        path: String,
        body: String,
        csrf: String?,
        access: String?,
        cookie: String? = null,
        origin: String? = null,
        guard_capable: Boolean = false,
    ): Request {
        val builder = base_request(path, access).method(method, body.toRequestBody(json_media))
        if (origin != null) builder.header("Origin", origin)
        if (guard_capable) builder.header(guard_capability_header, guard_capability_value)
        val cookies = mutableListOf<String>()
        if (!csrf.isNullOrEmpty() && is_safe_cookie_value(csrf)) {
            builder.header("X-CSRF-Token", csrf)
            cookies.add("csrf_token=$csrf")
        }
        if (!cookie.isNullOrEmpty()) cookies.add(cookie)
        if (cookies.isNotEmpty()) builder.header("Cookie", cookies.joinToString("; "))
        return builder.build()
    }

    private suspend fun <T> execute(request: Request, read: (Response) -> T): T = withContext(io) {
        val endpoint = request.url.encodedPath
        val response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            SafeLog.w("auth request $endpoint failed: ${e.javaClass.simpleName}")
            throw AccountApiError.Network
        }
        response.use { open ->
            if (open.code !in 200..299) {
                val text = try {
                    body_text(open)
                } catch (e: IOException) {
                    ""
                } catch (e: IllegalStateException) {
                    ""
                }
                SafeLog.w("auth request $endpoint returned status=${open.code} code=${server_code_of(text) ?: "none"}")
                throw map_status(open.code, text)
            }
            try {
                read(open)
            } catch (e: SerializationException) {
                SafeLog.w("auth response $endpoint unreadable: ${e.javaClass.simpleName}")
                throw AccountApiError.Unreadable(open.code)
            } catch (e: IllegalArgumentException) {
                SafeLog.w("auth response $endpoint unreadable: ${e.javaClass.simpleName}")
                throw AccountApiError.Unreadable(open.code)
            } catch (e: IllegalStateException) {
                SafeLog.w("auth response $endpoint unreadable: ${e.javaClass.simpleName}")
                throw AccountApiError.Unreadable(open.code)
            } catch (e: IOException) {
                SafeLog.w("auth response $endpoint interrupted: ${e.javaClass.simpleName}")
                throw AccountApiError.Network
            }
        }
    }

    private fun <T> decode(serializer: kotlinx.serialization.KSerializer<T>, response: Response): T =
        json.decodeFromString(serializer, body_text(response))

    private fun body_text(response: Response): String {
        val source = response.body?.source() ?: return ""
        check(!source.request(max_body_bytes + 1)) { "response body too large" }
        return source.buffer.readUtf8()
    }

    private fun parse_object(text: String): JsonObject? {
        if (text.isBlank() || !json_depth_within(text, reply_max_depth)) return null
        return try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (e: SerializationException) {
            null
        }
    }

    private fun string_field(parsed: JsonObject?, key: String): String? =
        (parsed?.get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun server_code_of(body: String): String? =
        string_field(parse_object(body), "code")?.takeIf { code -> code.length <= 64 && code.all { it.isLetterOrDigit() || it == '_' } }

    fun map_status(code: Int, body: String): AccountApiError {
        val parsed = parse_object(body)
        val server_code = string_field(parsed, "code")
        val detail = string_field(parsed, "error").orEmpty()
        when (server_code) {
            account_suspended_code -> return AccountApiError.Suspended
            invalid_credentials_code -> return AccountApiError.InvalidCredentials
            "ACCOUNT_LOCKED" -> return AccountApiError.AccountLocked
            "PENDING_EMAIL_VERIFICATION", "VERIFICATION_REQUIRED" -> return AccountApiError.PendingVerification
            "PLAN_LIMIT_EXCEEDED" -> return AccountApiError.PlanLimit
            "ALREADY_SIGNED_IN_ON_DEVICE" -> return AccountApiError.AlreadySignedIn
            "IP_NOT_ALLOWED" -> return AccountApiError.NetworkNotAllowed
            "CLIENT_UPGRADE_REQUIRED" -> return if (is_guard_upgrade(code, detail)) AccountApiError.SignInApprovalRequired else AccountApiError.UpgradeRequired
            "GUARD_REQUIRED" -> return guard_challenge_of(parsed)?.let { AccountApiError.GuardRequired(it) }
                ?: AccountApiError.SignInApprovalRequired
            "GUARD_PAUSED", "GUARD_TOO_MANY_REQUESTS" ->
                return AccountApiError.GuardRetry(server_code, detail_long(parsed, "retry_after_secs") ?: default_retry_secs)
            "GUARD_REQUEST_GONE" -> return AccountApiError.GuardRequestGone
            "GUARD_WRONG_NUMBER", "GUARD_CODE_INVALID" -> return AccountApiError.GuardWrongCode
            "GUARD_RESCUE_CODE_INVALID" -> return AccountApiError.GuardRescueInvalid
            "GUARD_DEVICE_PENDING" -> return AccountApiError.GuardDevicePending(detail_string(parsed, "activates_at").orEmpty())
            "GUARD_DISABLED" -> return AccountApiError.GuardDisabled
            "INVALID_TWO_FACTOR_CODE", "INVALID_OR_EXPIRED_CODE" -> return AccountApiError.InvalidTwoFactorCode
            "INVALID_BACKUP_CODE" -> return AccountApiError.InvalidBackupCode
            "TOTP_CODE_REPLAYED" -> return AccountApiError.TwoFactorCodeReused
            "PENDING_LOGIN_EXPIRED" -> return AccountApiError.PendingLoginExpired
            "CAPTCHA_FAILED", "CAPTCHA_REQUIRED" -> return AccountApiError.CaptchaRequired
            "STEP_UP_REQUIRED", "FORBIDDEN" -> return AccountApiError.Blocked
            "RATE_LIMIT_EXCEEDED" -> return AccountApiError.RateLimited(string_field(parsed, "resets_at"))
        }
        if (code == 403 && parsed == null) return AccountApiError.Blocked
        return when (code) {
            400, 422 -> AccountApiError.Validation(detail.ifBlank { "invalid request" })
            401 -> AccountApiError.Unauthorized
            403 -> if (detail.contains("suspend", ignoreCase = true)) AccountApiError.Suspended else AccountApiError.Blocked
            429 -> AccountApiError.RateLimited(string_field(parsed, "resets_at"))
            in 500..599 -> AccountApiError.Server(code)
            else -> AccountApiError.Unknown(code, server_code)
        }
    }

    private fun details_of(parsed: JsonObject?): JsonObject? = parsed?.get("details") as? JsonObject

    private fun detail_string(parsed: JsonObject?, key: String): String? =
        string_field(details_of(parsed), key) ?: string_field(parsed, key)

    private fun detail_long(parsed: JsonObject?, key: String): Long? {
        val value = (details_of(parsed)?.get(key) ?: parsed?.get(key)) as? JsonPrimitive ?: return null
        return value.longOrNull ?: value.content.toLongOrNull()
    }

    private fun guard_challenge_of(parsed: JsonObject?): GuardChallenge? {
        val details = details_of(parsed) ?: return null
        val request_id = string_field(details, "request_id")?.takeIf { it.isNotBlank() } ?: return null
        val token = string_field(details, "guard_token")?.takeIf { it.isNotBlank() } ?: return null
        val methods = (details["methods"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
            .orEmpty()
        return GuardChallenge(
            request_id = request_id,
            guard_token = token,
            expires_at = string_field(details, "expires_at").orEmpty(),
            user_id = string_field(details, "user_id"),
            methods = methods,
        )
    }

    private fun is_guard_upgrade(code: Int, detail: String): Boolean =
        code == upgrade_required_status && detail.contains(guard_product_name, ignoreCase = true)

    private fun is_safe_token(value: String): Boolean =
        value.length <= max_token_chars && value.all { it.code in 0x21..0x7e }

    private fun require_safe_session(csrf: String, access: String?, refresh: String?) {
        require(csrf.isEmpty() || is_safe_cookie_value(csrf)) { "unusable csrf token" }
        require(access == null || is_safe_token(access)) { "unusable access token" }
        require(refresh == null || is_safe_token(refresh)) { "unusable refresh token" }
    }

    private fun is_safe_cookie_value(value: String): Boolean =
        value.all { it.code in 0x21..0x7e && it != ';' && it != ',' }

    private companion object {
        const val auth_base = "/api/core/v1/auth"
        const val recovery_base = "/api/core/v1/recovery"
        const val preferences_path = "/api/settings/v1/preferences"
        const val subscription_path = "/api/payments/v1/subscription"
        const val invalid_credentials_code = "INVALID_CREDENTIALS"
        const val account_suspended_code = "ACCOUNT_SUSPENDED"
        const val trusted_device_cookie = "aster_td"
        const val webauthn_origin = "https://app.astermail.org"
        const val upgrade_required_status = 426
        const val guard_product_name = "Aster Guard"
        const val guard_base = "/api/core/v1/guard"
        const val guard_token_header = "x-aster-guard-token"
        const val guard_capability_header = "x-aster-guard"
        const val guard_capability_value = "1"
        const val default_retry_secs = 5L
        const val max_body_bytes = 4L * 1024L * 1024L
        const val max_token_chars = 8192
    }
}

fun parse_cookie_value(set_cookies: List<String>, needle: String): String? {
    if (set_cookies.isEmpty()) return null
    for (raw in set_cookies) {
        var idx = raw.indexOf(needle)
        while (idx >= 0) {
            val before = if (idx == 0) ' ' else raw[idx - 1]
            if (before == ' ' || before == ',' || before == ';') {
                val start = idx + needle.length
                var end = start
                while (end < raw.length && raw[end] != ';' && raw[end] != ',' && !raw[end].isWhitespace()) {
                    end++
                }
                val value = raw.substring(start, end).trim()
                if (value.isNotEmpty()) return value
            }
            idx = raw.indexOf(needle, idx + 1)
        }
    }
    return null
}
