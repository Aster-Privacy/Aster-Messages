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

package org.astermail.messages.security

import android.content.Intent
import android.os.Bundle
import org.astermail.messages.sms.util.SafeLog

object navigation_extras {
    const val navigation_prefix = "android-support-nav:"
    const val navigation_scheme = "android-app"

    fun navigation_keys(keys: Collection<String?>): List<String> =
        keys.filterNotNull().filter { it.startsWith(navigation_prefix) }

    fun is_navigation_scheme(scheme: String?): Boolean = scheme != null && scheme.equals(navigation_scheme, ignoreCase = true)

    fun strip(intent: Intent?) {
        if (intent == null) return
        if (is_navigation_scheme(intent.data?.scheme)) intent.data = null
        val extras = intent.extras ?: return
        val keys = try {
            navigation_keys(extras.keySet())
        } catch (e: RuntimeException) {
            SafeLog.w("launch extras unreadable: ${e.javaClass.simpleName}")
            intent.replaceExtras(Bundle())
            return
        }
        keys.forEach { intent.removeExtra(it) }
    }
}
