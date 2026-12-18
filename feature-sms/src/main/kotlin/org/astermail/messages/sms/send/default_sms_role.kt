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

package org.astermail.messages.sms.send

import android.app.role.RoleManager
import android.content.Context
import android.provider.Telephony
import org.astermail.messages.sms.util.SafeLog

fun holds_sms_role(context: Context): Boolean {
    val role_manager = try {
        context.getSystemService(RoleManager::class.java)
    } catch (e: RuntimeException) {
        SafeLog.w("role manager unavailable", e)
        null
    }
    if (role_manager != null) {
        val held = try {
            if (role_manager.isRoleAvailable(RoleManager.ROLE_SMS)) role_manager.isRoleHeld(RoleManager.ROLE_SMS) else null
        } catch (e: RuntimeException) {
            SafeLog.w("sms role lookup failed", e)
            null
        }
        if (held == true) return true
    }
    return try {
        Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
    } catch (e: RuntimeException) {
        SafeLog.w("default sms lookup failed", e)
        false
    }
}
