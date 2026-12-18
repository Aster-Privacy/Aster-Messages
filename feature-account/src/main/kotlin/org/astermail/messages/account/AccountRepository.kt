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

package org.astermail.messages.account

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import org.astermail.android.crypto.NativeCryptoUnavailable
import org.astermail.messages.account.api.AccountApiError
import org.astermail.messages.account.api.AsterAuthClient
import org.astermail.messages.account.api.AsterHttp
import org.astermail.messages.account.api.DeviceIdStore
import org.astermail.messages.account.api.EnrollPasswordV2Request
import org.astermail.messages.account.api.GuardSignInApi
import org.astermail.messages.account.api.GuardSignInComplete
import org.astermail.messages.account.api.LoginPinSource
import org.astermail.messages.account.api.LoginProof
import org.astermail.messages.account.api.LoginHashing
import org.astermail.messages.account.api.LoginRequest
import org.astermail.messages.account.api.LoginResponse
import org.astermail.messages.account.api.LoginResult
import org.astermail.messages.account.api.TotpChallengeResponse
import org.astermail.messages.account.api.TotpLoginVerifyRequest
import org.astermail.messages.account.api.TotpRequiredException
import org.astermail.messages.account.api.UserPreferencesPayload
import org.astermail.messages.account.api.UserProfile
import org.astermail.messages.account.api.WebAuthnAssertionOptions
import org.astermail.messages.account.api.PendingLoginEnrollment
import org.astermail.messages.account.api.normalize_email
import org.astermail.messages.account.api.read_vault_kdf_iterations
import org.astermail.messages.account.passkey.PasskeyCancelledException
import org.astermail.messages.account.passkey.PasskeyFailedException
import org.astermail.messages.account.passkey.PasskeyUnavailableException
import org.astermail.messages.account.passkey.assertion_verify_request
import org.astermail.messages.account.passkey.json_depth_within
import org.astermail.messages.account.passkey.reply_max_depth
import org.astermail.messages.account.storage.LoginProofPinStore
import org.astermail.messages.account.storage.SecretStore
import org.astermail.messages.account.storage.SecretStoreUnavailable
import org.astermail.messages.account.sync.SyncedAppearance
import org.astermail.messages.account.sync.decode_base64
import org.astermail.messages.account.sync.encode_base64
import org.astermail.messages.account.sync.open_preferences
import org.astermail.messages.account.sync.preferences_key_from_vault
import org.astermail.messages.account.sync.seal_preferences
import org.astermail.messages.account.sync.with_appearance_changes
import org.astermail.messages.account.sync.with_theme_sync_choice
import org.astermail.messages.account.theme.map_theme_sync
import org.astermail.messages.sms.settings.AppSettings
import org.astermail.messages.sms.settings.AppSettingsState
import org.astermail.messages.sms.settings.ThemeModeChoice
import org.astermail.messages.sms.util.SafeLog
import java.security.GeneralSecurityException
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger

internal val account_corruption_handler = ReplaceFileCorruptionHandler { error ->
    SafeLog.w("account file replaced", error)
    emptyPreferences()
}

private val Context.account_store: DataStore<Preferences> by preferencesDataStore(
    name = "account_prefs",
    corruptionHandler = account_corruption_handler,
)

data class SecondFactorChallenge(
    val methods: List<String>,
    val backup_code_available: Boolean? = null,
) {
    val passkey_available: Boolean get() = methods.contains(method_webauthn)
    val totp_available: Boolean get() = methods.isEmpty() || methods.contains(method_totp)

    companion object {
        const val method_webauthn = "webauthn"
        const val method_totp = "totp"
    }
}

data class AccountProfile(
    val display_name: String?,
    val profile_color: String?,
    val profile_picture: String?,
)

@Serializable
data class StoredAccount(
    val id: String,
    val email: String,
    val display_name: String? = null,
    val profile_color: String? = null,
    val profile_picture: String? = null,
    val plan_code: String? = null,
    val is_paid: Boolean = false,
) {
    val profile: AccountProfile?
        get() = clean_profile(display_name, profile_color, profile_picture)
}

data class AccountSnapshot(
    val loaded: Boolean = false,
    val profile: AccountProfile? = null,
    val plan_code: String? = null,
    val is_paid: Boolean = false,
    val others: List<StoredAccount> = emptyList(),
)

class AccountRepository(
    context: Context,
    private val settings: AppSettings,
    private val scope: CoroutineScope,
    private val client: AsterAuthClient = AsterAuthClient(device_id = { DeviceIdStore.get(context) }),
    private val secrets: SecretStore = SecretStore(context),
    private val hashing: LoginHashing = LoginHashing(),
    private val login_pins: LoginPinSource = LoginProofPinStore(context),
    private val store: DataStore<Preferences> = context.applicationContext.account_store,
    private val on_signed_out: suspend (user_initiated: Boolean) -> Unit = {},
) {
    private object Keys {
        val theme_sync_enabled = booleanPreferencesKey("theme_sync_enabled")
        val theme_key = stringPreferencesKey("theme_key")
        val theme_mode = stringPreferencesKey("theme_mode")
        val display_name = stringPreferencesKey("profile_display_name")
        val profile_color = stringPreferencesKey("profile_color")
        val profile_picture = stringPreferencesKey("profile_picture")
        val plan_code = stringPreferencesKey("plan_code")
        val plan_paid = booleanPreferencesKey("plan_paid")
        val parked_accounts = stringPreferencesKey("parked_accounts")
    }

    private class PendingTotp(
        val email: String,
        val token: String,
        val user_hash: String? = null,
        val enrollment: PendingLoginEnrollment? = null,
    )

    private class PendingGuard(
        val email: String,
        val user_hash: String?,
        val enrollment: PendingLoginEnrollment?,
        val verifying: Boolean,
        val trust_device: Boolean,
    )

    private class PasswordLoginAttempt(
        val result: LoginResult,
        val user_hash: String,
        val enrollment: PendingLoginEnrollment?,
    )

    private val refresh_mutex = Mutex()
    private val sign_in_mutex = Mutex()
    private val sync_mutex = Mutex()

    @Volatile
    private var pending_totp: PendingTotp? = null

    @Volatile
    private var pending_guard: PendingGuard? = null

    val guard_api: GuardSignInApi get() = client

    @Volatile
    private var synced_appearance: SyncedAppearance? = null

    @Volatile
    private var last_refresh_ms: Long? = null

    @Volatile
    private var started = false

    @Volatile
    private var adding_account = false

    @Volatile
    private var replacing_session = false

    private val epoch = AtomicInteger(0)

    private val state_flow = MutableStateFlow<AccountState>(AccountState.signed_out)
    val state: StateFlow<AccountState> = state_flow

    private val second_factor_flow = MutableStateFlow<SecondFactorChallenge?>(null)
    val second_factor: StateFlow<SecondFactorChallenge?> = second_factor_flow

    val theme_sync_enabled: Flow<Boolean> = store.data.map { it[Keys.theme_sync_enabled] ?: true }

    val profile: Flow<AccountProfile?> = store.data.map { prefs ->
        clean_profile(prefs[Keys.display_name], prefs[Keys.profile_color], prefs[Keys.profile_picture])
    }

    val snapshot: StateFlow<AccountSnapshot> = store.data
        .map { prefs ->
            AccountSnapshot(
                loaded = true,
                profile = clean_profile(prefs[Keys.display_name], prefs[Keys.profile_color], prefs[Keys.profile_picture]),
                plan_code = prefs[Keys.plan_code],
                is_paid = prefs[Keys.plan_paid] ?: false,
                others = read_parked(prefs),
            )
        }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, AccountSnapshot())

    private val foreground_observer = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
            val now = SystemClock.elapsedRealtime()
            if (!refresh_due(now, last_refresh_ms, refresh_interval_ms)) return
            last_refresh_ms = now
            scope.launch(Dispatchers.IO) {
                restored.await()
                refresh_account_data()
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        scope.launch(Dispatchers.IO) { restore() }
        scope.launch {
            settings.state
                .map { appearance_of(it) }
                .distinctUntilChanged()
                .collectLatest { current ->
                    delay(push_debounce_ms)
                    push_appearance(current)
                }
        }
        val attach = Runnable { ProcessLifecycleOwner.get().lifecycle.addObserver(foreground_observer) }
        if (Looper.myLooper() == Looper.getMainLooper()) attach.run() else Handler(Looper.getMainLooper()).post(attach)
    }

    internal suspend fun restore() {
        try {
            refresh_mutex.withLock { restore_locked() }
        } catch (e: SecretStoreUnavailable) {
            SafeLog.w("account restore skipped: ${e.cause?.javaClass?.simpleName}")
        } finally {
            restored.complete(Unit)
        }
    }

    private suspend fun restore_locked() {
        relist_parked_locked()
        val refresh = secrets.require(secret_refresh_token)
        val email = secrets.require(secret_email)
        if (refresh.isNullOrEmpty() || email.isNullOrEmpty()) {
            activate_next_locked()
            return
        }
        val active = active_id()
        if (active != null) forget_parked_locked(active)
        val prefs = store.data.first()
        dispatch(AccountEvent.sign_in_succeeded(email, prefs[Keys.theme_key], prefs[Keys.theme_mode]))
    }

    suspend fun refresh_account_data() {
        if (state_flow.value !is AccountState.signed_in) return
        sync_theme()
        refresh_profile()
        refresh_plan()
    }

    fun begin_add_account(): Boolean {
        if (state_flow.value !is AccountState.signed_in) return true
        if (snapshot.value.others.size + 1 >= max_accounts) return false
        adding_account = true
        return true
    }

    suspend fun resume_add_account(): Boolean {
        restored.await()
        return begin_add_account()
    }

    fun cancel_add_account() {
        adding_account = false
    }

    suspend fun switch_account(id: String): Boolean = account_change {
        if (active_id() == id) return@account_change true
        if (read_parked(store.data.first()).none { it.id == id }) return@account_change false
        reset_transient()
        park_active_locked()
        val switched = activate_locked(id)
        if (!switched && !activate_next_locked()) {
            dispatch(AccountEvent.signed_out)
            on_signed_out(false)
        }
        switched
    } ?: false

    suspend fun remove_account(id: String) {
        finish_even_if_cancelled { remove_account_now(id) }
    }

    private suspend fun remove_account_now(id: String) {
        if (active_id() == id) {
            sign_out()
            return
        }
        server_logout_parked(id)
        account_change {
            if (active_id() == id) {
                sign_out_locally(user_initiated = true)
            } else {
                forget_trusted_device_for(read_parked(store.data.first()).firstOrNull { it.id == id }?.email)
                forget_parked_locked(id)
            }
        }
    }

    suspend fun sign_out_all() {
        finish_even_if_cancelled { sign_out_all_now() }
    }

    private suspend fun sign_out_all_now() {
        sign_out_every_session(
            active_id = { active_id() },
            parked_ids = { read_parked(store.data.first()).map { it.id } },
            logout_active = { server_logout_active() },
            logout_parked = { server_logout_parked(it) },
        )
        account_change {
            reset_transient()
            epoch.incrementAndGet()
            read_parked(store.data.first()).forEach { secrets.remove(session_names, namespace_of(it.id)) }
            secrets.remove(session_names)
            secrets.remove(trusted_device_names)
            store.edit {
                it.remove(Keys.parked_accounts)
                clear_active_profile(it)
            }
            dispatch(AccountEvent.signed_out)
            on_signed_out(true)
        }
    }

    private suspend fun <T> account_change(block: suspend () -> T): T? = withContext(Dispatchers.IO + NonCancellable) {
        sign_in_mutex.withLock {
            refresh_mutex.withLock {
                try {
                    block()
                } catch (e: SecretStoreUnavailable) {
                    SafeLog.e("account change could not reach the secret store: ${e.cause?.javaClass?.simpleName}")
                    null
                }
            }
        }
    }

    private fun reset_transient() {
        pending_totp?.enrollment?.wipe()
        pending_totp = null
        drop_pending_guard()
        second_factor_flow.value = null
        synced_appearance = null
        adding_account = false
    }

    private fun forget_trusted_device_for(email: String?) {
        if (trusted_device_belongs_to(secrets.get(secret_trusted_device_email), email)) secrets.remove(trusted_device_names)
    }

    private fun active_id(): String? = secrets.get(secret_user_id)?.takeIf { it.isNotEmpty() }

    private fun namespace_of(id: String): String =
        "account_" + id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }

    private fun read_parked(prefs: Preferences): List<StoredAccount> {
        val raw = prefs[Keys.parked_accounts] ?: return emptyList()
        return try {
            AsterHttp.json.decodeFromString(ListSerializer(StoredAccount.serializer()), raw)
        } catch (e: SerializationException) {
            emptyList()
        } catch (e: IllegalArgumentException) {
            emptyList()
        }
    }

    private suspend fun relist_parked_locked() {
        val listed = read_parked(store.data.first()).map { namespace_of(it.id) }.toSet()
        val missing = secrets.namespaces().filterNot { it in listed }.mapNotNull { namespace ->
            val id = secrets.get_scoped(namespace, secret_user_id)
            val email = secrets.get_scoped(namespace, secret_email)
            val refresh = secrets.get_scoped(namespace, secret_refresh_token)
            if (id.isNullOrEmpty() || email.isNullOrEmpty() || refresh.isNullOrEmpty()) return@mapNotNull null
            if (namespace_of(id) != namespace) return@mapNotNull null
            StoredAccount(id = id, email = email)
        }
        if (missing.isNotEmpty()) store.edit { write_parked(it, read_parked(it) + missing) }
    }

    private fun write_parked(prefs: MutablePreferences, accounts: List<StoredAccount>) {
        if (accounts.isEmpty()) {
            prefs.remove(Keys.parked_accounts)
        } else {
            prefs[Keys.parked_accounts] =
                AsterHttp.json.encodeToString(ListSerializer(StoredAccount.serializer()), accounts)
        }
    }

    private fun clear_active_profile(prefs: MutablePreferences) {
        prefs.remove(Keys.display_name)
        prefs.remove(Keys.profile_color)
        prefs.remove(Keys.profile_picture)
        prefs.remove(Keys.plan_code)
        prefs.remove(Keys.plan_paid)
    }

    private suspend fun park_active_locked() {
        val id = active_id() ?: return
        val email = secrets.get(secret_email)
        if (email.isNullOrEmpty() || secrets.get(secret_refresh_token).isNullOrEmpty()) {
            epoch.incrementAndGet()
            secrets.remove(session_names)
            store.edit { clear_active_profile(it) }
            return
        }
        epoch.incrementAndGet()
        store.edit { prefs ->
            val entry = StoredAccount(
                id = id,
                email = email,
                display_name = prefs[Keys.display_name],
                profile_color = prefs[Keys.profile_color],
                profile_picture = prefs[Keys.profile_picture],
                plan_code = prefs[Keys.plan_code],
                is_paid = prefs[Keys.plan_paid] ?: false,
            )
            write_parked(prefs, listOf(entry) + read_parked(prefs).filterNot { it.id == id })
        }
        try {
            secrets.move(session_names, from = null, into = namespace_of(id))
        } catch (e: SecretStoreUnavailable) {
            store.edit { prefs -> write_parked(prefs, read_parked(prefs).filterNot { it.id == id }) }
            throw e
        }
        store.edit { clear_active_profile(it) }
    }

    private suspend fun activate_locked(id: String): Boolean {
        val entry = read_parked(store.data.first()).firstOrNull { it.id == id } ?: return false
        val namespace = namespace_of(id)
        if (secrets.get_scoped(namespace, secret_refresh_token).isNullOrEmpty()) {
            forget_parked_locked(id)
            return false
        }
        epoch.incrementAndGet()
        secrets.move(session_names, from = namespace, into = null)
        store.edit { prefs ->
            write_parked(prefs, read_parked(prefs).filterNot { it.id == id })
            put_or_remove(prefs, Keys.display_name, clean_profile_name(entry.display_name))
            put_or_remove(prefs, Keys.profile_color, clean_profile_color(entry.profile_color))
            put_or_remove(prefs, Keys.profile_picture, clean_profile_picture(entry.profile_picture))
            put_or_remove(prefs, Keys.plan_code, entry.plan_code)
            prefs[Keys.plan_paid] = entry.is_paid
        }
        synced_appearance = null
        dispatch(AccountEvent.sign_in_succeeded(entry.email, null, null))
        last_refresh_ms = SystemClock.elapsedRealtime()
        scope.launch(Dispatchers.IO) { refresh_account_data() }
        return true
    }

    private suspend fun activate_next_locked(): Boolean {
        read_parked(store.data.first()).forEach { if (activate_locked(it.id)) return true }
        return false
    }

    private suspend fun forget_parked_locked(id: String) {
        secrets.remove(session_names, namespace_of(id))
        store.edit { prefs ->
            val parked = read_parked(prefs)
            if (parked.any { it.id == id }) write_parked(prefs, parked.filterNot { it.id == id })
        }
    }

    private suspend fun server_logout_active() {
        if (secrets.get(secret_access_token).isNullOrEmpty()) return
        try {
            authed { access -> client.logout(access, secrets.get(secret_csrf_token)) }
        } catch (e: AccountApiError) {
            SafeLog.w("server sign out skipped: ${e.javaClass.simpleName}")
        }
    }

    private suspend fun server_logout_parked(id: String) {
        val namespace = namespace_of(id)
        val access = secrets.get_scoped(namespace, secret_access_token)?.takeIf { it.isNotEmpty() } ?: return
        val csrf = secrets.get_scoped(namespace, secret_csrf_token)
        try {
            try {
                client.logout(access, csrf)
            } catch (e: AccountApiError.Unauthorized) {
                val fresh = client.refresh(secrets.get_scoped(namespace, secret_refresh_token), csrf, id)
                client.logout(fresh.access_token, fresh.csrf_token)
            }
        } catch (e: AccountApiError) {
            SafeLog.w("server sign out skipped: ${e.javaClass.simpleName}")
        }
    }

    fun cancel_pending_totp() {
        pending_totp?.enrollment?.wipe()
        pending_totp = null
        second_factor_flow.value = null
    }

    fun cancel_pending_guard() {
        drop_pending_guard()
    }

    private fun drop_pending_guard() {
        val guard = pending_guard ?: return
        pending_guard = null
        if (guard.enrollment !== pending_totp?.enrollment) guard.enrollment?.wipe()
    }

    private fun remember_guard(
        normalized: String,
        user_hash: String?,
        enrollment: PendingLoginEnrollment?,
        verifying: Boolean,
        trust_device: Boolean,
    ) {
        val previous = pending_guard?.enrollment
        if (previous != null && previous !== enrollment) previous.wipe()
        pending_guard = PendingGuard(normalized, user_hash, enrollment, verifying, trust_device)
        if (pending_totp?.enrollment === enrollment) pending_totp = null
        second_factor_flow.value = null
    }

    private suspend fun <T> catching_guard(
        normalized: String,
        user_hash: String?,
        enrollment: PendingLoginEnrollment?,
        verifying: Boolean,
        trust_device: Boolean,
        block: suspend () -> T,
    ): T = try {
        block()
    } catch (required: AccountApiError.GuardRequired) {
        remember_guard(normalized, user_hash, enrollment, verifying, trust_device)
        throw required
    }

    suspend fun complete_guard_sign_in(
        email: String,
        password: String,
        complete: GuardSignInComplete,
    ): Result<Unit> = guarded_sign_in {
        val normalized = normalize_email(email)
        val guard = pending_guard?.takeIf { it.email == normalized } ?: throw AccountApiError.PendingLoginExpired
        pending_guard = null
        finish_outcome(
            LoginResult.Success(complete.login, complete.trusted_device_token),
            normalized,
            password,
            verifying = guard.verifying,
            trust_device = guard.trust_device,
            user_hash = guard.user_hash,
            enrollment = guard.enrollment,
        )
    }

    suspend fun sign_in(
        email: String,
        password: String,
        totp: String?,
        trust_device: Boolean = false,
        use_backup_code: Boolean = false,
        captcha_token: String? = null,
    ): Result<Unit> = guarded_sign_in {
        val normalized = normalize_email(email)
        val pending = pending_totp
        val verifying = !totp.isNullOrBlank() && pending != null && pending.email == normalized
        if (verifying && pending != null) {
            val outcome = catching_guard(normalized, pending.user_hash, pending.enrollment, true, trust_device) {
                client.verify_totp_login(
                    TotpLoginVerifyRequest(
                        code = totp.trim(),
                        pending_login_token = pending.token,
                        trust_device = trust_device,
                        remember_me = true,
                        device_label = AsterHttp.device_label(),
                    ),
                    backup_code = use_backup_code,
                )
            }
            finish_outcome(outcome, normalized, password, verifying, trust_device, pending.user_hash, pending.enrollment)
        } else {
            val attempt = password_login(normalized, password, captcha_token)
            finish_outcome(attempt.result, normalized, password, verifying, trust_device, attempt.user_hash, attempt.enrollment)
        }
    }

    suspend fun sign_in_with_passkey(
        email: String,
        password: String,
        trust_device: Boolean,
        get_assertion: suspend (WebAuthnAssertionOptions) -> String,
    ): Result<Unit> = guarded_sign_in {
        val normalized = normalize_email(email)
        val pending = pending_totp?.takeIf { it.email == normalized } ?: throw AccountApiError.PendingLoginExpired
        val options = client.begin_webauthn(pending.token)
        val response_json = get_assertion(options)
        val outcome = catching_guard(normalized, pending.user_hash, pending.enrollment, true, trust_device) {
            client.verify_webauthn(
                assertion_verify_request(
                    response_json = response_json,
                    options = options,
                    pending_login_token = pending.token,
                    trust_device = trust_device,
                    device_label = AsterHttp.device_label(),
                ),
            )
        }
        finish_outcome(
            outcome,
            normalized,
            password,
            verifying = true,
            trust_device = trust_device,
            user_hash = pending.user_hash,
            enrollment = pending.enrollment,
        )
    }

    private suspend fun finish_outcome(
        outcome: LoginResult,
        normalized: String,
        password: String,
        verifying: Boolean,
        trust_device: Boolean,
        user_hash: String?,
        enrollment: PendingLoginEnrollment?,
    ): Result<Unit> = when (outcome) {
        is LoginResult.TotpRequired -> {
            remember_challenge(normalized, outcome.challenge, user_hash, enrollment)
            dispatch(AccountEvent.sign_in_failed)
            Result.failure(TotpRequiredException())
        }
        is LoginResult.Success -> {
            val presented_token = !secrets.get(secret_trusted_device).isNullOrEmpty() &&
                secrets.get(secret_trusted_device_email) == normalized
            complete_login_with_proof(outcome.response, password, user_hash, enrollment)
            outcome.trusted_device_token?.takeIf { should_store_trusted_device_token(verifying, trust_device, presented_token) }?.let {
                try {
                    secrets.put(secret_trusted_device, it)
                    secrets.put(secret_trusted_device_email, normalized)
                } catch (e: SecretStoreUnavailable) {
                    SafeLog.w("trusted device token not stored")
                }
            }
            pending_totp = null
            second_factor_flow.value = null
            Result.success(Unit)
        }
    }

    private fun remember_challenge(
        normalized: String,
        challenge: TotpChallengeResponse,
        user_hash: String?,
        enrollment: PendingLoginEnrollment?,
    ) {
        val previous = pending_totp?.enrollment
        if (previous != null && previous !== enrollment) previous.wipe()
        pending_totp = PendingTotp(normalized, challenge.pending_login_token, user_hash, enrollment)
        second_factor_flow.value = SecondFactorChallenge(
            methods = challenge.available_methods.map { it.trim().lowercase() },
            backup_code_available = challenge.backup_code_available,
        )
    }

    private val restored = CompletableDeferred<Unit>()

    private val sign_in_busy_flow = MutableStateFlow(false)
    val sign_in_busy: StateFlow<Boolean> = sign_in_busy_flow

    private suspend fun guarded_sign_in(block: suspend () -> Result<Unit>): Result<Unit> = sign_in_mutex.withLock {
        sign_in_busy_flow.value = true
        try {
            run_sign_in(block)
        } finally {
            sign_in_busy_flow.value = false
        }
    }

    private suspend fun run_sign_in(block: suspend () -> Result<Unit>): Result<Unit> = run {
        if (state_flow.value is AccountState.signed_in && !adding_account) return Result.success(Unit)
        dispatch(AccountEvent.sign_in_started)
        replacing_session = false
        try {
            block()
        } catch (e: CancellationException) {
            dispatch(AccountEvent.sign_in_failed)
            throw e
        } catch (e: PasskeyCancelledException) {
            dispatch(AccountEvent.sign_in_failed)
            Result.failure(e)
        } catch (e: PasskeyUnavailableException) {
            SafeLog.w("passkey unavailable")
            dispatch(AccountEvent.sign_in_failed)
            Result.failure(e)
        } catch (e: PasskeyFailedException) {
            SafeLog.w("passkey failed: ${e.cause?.javaClass?.simpleName}")
            dispatch(AccountEvent.sign_in_failed)
            Result.failure(e)
        } catch (e: AccountApiError) {
            SafeLog.w("sign in failed: ${e.javaClass.simpleName}")
            if (e is AccountApiError.PendingLoginExpired) cancel_pending_totp()
            dispatch(AccountEvent.sign_in_failed)
            Result.failure(e)
        } catch (e: NativeCryptoUnavailable) {
            SafeLog.e("sign in needs the native crypto library")
            dispatch(AccountEvent.sign_in_failed)
            Result.failure(e)
        } catch (e: SecretStoreUnavailable) {
            SafeLog.e("sign in could not store the session: ${e.cause?.javaClass?.simpleName}")
            if (replacing_session) {
                discard_partial_session()
                settle_after_failed_store()
            } else {
                dispatch(AccountEvent.sign_in_failed)
            }
            Result.failure(e)
        } catch (e: GeneralSecurityException) {
            SafeLog.e("sign in hashing failed: ${e.javaClass.simpleName}")
            dispatch(AccountEvent.sign_in_failed)
            Result.failure(e)
        } catch (e: SerializationException) {
            SafeLog.e("sign in got malformed data: ${e.javaClass.simpleName}")
            dispatch(AccountEvent.sign_in_failed)
            Result.failure(AccountApiError.Unreadable(200))
        } catch (e: IllegalArgumentException) {
            SafeLog.e("sign in got malformed data: ${e.javaClass.simpleName}")
            dispatch(AccountEvent.sign_in_failed)
            Result.failure(AccountApiError.Unreadable(200))
        } catch (e: RuntimeException) {
            SafeLog.e("sign in failed unexpectedly: ${e.javaClass.simpleName}")
            dispatch(AccountEvent.sign_in_failed)
            Result.failure(e)
        }
    }

    private suspend fun settle_after_failed_store() {
        val recovered = try {
            refresh_mutex.withLock { activate_next_locked() }
        } catch (e: SecretStoreUnavailable) {
            false
        }
        if (!recovered) dispatch(AccountEvent.signed_out)
    }

    private fun discard_partial_session() {
        try {
            listOf(secret_access_token, secret_refresh_token, secret_csrf_token, secret_email, secret_user_id, secret_preferences_key)
                .forEach { secrets.put(it, null) }
        } catch (e: RuntimeException) {
            SafeLog.w("partial session cleanup failed: ${e.javaClass.simpleName}")
        }
    }

    private suspend fun password_login(normalized: String, password: String, captcha_token: String? = null): PasswordLoginAttempt {
        val dotless_hash = hashing.user_hash(normalized)
        val dotted_hash = hashing.user_hash_keeping_dots(normalized)
        val (user_hash, salt_response) = try {
            dotless_hash to client.get_user_salt(dotless_hash)
        } catch (e: AccountApiError) {
            if (dotted_hash == dotless_hash || e is AccountApiError.Network) throw e
            dotted_hash to client.get_user_salt(dotted_hash)
        }
        val kdf_version = LoginProof.read_kdf_version(salt_response.kdf_version)
        val address_keys = LoginProof.address_pin_keys(listOf(dotless_hash, dotted_hash))
        val now_ms = System.currentTimeMillis()
        LoginProof.choose_proof(kdf_version, login_pins.is_pinned(address_keys), now_ms)
        val salt_bytes = Base64.getDecoder().decode(salt_response.salt)
        LoginProof.require_usable_salt(salt_bytes)
        val password_bytes = password.toByteArray(Charsets.UTF_8)
        val v1_bytes = try {
            withContext(Dispatchers.Default) { hashing.derive_password_hash(password_bytes, salt_bytes) }
        } finally {
            password_bytes.fill(0)
        }
        val sign_in_proof = try {
            LoginProof.select_sign_in_proof(
                v1_bytes,
                kdf_version,
                address_keys,
                login_pins,
                now_ms,
            )
        } finally {
            v1_bytes.fill(0)
        }
        val password_hash_b64 = Base64.getEncoder().encodeToString(sign_in_proof.proof)
        sign_in_proof.proof.fill(0)
        val login_enrollment = sign_in_proof.enrollment
        val result = try {
            client.login(
                LoginRequest(
                    user_hash = user_hash,
                    password_hash = password_hash_b64,
                    remember_me = true,
                    captcha_token = captcha_token?.takeIf { it.isNotBlank() },
                ),
                trusted_device_token = secrets.get(secret_trusted_device)
                    ?.takeIf { secrets.get(secret_trusted_device_email) == normalized },
            )
        } catch (required: AccountApiError.GuardRequired) {
            remember_guard(normalized, user_hash, login_enrollment, verifying = false, trust_device = false)
            throw required
        } catch (failed: Throwable) {
            login_enrollment?.wipe()
            throw failed
        }
        return PasswordLoginAttempt(result, user_hash, login_enrollment)
    }

    private suspend fun complete_login_with_proof(
        response: LoginResponse,
        password: String,
        user_hash: String?,
        login_enrollment: PendingLoginEnrollment?,
    ) {
        try {
            complete_login(response, password)
        } catch (failed: Throwable) {
            login_enrollment?.wipe()
            throw failed
        }
        val session_pin_keys = LoginProof.pin_keys(response.user_id, user_hash)
        if (login_enrollment == null) {
            runCatching { login_pins.pin(session_pin_keys) }
        } else {
            start_login_enrollment(epoch.get(), session_pin_keys, login_enrollment)
        }
    }

    private fun start_login_enrollment(
        observed: Int,
        pin_keys: List<String>,
        enrollment: PendingLoginEnrollment,
    ) {
        scope.launch(Dispatchers.IO) {
            try {
                LoginProof.flush_enrollment(enrollment, pin_keys, login_pins) { v1, v2 ->
                    enroll_login_v2(observed, v1, v2)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
            } finally {
                enrollment.wipe()
            }
        }
    }

    private suspend fun enroll_login_v2(observed: Int, v1: ByteArray, v2: ByteArray): Boolean {
        val request = EnrollPasswordV2Request(
            password_hash = Base64.getEncoder().encodeToString(v1),
            password_hash_v2 = Base64.getEncoder().encodeToString(v2),
        )
        val response = authed(observed) { access ->
            client.enroll_password_v2(access, secrets.get(secret_csrf_token), request)
        }
        return LoginProof.read_kdf_version(response.kdf_version) == 2
    }

    private suspend fun complete_login(response: LoginResponse, password: String) {
        val access = response.access_token
        val refresh = response.refresh_token
        if (access.isNullOrEmpty() || refresh.isNullOrEmpty()) {
            throw AccountApiError.Unreadable(200)
        }
        if (response.is_suspended == true) throw AccountApiError.Suspended
        if (response.user_id.isEmpty()) throw AccountApiError.Unreadable(200)
        val preferences_key = derive_preferences_key(response, password)
        withContext(NonCancellable) { commit_login(response, access, refresh, preferences_key) }
    }

    private suspend fun commit_login(response: LoginResponse, access: String, refresh: String, preferences_key: ByteArray?) {
        try {
            refresh_mutex.withLock {
                val current = active_id()
                if (current != null && current != response.user_id) {
                    park_active_locked()
                } else {
                    epoch.incrementAndGet()
                }
                replacing_session = true
                forget_parked_locked(response.user_id)
                secrets.put(secret_access_token, access)
                secrets.put(secret_refresh_token, refresh)
                secrets.put(secret_csrf_token, response.csrf_token)
                secrets.put(secret_email, response.email)
                secrets.put(secret_user_id, response.user_id)
                secrets.put(secret_preferences_key, preferences_key?.let { encode_base64(it) })
            }
        } finally {
            preferences_key?.fill(0)
        }
        adding_account = false
        synced_appearance = null
        val prefs = store.data.first()
        dispatch(AccountEvent.sign_in_succeeded(response.email, prefs[Keys.theme_key], prefs[Keys.theme_mode]))
        last_refresh_ms = SystemClock.elapsedRealtime()
        scope.launch(Dispatchers.IO) { refresh_account_data() }
    }

    suspend fun complete_registration(
        session: LoginResponse,
        password: String,
        user_hash: String? = null,
        enrollment: PendingLoginEnrollment? = null,
    ): Result<Unit> = guarded_sign_in {
        complete_login_with_proof(session, password, user_hash, enrollment)
        runCatching { login_pins.pin(LoginProof.pin_keys(session.user_id, user_hash)) }
        Result.success(Unit)
    }

    suspend fun <T> with_session(block: suspend (access: String, csrf: String?) -> T): T =
        authed { access -> block(access, secrets.get(secret_csrf_token)) }

    private suspend fun derive_preferences_key(response: LoginResponse, password: String): ByteArray? {
        val vault = response.encrypted_vault?.takeIf { it.isNotBlank() } ?: return null
        val nonce = response.vault_nonce?.takeIf { it.isNotBlank() } ?: return null
        if (password.isEmpty()) return null
        val iterations = read_vault_kdf_iterations(response.vault_kdf_iterations)
        if (iterations == null) {
            SafeLog.w("settings key unavailable: unsupported vault work factor")
            return null
        }
        val password_bytes = password.toByteArray(Charsets.UTF_8)
        return try {
            withContext(Dispatchers.Default) {
                preferences_key_from_vault(vault, nonce, password_bytes) { bytes, salt -> hashing.derive_password_hash(bytes, salt, iterations) }
            }
        } catch (e: GeneralSecurityException) {
            SafeLog.w("settings key unavailable: ${e.javaClass.simpleName}")
            null
        } finally {
            password_bytes.fill(0)
        }
    }

    suspend fun sign_out() {
        withContext(NonCancellable) {
            val target = active_id()
            val email = secrets.get(secret_email)
            server_logout_active()
            account_change {
                forget_trusted_device_for(email)
                val current = active_id()
                if (target == null || current == target) {
                    sign_out_locally(user_initiated = true)
                } else if (current == null) {
                    on_signed_out(true)
                }
            }
        }
    }

    private suspend fun sign_out_locally(user_initiated: Boolean) {
        reset_transient()
        epoch.incrementAndGet()
        if (user_initiated) forget_trusted_device_for(secrets.get(secret_email))
        secrets.remove(session_names)
        store.edit { clear_active_profile(it) }
        val activated = try {
            activate_next_locked()
        } catch (e: SecretStoreUnavailable) {
            false
        }
        if (activated) return
        dispatch(AccountEvent.signed_out)
        on_signed_out(user_initiated)
    }

    suspend fun set_theme_sync_enabled(enabled: Boolean) {
        store.edit { it[Keys.theme_sync_enabled] = enabled }
        if (state_flow.value !is AccountState.signed_in) return
        val saved = update_remote_preferences { current -> with_theme_sync_choice(current, enabled) }
        if (saved) sync_theme() else store.edit { it[Keys.theme_sync_enabled] = !enabled }
    }

    suspend fun sync_theme() {
        if (state_flow.value !is AccountState.signed_in) return
        sync_mutex.withLock {
            val observed = epoch.get()
            val current = read_remote_preferences(observed) ?: return
            val preferences = try {
                AsterHttp.json.decodeFromJsonElement(
                    UserPreferencesPayload.serializer(),
                    JsonObject(current.filterValues { it !is JsonNull }),
                )
            } catch (e: SerializationException) {
                SafeLog.w("settings sync skipped: unreadable preferences")
                return
            } catch (e: IllegalArgumentException) {
                SafeLog.w("settings sync skipped: unreadable preferences")
                return
            }
            if (epoch.get() != observed) return
            val values = map_theme_sync(preferences)
            val mode = ThemeModeChoice.entries.firstOrNull { it.name == values.theme_mode } ?: ThemeModeChoice.system
            synced_appearance = SyncedAppearance(mode.name, values.color_theme, preferences.high_contrast)
            settings.set_color_theme(values.color_theme)
            settings.set_theme_mode(mode)
            settings.set_high_contrast(preferences.high_contrast)
            store.edit {
                it[Keys.theme_key] = values.color_theme
                it[Keys.theme_mode] = values.theme_mode
                it[Keys.theme_sync_enabled] = preferences.theme_sync_enabled_android
            }
            dispatch(AccountEvent.theme_synced(values.color_theme, values.theme_mode))
        }
    }

    private suspend fun push_appearance(current: SyncedAppearance) {
        if (state_flow.value !is AccountState.signed_in) return
        val previous = synced_appearance ?: return
        if (previous == current) return
        val saved = update_remote_preferences { remote -> with_appearance_changes(remote, previous, current) }
        if (saved) {
            synced_appearance = current
            store.edit {
                it[Keys.theme_key] = current.color_theme
                it[Keys.theme_mode] = current.theme_mode
            }
        }
    }

    private suspend fun update_remote_preferences(patch: (JsonObject) -> JsonObject): Boolean = sync_mutex.withLock {
        val observed = epoch.get()
        val key_b64 = secrets.get(secret_preferences_key) ?: return false
        val current = read_remote_preferences(observed) ?: return false
        val updated = patch(current)
        if (updated == current) return true
        val key = try {
            decode_base64(key_b64)
        } catch (e: IllegalArgumentException) {
            return false
        }
        val payload = try {
            seal_preferences(AsterHttp.json.encodeToString(JsonObject.serializer(), updated), key)
        } catch (e: GeneralSecurityException) {
            SafeLog.w("settings sync could not encrypt: ${e.javaClass.simpleName}")
            return false
        } finally {
            key.fill(0)
        }
        return try {
            authed(observed) { access -> client.put_encrypted_preferences(access, secrets.get(secret_csrf_token), payload) }
            true
        } catch (e: AccountApiError) {
            SafeLog.w("settings sync upload failed: ${e.javaClass.simpleName}")
            false
        }
    }

    private suspend fun read_remote_preferences(observed: Int): JsonObject? {
        val key_b64 = secrets.get(secret_preferences_key) ?: run {
            SafeLog.w("settings sync needs a fresh sign-in")
            return null
        }
        val payload = try {
            authed(observed) { access -> client.get_encrypted_preferences(access) }
        } catch (e: AccountApiError) {
            SafeLog.w("settings sync skipped: ${e.javaClass.simpleName}")
            return null
        }
        if (payload.encrypted_preferences.isNullOrBlank()) return JsonObject(emptyMap())
        val key = try {
            decode_base64(key_b64)
        } catch (e: IllegalArgumentException) {
            return null
        }
        val opened = try {
            open_preferences(payload, key)
        } finally {
            key.fill(0)
        }
        val text = opened ?: run {
            SafeLog.w("settings sync skipped: preferences not readable")
            return null
        }
        if (!json_depth_within(text, reply_max_depth)) return null
        return try {
            AsterHttp.json.parseToJsonElement(text) as? JsonObject
        } catch (e: SerializationException) {
            null
        }
    }

    suspend fun refresh_profile() {
        if (state_flow.value !is AccountState.signed_in) return
        val observed = epoch.get()
        val fetched: UserProfile = try {
            authed(observed) { access -> client.get_profile(access) }
        } catch (e: AccountApiError) {
            SafeLog.w("profile refresh skipped: ${e.javaClass.simpleName}")
            return
        } catch (e: SerializationException) {
            SafeLog.w("profile refresh skipped: unreadable profile")
            return
        }
        store.edit { prefs ->
            if (epoch.get() != observed) return@edit
            put_or_remove(prefs, Keys.display_name, clean_profile_name(fetched.display_name))
            put_or_remove(prefs, Keys.profile_color, clean_profile_color(fetched.profile_color))
            put_or_remove(prefs, Keys.profile_picture, clean_profile_picture(fetched.profile_picture))
        }
    }

    suspend fun refresh_plan() {
        if (state_flow.value !is AccountState.signed_in) return
        val observed = epoch.get()
        val fetched = try {
            authed(observed) { access -> client.get_subscription(access) }
        } catch (e: AccountApiError) {
            SafeLog.w("plan refresh skipped: ${e.javaClass.simpleName}")
            return
        } catch (e: SerializationException) {
            SafeLog.w("plan refresh skipped: unreadable plan")
            return
        }
        store.edit { prefs ->
            if (epoch.get() != observed) return@edit
            put_or_remove(prefs, Keys.plan_code, fetched.plan_code?.take(plan_code_max_chars))
            prefs[Keys.plan_paid] = fetched.is_paid
        }
    }

    private fun put_or_remove(
        prefs: MutablePreferences,
        key: Preferences.Key<String>,
        value: String?,
    ) {
        if (value == null) prefs.remove(key) else prefs[key] = value
    }

    private suspend fun <T> authed(observed: Int = epoch.get(), block: suspend (access: String) -> T): T {
        val access = secrets.get(secret_access_token)
        if (access == null || epoch.get() != observed) throw AccountApiError.Unauthorized
        return try {
            block(access)
        } catch (e: AccountApiError.Unauthorized) {
            val fresh = refresh_session(access, observed) ?: throw e
            block(fresh)
        }
    }

    private suspend fun refresh_session(observed_access: String, observed: Int): String? = refresh_mutex.withLock {
        if (epoch.get() != observed) return null
        val current = secrets.get(secret_access_token)
        if (current != null && current != observed_access) return current
        try {
            val refresh = secrets.require(secret_refresh_token)
            val csrf = secrets.require(secret_csrf_token)
            val user_id = secrets.require(secret_user_id)
            val response = client.refresh(refresh, csrf, user_id)
            secrets.put(secret_access_token, response.access_token)
            secrets.put(secret_csrf_token, response.csrf_token)
            response.refresh_token?.let { secrets.put(secret_refresh_token, it) }
            response.access_token
        } catch (e: AccountApiError.Unauthorized) {
            SafeLog.w("session expired, signing out locally")
            sign_out_locally(user_initiated = false)
            null
        } catch (e: AccountApiError.InvalidCredentials) {
            SafeLog.w("session rejected, signing out locally")
            sign_out_locally(user_initiated = false)
            null
        } catch (e: AccountApiError) {
            SafeLog.w("session refresh failed: ${e.javaClass.simpleName}")
            null
        } catch (e: SecretStoreUnavailable) {
            SafeLog.w("session refresh could not store tokens")
            null
        }
    }

    private fun dispatch(event: AccountEvent) {
        state_flow.update { reduce_account(it, event) }
    }

    companion object {
        const val max_accounts = 5
        private const val secret_access_token = "access_token"
        private const val secret_refresh_token = "refresh_token"
        private const val secret_csrf_token = "csrf_token"
        private const val secret_email = "email"
        private const val secret_user_id = "user_id"
        private const val secret_trusted_device = "trusted_device"
        private const val secret_trusted_device_email = "trusted_device_email"
        private const val secret_preferences_key = "preferences_key"
        private const val push_debounce_ms = 800L
        private const val refresh_interval_ms = 60_000L
        private const val plan_code_max_chars = 32
        private val trusted_device_names = listOf(secret_trusted_device, secret_trusted_device_email)
        private val session_names = listOf(
            secret_access_token,
            secret_refresh_token,
            secret_csrf_token,
            secret_email,
            secret_user_id,
            secret_preferences_key,
        )

        private fun appearance_of(state: AppSettingsState): SyncedAppearance =
            SyncedAppearance(state.theme_mode.name, state.color_theme, state.high_contrast)
    }
}
