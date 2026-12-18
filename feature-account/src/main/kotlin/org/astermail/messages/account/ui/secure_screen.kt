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

package org.astermail.messages.account.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import org.astermail.messages.account.lock.LockBoot

private fun Context.find_host_activity(): Activity? {
    var cursor: Context? = this
    while (cursor is ContextWrapper) {
        if (cursor is Activity) return cursor
        cursor = cursor.baseContext
    }
    return null
}

private object SecureHolders {
    var count = 0
    var was_secure = false
    var previous_filter = false
}

@Composable
internal fun secure_screen() {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val activity = context.find_host_activity()
        val window = activity?.window
        val root = window?.decorView?.rootView
        if (SecureHolders.count == 0) {
            SecureHolders.was_secure = ((window?.attributes?.flags ?: 0) and WindowManager.LayoutParams.FLAG_SECURE) != 0
            SecureHolders.previous_filter = root?.filterTouchesWhenObscured ?: false
        }
        SecureHolders.count += 1
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        root?.filterTouchesWhenObscured = true
        onDispose {
            SecureHolders.count = (SecureHolders.count - 1).coerceAtLeast(0)
            if (SecureHolders.count == 0) {
                root?.filterTouchesWhenObscured = SecureHolders.previous_filter
                val app_secure = LockBoot.read_enabled(context) && LockBoot.read_secure_screen(context)
                if (!SecureHolders.was_secure && !app_secure) window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }
}
