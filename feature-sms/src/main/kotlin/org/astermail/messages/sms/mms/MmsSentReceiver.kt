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

package org.astermail.messages.sms.mms

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import android.telephony.SmsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.send.SmsSender
import org.astermail.messages.sms.util.SafeLog
import java.io.File

class MmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == action_acknowledged) {
            MmsFiles.release(context, mms_cache_file(context, intent.getStringExtra(extra_file)))
            return
        }
        if (intent.action != action) return
        val message_id = intent.getLongExtra(extra_message_id, -1L)
        if (message_id <= 0) return
        val path = mms_cache_file(context, intent.getStringExtra(extra_file))
        val result_code = resultCode
        val conf_bytes = intent.getByteArrayExtra(SmsManager.EXTRA_MMS_DATA)
        val pending = goAsync()
        val graph = SmsGraph.from(context)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            var recorded = false
            try {
                handle(graph, message_id, result_code, conf_bytes)
                recorded = true
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                SafeLog.w("mms sent handling failed", e)
            } finally {
                if (recorded) MmsFiles.release(context, path)
                pending.finish()
            }
        }
    }

    private fun handle(graph: SmsGraph, message_id: Long, result_code: Int, conf_bytes: ByteArray?) {
        val store = graph.mms_store
        val conf = conf_bytes?.let { MmsPdu.parse_send_conf(it) }
        val accepted = result_code == Activity.RESULT_OK &&
            (conf == null || conf.response_status == MmsPduConstants.response_status_ok)
        val error = if (accepted) 0 else error_code_for(result_code, conf?.response_status)
        val failed_now = record_result(store, message_id, accepted, error, conf?.message_id)
        if (accepted) {
            SafeLog.d("mms $message_id sent")
        } else {
            SafeLog.w("mms $message_id failed with result $result_code status ${conf?.response_status}")
            if (failed_now) graph.mms_reader.message_by_id(message_id)?.let { graph.notifier.notify_send_failed(it) }
        }
        graph.conversations.refresh()
    }

    companion object {
        const val action = "org.astermail.messages.action.MMS_SENT"
        const val action_acknowledged = "org.astermail.messages.action.MMS_ACKNOWLEDGED"
        const val extra_message_id = "org.astermail.messages.extra.MMS_MESSAGE_ID"
        const val extra_file = "org.astermail.messages.extra.MMS_FILE"
        private const val mms_error_invalid_subscription = 9
        private const val mms_error_inactive_subscription = 10
        private const val mms_error_data_disabled = 11

        internal fun record_result(store: MmsStore, message_id: Long, accepted: Boolean, error: Int, token: String?): Boolean {
            if (accepted) {
                store.update_box(message_id, Telephony.Mms.MESSAGE_BOX_SENT, 0, token)
                return false
            }
            return store.update_box(message_id, MmsStore.box_failed, error, only_if_box = Telephony.Mms.MESSAGE_BOX_OUTBOX)
        }

        fun pdu_file_name(message_id: Long, attempt_ms: Long): String = "send_${message_id}_$attempt_ms.pdu"

        fun error_code_for(result_code: Int, response_status: Int?): Int {
            if (result_code != Activity.RESULT_OK) {
                return when (result_code) {
                    SmsManager.MMS_ERROR_NO_DATA_NETWORK,
                    SmsManager.MMS_ERROR_UNABLE_CONNECT_MMS,
                    mms_error_inactive_subscription,
                    mms_error_data_disabled,
                    -> SmsSender.error_code_no_service
                    SmsManager.MMS_ERROR_INVALID_APN,
                    SmsManager.MMS_ERROR_CONFIGURATION_ERROR,
                    mms_error_invalid_subscription,
                    -> SmsSender.error_code_invalid
                    else -> SmsSender.error_code_generic
                }
            }
            return when {
                response_status == null -> SmsSender.error_code_generic
                response_status >= 0xE0 -> SmsSender.error_code_invalid
                else -> SmsSender.error_code_generic
            }
        }

        fun pending(context: Context, message_id: Long, path: String): PendingIntent {
            val intent = Intent(context, MmsSentReceiver::class.java).apply {
                this.action = MmsSentReceiver.action
                putExtra(extra_message_id, message_id)
                putExtra(extra_file, path)
                data = Uri.parse("aster-mms://sent/$message_id/${File(path).name}")
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            return PendingIntent.getBroadcast(context, (message_id % 1_000_000).toInt(), intent, flags)
        }

        fun pending_acknowledge(context: Context, message_id: Long, path: String): PendingIntent {
            val intent = Intent(context, MmsSentReceiver::class.java).apply {
                this.action = action_acknowledged
                putExtra(extra_file, path)
                data = Uri.parse("aster-mms://acknowledged/$message_id")
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getBroadcast(context, (message_id % 1_000_000).toInt(), intent, flags)
        }
    }
}
