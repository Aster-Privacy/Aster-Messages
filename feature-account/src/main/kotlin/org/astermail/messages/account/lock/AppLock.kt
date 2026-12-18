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

package org.astermail.messages.account.lock

import android.app.KeyguardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.astermail.messages.sms.util.SafeLog
import java.io.IOException

const val lock_timeout_ms = 30_000L

fun should_lock(background_since_ms: Long?, now_ms: Long, timeout_ms: Long = lock_timeout_ms): Boolean {
    if (background_since_ms == null) return false
    return now_ms - background_since_ms >= timeout_ms
}

internal val lock_corruption_handler = ReplaceFileCorruptionHandler { error ->
    SafeLog.w("app lock file replaced", error)
    emptyPreferences()
}

private val Context.lock_store: DataStore<Preferences> by preferencesDataStore(
    name = "app_lock",
    corruptionHandler = lock_corruption_handler,
)

object LockBoot {
    private const val prefs_name = "aster_lock_boot"
    private const val key_enabled = "enabled"
    private const val key_secure_screen = "secure_screen"

    fun read_enabled(context: Context): Boolean =
        context.getSharedPreferences(prefs_name, Context.MODE_PRIVATE).getBoolean(key_enabled, false)

    fun write_enabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(prefs_name, Context.MODE_PRIVATE).edit().putBoolean(key_enabled, enabled).apply()
    }

    fun read_secure_screen(context: Context): Boolean =
        context.getSharedPreferences(prefs_name, Context.MODE_PRIVATE).getBoolean(key_secure_screen, false)

    fun write_secure_screen(context: Context, enabled: Boolean) {
        context.getSharedPreferences(prefs_name, Context.MODE_PRIVATE).edit().putBoolean(key_secure_screen, enabled).apply()
    }
}

class AppLock(
    context: Context,
    private val scope: CoroutineScope,
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
    private val store: DataStore<Preferences> = context.applicationContext.lock_store,
) {
    private object Keys {
        val enabled = booleanPreferencesKey("enabled")
    }

    private val app_context = context.applicationContext

    private val enabled_flow = MutableStateFlow(LockBoot.read_enabled(app_context))
    val enabled: StateFlow<Boolean> = enabled_flow

    private val locked_flow = MutableStateFlow(enabled_flow.value)
    val locked: StateFlow<Boolean> = locked_flow

    private val secure_screen_flow = MutableStateFlow(LockBoot.read_secure_screen(app_context))
    val secure_screen: StateFlow<Boolean> = secure_screen_flow

    fun set_secure_screen(value: Boolean) {
        LockBoot.write_secure_screen(app_context, value)
        secure_screen_flow.value = value
    }

    @Volatile
    private var background_since: Long? = null

    @Volatile
    private var started = false

    private val observer = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
            on_foreground(clock())
        }

        override fun onStop(owner: LifecycleOwner) {
            on_background(clock())
        }
    }

    fun start() {
        if (started) return
        started = true
        scope.launch { follow_stored_value() }
        val attach = Runnable { ProcessLifecycleOwner.get().lifecycle.addObserver(observer) }
        if (Looper.myLooper() == Looper.getMainLooper()) attach.run() else Handler(Looper.getMainLooper()).post(attach)
    }

    internal suspend fun follow_stored_value() {
        store.data
            .catch { if (it !is IOException) throw it }
            .map { it[Keys.enabled] ?: LockBoot.read_enabled(app_context) }
            .collect { value -> if (enabled_flow.value != value) apply_enabled(value) }
    }

    private fun apply_enabled(value: Boolean) {
        LockBoot.write_enabled(app_context, value)
        enabled_flow.value = value
        if (!value) locked_flow.value = false
    }

    fun can_authenticate(): Boolean =
        BiometricManager.from(app_context).canAuthenticate(allowed_authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    fun device_has_lock(): Boolean =
        app_context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure != false

    suspend fun set_enabled(value: Boolean) {
        val previous = enabled_flow.value
        apply_enabled(value)
        scope.launch {
            try {
                store.edit { it[Keys.enabled] = value }
            } catch (_: IOException) {
                if (enabled_flow.value == value) apply_enabled(previous)
            }
        }.join()
    }

    fun on_unlocked() {
        background_since = null
        locked_flow.value = false
    }

    fun on_background(now_ms: Long) {
        if (background_since == null) background_since = now_ms
    }

    fun lock_if_due(now_ms: Long = clock()) {
        if (enabled_flow.value && should_lock(background_since, now_ms)) locked_flow.value = true
    }

    fun on_foreground(now_ms: Long) {
        val since = background_since
        background_since = null
        if (enabled_flow.value && should_lock(since, now_ms)) locked_flow.value = true
    }

    companion object {
        const val allowed_authenticators =
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    }
}
