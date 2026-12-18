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
import android.telephony.SmsMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.send.DeliveryReports
import org.astermail.messages.sms.send.SmsSender
import org.astermail.messages.sms.util.SafeLog

class SmsDeliveredReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != action) return
        val message_id = intent.getLongExtra(SmsSender.extra_message_id, -1L)
        if (message_id < 0) return
        val index = intent.getIntExtra(SmsSender.extra_part_index, 0)
        val count = intent.getIntExtra(SmsSender.extra_part_count, 1)
        val status = parse_status(intent) ?: run {
            SafeLog.w("unreadable delivery report ignored")
            return
        }
        val pending = goAsync()
        val graph = SmsGraph.from(context)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (DeliveryReports.on_sms_part(graph, message_id, index, count, status)) graph.conversations.refresh()
            } catch (e: RuntimeException) {
                SafeLog.w("delivery report update failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private fun parse_status(intent: Intent): Int? {
        val pdu = intent.getByteArrayExtra("pdu") ?: return null
        val format = intent.getStringExtra("format")
        val message = try {
            if (format != null) SmsMessage.createFromPdu(pdu, format) else SmsMessage.createFromPdu(pdu, SmsMessage.FORMAT_3GPP)
        } catch (e: RuntimeException) {
            null
        } ?: return null
        return map_status(message.status, format == SmsMessage.FORMAT_3GPP2)
    }

    companion object {
        const val action = "org.astermail.messages.action.SMS_DELIVERED"
        private const val cdma_error_class_shift = 24
        private const val cdma_error_class_mask = 0x03
        private const val cdma_temporary = 2
        private const val cdma_permanent = 3

        fun map_status(raw: Int, cdma: Boolean): Int {
            if (cdma) {
                return when ((raw ushr cdma_error_class_shift) and cdma_error_class_mask) {
                    cdma_temporary -> Telephony.Sms.STATUS_PENDING
                    cdma_permanent -> Telephony.Sms.STATUS_FAILED
                    else -> Telephony.Sms.STATUS_COMPLETE
                }
            }
            return when {
                raw < Telephony.Sms.STATUS_PENDING -> Telephony.Sms.STATUS_COMPLETE
                raw < Telephony.Sms.STATUS_FAILED -> Telephony.Sms.STATUS_PENDING
                else -> Telephony.Sms.STATUS_FAILED
            }
        }
    }
}
