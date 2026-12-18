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

package org.astermail.messages.sms.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SubscriptionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.util.SafeLog

class MmsWapPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        val data = intent.getByteArrayExtra("data")
        if (!accepts_push(data) || data == null) return
        val sub_id = intent.getIntExtra("subscription", -1)
            .takeIf { it >= 0 }
            ?: intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, -1)
        val pending = goAsync()
        val graph = SmsGraph.from(context)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val work = scope.launch {
            try {
                graph.mms_inbound.on_wap_push(data, sub_id)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                SafeLog.w("mms push handling failed", e)
            }
        }
        scope.launch {
            try {
                withTimeoutOrNull(8_000L) { work.join() } ?: SafeLog.w("mms notification handling is slow")
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val max_push_bytes = 32 * 1024

        fun accepts_push(data: ByteArray?): Boolean = data != null && data.isNotEmpty() && data.size <= max_push_bytes
    }
}
