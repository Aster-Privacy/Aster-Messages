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

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.model.message_key
import org.astermail.messages.sms.notify.MessageNotifier
import org.astermail.messages.sms.send.OutgoingRequest
import org.astermail.messages.sms.send.SendResult
import org.astermail.messages.sms.send.send_pipeline
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.all_alphanumeric_senders

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == action_retry_scheduled) {
            if (needs_unlocked_device(context, intent.action)) {
                SafeLog.w("notification action ignored while the device is locked")
                return
            }
            retry_scheduled(context, intent.getLongExtra(extra_scheduled_id, -1L))
            return
        }
        val thread_id = intent.getLongExtra(extra_thread_id, -1L)
        if (thread_id < 0) return
        if (needs_unlocked_device(context, intent.action)) {
            SafeLog.w("notification action ignored while the device is locked")
            return
        }
        val pending = goAsync()
        val graph = SmsGraph.from(context)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    action_reply -> {
                        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(key_reply_text)?.toString().orEmpty()
                        val address = intent.getStringExtra(extra_address).orEmpty()
                        if (text.isNotBlank() && (address.isNotBlank() || thread_id > 0)) {
                            send_reply(graph, thread_id, address, text)
                        } else {
                            graph.notifier.cancel_thread(thread_id)
                        }
                    }
                    action_mark_read -> {
                        graph.repository.mark_thread_read(thread_id)
                        graph.notifier.cancel_thread(thread_id)
                    }
                    action_delete -> {
                        delete_targets(intent).forEach { (id, is_mms) ->
                            if (graph.repository.delete_message(id, is_mms)) graph.starred.forget(message_key(id, is_mms))
                        }
                        graph.notifier.cancel_thread(thread_id)
                    }
                    action_dismissed -> graph.notifier.on_dismissed(thread_id)
                }
                graph.conversations.refresh()
            } catch (e: CancellationException) {
                SafeLog.w("notification action canceled", e)
            } catch (e: Exception) {
                SafeLog.e("notification action failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private fun delete_targets(intent: Intent): List<Pair<Long, Boolean>> {
        val ids = intent.getLongArrayExtra(extra_message_ids)
        val flags = intent.getBooleanArrayExtra(extra_mms_flags)
        if (ids != null && flags != null && ids.size == flags.size && ids.size <= max_delete_targets) {
            return ids.indices.filter { ids[it] > 0 }.map { ids[it] to flags[it] }.distinct()
        }
        val single = intent.getLongExtra(extra_message_id, -1L)
        return if (single > 0) listOf(single to intent.getBooleanExtra(extra_is_mms, false)) else emptyList()
    }

    private fun needs_unlocked_device(context: Context, action: String?): Boolean {
        val lock_on = app_lock_on(context)
        val device_locked = { context.getSystemService(KeyguardManager::class.java)?.isDeviceLocked != false }
        return !action_allowed(action, lock_on, device_locked)
    }

    private fun app_lock_on(context: Context): Boolean = try {
        MessageNotifier.read_app_lock_enabled(context)
    } catch (e: RuntimeException) {
        true
    }

    private suspend fun send_reply(graph: SmsGraph, thread_id: Long, address: String, text: String) {
        val result = try {
            val members = if (thread_id > 0) graph.repository.thread_members(thread_id) else emptyList()
            val recipients = members.ifEmpty { listOf(address) }.filter { it.isNotBlank() }
            if (all_alphanumeric_senders(recipients)) return
            val sub_id = graph.sims.resolve_sub_id(thread_id)
            graph.send_pipeline.send_in_background(OutgoingRequest(recipients, text, sub_id = sub_id, thread_id = thread_id.coerceAtLeast(0L)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SafeLog.e("notification reply threw", e)
            SendResult.Failed("exception")
        }
        when (result) {
            is SendResult.Queued -> {
                graph.repository.mark_thread_read(thread_id)
                graph.notifier.append_own_reply(thread_id, text)
                if (result.failed_recipients.isNotEmpty()) graph.notifier.notify_reply_failed(thread_id)
            }
            is SendResult.Failed -> {
                SafeLog.w("notification reply failed: ${result.reason}")
                graph.notifier.cancel_thread(thread_id)
                graph.notifier.notify_reply_failed(thread_id)
            }
        }
    }

    private fun retry_scheduled(context: Context, id: Long) {
        if (id < 0) return
        val pending = goAsync()
        val graph = SmsGraph.from(context)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                graph.notifier.cancel_scheduled(id)
                if (!graph.scheduled.retry(id)) SafeLog.w("scheduled retry skipped for $id")
            } catch (e: CancellationException) {
                SafeLog.w("scheduled retry canceled", e)
            } catch (e: Exception) {
                SafeLog.e("scheduled retry failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        fun action_allowed(action: String?, app_lock_on: Boolean, device_locked: () -> Boolean): Boolean {
            val acts = action == action_delete || action == action_reply || action == action_mark_read || action == action_retry_scheduled
            if (!acts) return true
            if (app_lock_on) return false
            return action != action_delete || !device_locked()
        }

        const val action_reply = "org.astermail.messages.action.NOTIFICATION_REPLY"
        const val action_mark_read = "org.astermail.messages.action.NOTIFICATION_MARK_READ"
        const val action_dismissed = "org.astermail.messages.action.NOTIFICATION_DISMISSED"
        const val action_delete = "org.astermail.messages.action.NOTIFICATION_DELETE"
        const val action_retry_scheduled = "org.astermail.messages.action.RETRY_SCHEDULED"
        const val extra_thread_id = "org.astermail.messages.extra.THREAD_ID"
        const val extra_address = "org.astermail.messages.extra.ADDRESS"
        const val extra_message_id = "org.astermail.messages.extra.MESSAGE_ID"
        const val extra_is_mms = "org.astermail.messages.extra.IS_MMS"
        const val extra_message_ids = "org.astermail.messages.extra.MESSAGE_IDS"
        const val extra_mms_flags = "org.astermail.messages.extra.MMS_FLAGS"
        private const val max_delete_targets = 50
        const val extra_scheduled_id = "org.astermail.messages.extra.SCHEDULED_ID"
        const val key_reply_text = "reply_text"
    }
}
