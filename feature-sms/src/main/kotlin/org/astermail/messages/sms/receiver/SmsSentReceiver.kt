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

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SmsManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.astermail.android.design.feedback.AsterFeedback
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.send.RetryPolicy
import org.astermail.messages.sms.send.SendRetry
import org.astermail.messages.sms.send.SmsSender
import org.astermail.messages.sms.util.SafeLog

class SmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != action) return
        val message_id = intent.getLongExtra(SmsSender.extra_message_id, -1L)
        if (message_id < 0) return
        val index = intent.getIntExtra(SmsSender.extra_part_index, 0)
        val count = intent.getIntExtra(SmsSender.extra_part_count, 1)
        val result = resultCode
        val pending = goAsync()
        val graph = SmsGraph.from(context)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when {
                    result == Activity.RESULT_OK -> {
                        if (index == count - 1) {
                            val current = graph.repository.message_by_id(message_id)
                            if (current != null && SmsSender.accepts_sent_result(current.box, current.error_code)) {
                                graph.repository.update_sms_type(message_id, Telephony.Sms.MESSAGE_TYPE_SENT)
                                SendRetry.ledger(context).clear(message_id)
                            }
                        }
                    }
                    else -> {
                        val code = when (result) {
                            SmsManager.RESULT_ERROR_RADIO_OFF -> SmsSender.error_code_radio_off
                            SmsManager.RESULT_ERROR_NO_SERVICE -> SmsSender.error_code_no_service
                            SmsManager.RESULT_ERROR_NULL_PDU -> SmsSender.error_code_invalid
                            else -> SmsSender.error_code_generic
                        }
                        graph.repository.update_sms_type(message_id, Telephony.Sms.MESSAGE_TYPE_FAILED, code)
                        SafeLog.w("send part $index/$count failed with result $result")
                        val retrying = RetryPolicy.is_transient(code) && SendRetry.on_send_failed(context, message_id, code)
                        if (!retrying) {
                            AsterFeedback.message_failed("sms:$message_id")
                            graph.notifier.notify_send_failed(message_id)
                        }
                    }
                }
                graph.conversations.refresh()
            } catch (e: CancellationException) {
                SafeLog.e("sent result handling canceled", e)
            } catch (e: Throwable) {
                SafeLog.e("sent result handling failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val action = "org.astermail.messages.action.SMS_SENT"
    }
}
