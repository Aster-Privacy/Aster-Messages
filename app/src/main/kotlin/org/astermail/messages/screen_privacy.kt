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


package org.astermail.messages

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import java.util.WeakHashMap
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.astermail.android.design.components.filter_window_touches
import org.astermail.messages.account.AccountGraph
import org.astermail.messages.sms.settings.ThemeBoot
import org.astermail.messages.sms.settings.ThemeModeChoice

fun themed_base_context(new_base: Context): Context {
    val mode = ThemeBoot.read_mode(new_base)
    if (mode == ThemeModeChoice.system) return new_base
    val config = Configuration(new_base.resources.configuration)
    val night = if (mode == ThemeModeChoice.dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    val cleared_mode = config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()
    config.uiMode = cleared_mode or night
    return new_base.createConfigurationContext(config)
}

@Volatile
private var applied_night_mode: Int? = null

fun sync_app_night_mode(context: Context, mode: ThemeModeChoice) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val target = when (mode) {
        ThemeModeChoice.system -> UiModeManager.MODE_NIGHT_AUTO
        ThemeModeChoice.light -> UiModeManager.MODE_NIGHT_NO
        ThemeModeChoice.dark -> UiModeManager.MODE_NIGHT_YES
    }
    if (applied_night_mode == target) return
    val manager = context.applicationContext.getSystemService(UiModeManager::class.java) ?: return
    manager.setApplicationNightMode(target)
    applied_night_mode = target
}

fun screen_wants_secure(lock_enabled: Boolean, block_capture: Boolean, resumed: Boolean, sdk: Int): Boolean =
    block_capture || (lock_enabled && (sdk < Build.VERSION_CODES.TIRAMISU || !resumed))

fun secure_flag_change(wants: Boolean, has: Boolean, owned: Boolean): Boolean? = when {
    wants && !has -> true
    !wants && has && owned -> false
    else -> null
}

private val owned_secure_flag = WeakHashMap<ComponentActivity, Boolean>()

fun ComponentActivity.filter_obscured_touches() {
    filter_window_touches(window)
}

fun ComponentActivity.observe_screen_privacy() {
    val lock = AccountGraph.from(this).lock
    fun apply_now(resumed: Boolean) {
        val enabled = lock.enabled.value
        apply_screen_privacy(lock_enabled = enabled, block_capture = enabled && lock.secure_screen.value, resumed = resumed)
    }
    apply_now(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    lifecycle.addObserver(
        LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> apply_now(resumed = true)
                Lifecycle.Event.ON_PAUSE -> apply_now(resumed = false)
                Lifecycle.Event.ON_DESTROY -> owned_secure_flag.remove(this)
                else -> Unit
            }
        },
    )
    lifecycleScope.launch {
        combine(lock.enabled, lock.secure_screen) { enabled, secure -> enabled to secure }
            .distinctUntilChanged()
            .collect { apply_now(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    }
}

private fun ComponentActivity.apply_screen_privacy(lock_enabled: Boolean, block_capture: Boolean, resumed: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!lock_enabled)
    val wants = screen_wants_secure(lock_enabled, block_capture, resumed, Build.VERSION.SDK_INT)
    val has = (window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
    when (secure_flag_change(wants, has, owned_secure_flag[this] == true)) {
        true -> {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            owned_secure_flag[this] = true
        }
        false -> {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            owned_secure_flag.remove(this)
        }
        null -> Unit
    }
}
