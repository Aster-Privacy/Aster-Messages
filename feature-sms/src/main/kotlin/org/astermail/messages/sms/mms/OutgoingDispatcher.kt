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

import android.net.Uri
import kotlinx.coroutines.flow.first
import org.astermail.messages.sms.send.SendResult
import org.astermail.messages.sms.send.SmsSender
import org.astermail.messages.sms.settings.AppSettings

class OutgoingDispatcher(
    private val settings: AppSettings,
    private val sms_sender: SmsSender,
    private val mms_sender: MmsSender,
) {
    suspend fun send(
        recipients: List<String>,
        text: String?,
        attachments: List<Uri>,
        sub_id: Int,
        thread_id: Long?,
        delivery_report: Boolean,
        subject: String? = null,
    ): SendResult {
        val prefs = settings.state.first()
        val route = OutgoingRouter.route(recipients, text, attachments.size, subject, prefs.group_mms)
        return when (route) {
            OutgoingRoute.mms_single -> mms_sender.send(recipients, text, attachments, sub_id, thread_id, subject, delivery_report = delivery_report)
            OutgoingRoute.sms_each -> send_sms_each(recipients, text.orEmpty(), sub_id, thread_id, delivery_report)
            OutgoingRoute.mms_each -> send_mms_each(recipients, text, attachments, sub_id, thread_id, subject, delivery_report)
        }
    }

    private suspend fun send_mms_each(
        recipients: List<String>,
        text: String?,
        attachments: List<Uri>,
        sub_id: Int,
        thread_id: Long?,
        subject: String?,
        delivery_report: Boolean,
    ): SendResult {
        val targets = recipients.filter { it.isNotBlank() }
        if (targets.isEmpty()) return SendResult.Failed(MmsSender.reason_empty)
        var queued: SendResult.Queued? = null
        var failed: SendResult.Failed? = null
        val failed_targets = ArrayList<String>()
        for (target in targets) {
            when (val result = mms_sender.send(listOf(target), text, attachments, sub_id, null, subject, delivery_report = delivery_report)) {
                is SendResult.Queued -> queued = result
                is SendResult.Failed -> {
                    if (failed == null) failed = result
                    failed_targets.add(target)
                }
            }
        }
        val group_thread = thread_id?.takeIf { it > 0 }
        return queued?.let { it.copy(thread_id = group_thread ?: it.thread_id, failed_recipients = failed_targets, fan_out = true) }
            ?: failed
            ?: SendResult.Failed(MmsSender.reason_empty)
    }

    private suspend fun send_sms_each(recipients: List<String>, body: String, sub_id: Int, thread_id: Long?, delivery_report: Boolean): SendResult {
        val targets = recipients.filter { it.isNotBlank() }
        if (targets.isEmpty()) return SendResult.Failed(MmsSender.reason_empty)
        if (targets.size == 1) return sms_sender.send_text(targets[0], body, sub_id, thread_id, delivery_report)
        var queued: SendResult.Queued? = null
        var failed: SendResult.Failed? = null
        val failed_targets = ArrayList<String>()
        for (target in targets) {
            when (val result = sms_sender.send_text(target, body, sub_id, null, delivery_report)) {
                is SendResult.Queued -> queued = result
                is SendResult.Failed -> {
                    if (failed == null) failed = result
                    failed_targets.add(target)
                }
            }
        }
        val group_thread = thread_id?.takeIf { it > 0 }
        return queued?.let { it.copy(thread_id = group_thread ?: it.thread_id, failed_recipients = failed_targets, fan_out = true) }
            ?: failed
            ?: SendResult.Failed(MmsSender.reason_empty)
    }
}
