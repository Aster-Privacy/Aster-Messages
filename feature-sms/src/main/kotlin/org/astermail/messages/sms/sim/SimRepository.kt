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

package org.astermail.messages.sms.sim

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.first
import org.astermail.messages.sms.R
import org.astermail.messages.sms.local.ThreadPrefsRepository
import org.astermail.messages.sms.role.SmsRoleManager
import org.astermail.messages.sms.settings.AppSettings
import org.astermail.messages.sms.util.SafeLog

@Immutable
data class SimInfo(
    val sub_id: Int,
    val slot: Int,
    val display_name: String,
    val carrier: String,
    val color: Int,
)

class SimRepository(
    private val context: Context,
    private val role: SmsRoleManager,
    private val settings: AppSettings,
    private val thread_prefs: ThreadPrefsRepository,
) {
    @SuppressLint("MissingPermission")
    fun active_sims(): List<SimInfo> {
        if (!role.state.value.is_default) return emptyList()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return emptyList()
        return try {
            val manager = context.getSystemService(SubscriptionManager::class.java)
            manager?.activeSubscriptionInfoList.orEmpty().map { info ->
                SimInfo(
                    sub_id = info.subscriptionId,
                    slot = info.simSlotIndex,
                    display_name = info.displayName?.toString()?.takeIf { it.isNotBlank() }
                        ?: context.getString(R.string.sim_slot_label, info.simSlotIndex + 1),
                    carrier = info.carrierName?.toString().orEmpty(),
                    color = info.iconTint,
                )
            }.sortedBy { it.slot }
        } catch (e: SecurityException) {
            SafeLog.w("sim list denied", e)
            emptyList()
        }
    }

    suspend fun resolve_sub_id(thread_id: Long): Int {
        val sticky = if (thread_id > 0) thread_prefs.get(thread_id).sub_id else -1
        val preferred = settings.state.first().default_sub_id
        val active = active_sims().map { it.sub_id }.toSet()
        return pick_sub_id(sticky, preferred, active, SmsManager.getDefaultSmsSubscriptionId())
    }

    suspend fun remember_sub_id(thread_id: Long, sub_id: Int) {
        if (thread_id > 0 && sub_id >= 0) thread_prefs.set_sub_id(thread_id, sub_id)
    }

}

fun pick_sub_id(sticky: Int, preferred: Int, active: Set<Int>, system_default: Int): Int {
    fun usable(sub_id: Int): Boolean = sub_id >= 0 && (active.isEmpty() || sub_id in active)
    return when {
        usable(sticky) -> sticky
        usable(preferred) -> preferred
        else -> system_default
    }
}
