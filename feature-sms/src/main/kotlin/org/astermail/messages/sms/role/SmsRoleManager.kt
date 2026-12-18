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

package org.astermail.messages.sms.role

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.astermail.messages.sms.send.holds_sms_role

data class RoleState(
    val is_default: Boolean,
    val missing_permissions: List<String>,
) {
    val ready: Boolean
        get() = is_default && missing_permissions.isEmpty()
}

class SmsRoleManager(private val context: Context) {
    val required_permissions: List<String> = buildList {
        add(Manifest.permission.READ_SMS)
        add(Manifest.permission.SEND_SMS)
        add(Manifest.permission.RECEIVE_SMS)
        add(Manifest.permission.RECEIVE_MMS)
        add(Manifest.permission.READ_PHONE_STATE)
        add(Manifest.permission.READ_CONTACTS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    private val _state = MutableStateFlow(compute())
    val state: StateFlow<RoleState> = _state

    fun refresh(): RoleState {
        val next = compute()
        _state.value = next
        return next
    }

    fun is_default(): Boolean = holds_sms_role(context)

    fun request_role_intent(): Intent? {
        val role_manager = context.getSystemService(RoleManager::class.java) ?: return null
        if (!role_manager.isRoleAvailable(RoleManager.ROLE_SMS)) return null
        if (role_manager.isRoleHeld(RoleManager.ROLE_SMS)) return null
        return role_manager.createRequestRoleIntent(RoleManager.ROLE_SMS)
    }

    fun missing_permissions(): List<String> = required_permissions.filter {
        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
    }

    fun has_read_sms(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    private fun compute(): RoleState = RoleState(is_default(), missing_permissions())
}
