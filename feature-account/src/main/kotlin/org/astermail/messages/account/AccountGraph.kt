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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.astermail.messages.account.api.AsterAuthClient
import org.astermail.messages.account.api.DeviceIdStore
import org.astermail.messages.account.lock.AppLock
import org.astermail.messages.account.register.RegistrationRepository
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.settings.AppSettings

class AccountGraph(
    context: Context,
    settings: AppSettings = SmsGraph.from(context).settings,
) {
    private val app_context = context.applicationContext
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val lock: AppLock = AppLock(app_context, scope)
    val repo: AccountRepository = AccountRepository(
        context = app_context,
        settings = settings,
        scope = scope,
    )
    val registration: RegistrationRepository = RegistrationRepository(
        repo,
        AsterAuthClient(device_id = { DeviceIdStore.get(app_context) }),
    )

    fun start() {
        lock.start()
        repo.start()
    }

    companion object {
        @Volatile
        private var instance: AccountGraph? = null

        fun from(context: Context): AccountGraph {
            instance?.let { return it }
            synchronized(this) {
                instance?.let { return it }
                val created = AccountGraph(context.applicationContext)
                created.start()
                instance = created
                return created
            }
        }
    }
}
