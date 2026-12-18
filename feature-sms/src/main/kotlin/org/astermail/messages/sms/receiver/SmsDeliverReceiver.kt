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
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.data.IncomingArchive
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.mms.MmsInboundFilter
import org.astermail.messages.sms.settings.LocalPrefs
import org.astermail.messages.sms.settings.ParityPrefs
import org.astermail.messages.sms.spam.SpamScorer
import org.astermail.messages.sms.spam.SpamStore
import org.astermail.messages.sms.spam.spam_input
import org.astermail.messages.sms.util.SafeLog

class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return
        val pending = goAsync()
        val graph = SmsGraph.from(context)
        val sub_id = intent.getIntExtra("subscription", -1)
        val address = messages.firstNotNullOfOrNull { sender_address(it.originatingAddress, it.displayOriginatingAddress) }
            ?: SmsRepository.unknown_sender_address
        val body = messages.joinToString(separator = "") { message_text(it.messageBody, it.displayMessageBody) }
        val date_sent = messages.firstOrNull()?.timestampMillis ?: 0L
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                handle(graph, address, body, date_sent, sub_id)
            } catch (e: CancellationException) {
                SafeLog.e("inbound handling canceled from ${SafeLog.redact_address(address)}", e)
            } catch (e: Throwable) {
                SafeLog.e("inbound handling failed from ${SafeLog.redact_address(address)}", e)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(graph: SmsGraph, address: String, body: String, date_sent: Long, sub_id: Int) {
        val now = System.currentTimeMillis()
        val duplicate = guarded(false, "dedupe") { graph.repository.find_duplicate_inbox(address, body, date_sent) }
        if (duplicate) {
            SafeLog.d("duplicate inbound dropped from ${SafeLog.redact_address(address)}")
            return
        }
        val blocked = MmsInboundFilter.checked_block({
            withTimeoutOrNull(step_timeout_ms) { graph.blocks.is_blocked_incoming(address, body) }
        }) { ParityPrefs.blocks_body(graph.app_context, body) }
        val prior = guarded(null, "archive check") { IncomingArchive.prior_state(graph.repository, address) }
        val uri = store(graph, address, body, now, date_sent, sub_id, blocked)
        if (uri == null) {
            SafeLog.e("inbound store failed from ${SafeLog.redact_address(address)}")
            return
        }
        if (prior != null && prior.second) {
            guarded(Unit, "archive settle") {
                val thread_id = graph.repository.thread_id_of_message(ContentUris.parseId(uri), false) ?: prior.first
                IncomingArchive.settle(graph.repository, thread_id, true, LocalPrefs.keep_archived(graph.app_context), blocked)
            }
        }
        try {
            graph.conversations.refresh()
            if (blocked) {
                SafeLog.d("blocked inbound stored silently")
                return
            }
            val stored = graph.repository.message_by_id(ContentUris.parseId(uri)) ?: return
            if (guarded(false, "spam check") { looks_like_spam(graph, address, body, stored.thread_id) }) {
                SafeLog.d("spam inbound stored silently")
                return
            }
            graph.notifier.notify_incoming(stored)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SafeLog.e("inbound notify failed", e)
        }
    }

    private suspend fun looks_like_spam(graph: SmsGraph, address: String, body: String, thread_id: Long): Boolean {
        val spam = SpamStore.snapshot(graph.app_context)
        if (spam.is_not_spam(address)) return false
        if (spam.is_marked_spam(address)) return true
        if (!spam.detect_spam) return false
        val conversation = graph.conversations.conversation(thread_id)
        if (conversation?.is_known_contact == true) return false
        if (graph.contacts.lookup(address) != null) return false
        if (conversation != null && (conversation.is_group || conversation.recipients.size != 1)) {
            return MmsInboundFilter.group_receive_spam(graph, spam, conversation.recipients, body, thread_id)
        }
        if (graph.tabs.is_marked_known(address)) return false
        if (has_outgoing(graph, thread_id)) return false
        return SpamScorer.score(spam_input(address = address, body = body)).is_spam
    }

    private fun has_outgoing(graph: SmsGraph, thread_id: Long): Boolean {
        if (thread_id <= 0) return false
        val types = listOf(
            Telephony.Sms.MESSAGE_TYPE_SENT, Telephony.Sms.MESSAGE_TYPE_OUTBOX,
            Telephony.Sms.MESSAGE_TYPE_FAILED, Telephony.Sms.MESSAGE_TYPE_QUEUED,
        ).joinToString(",")
        val sent_sms = graph.repository.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms._ID),
            "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.TYPE} IN ($types)",
            arrayOf(thread_id.toString()),
            null,
        ) { cursor -> cursor.moveToFirst() } ?: true
        if (sent_sms) return true
        val boxes = listOf(Telephony.Mms.MESSAGE_BOX_SENT, Telephony.Mms.MESSAGE_BOX_OUTBOX).joinToString(",")
        return graph.repository.query(
            Telephony.Mms.CONTENT_URI,
            arrayOf(Telephony.Mms._ID),
            "${Telephony.Mms.THREAD_ID}=? AND ${Telephony.Mms.MESSAGE_BOX} IN ($boxes)",
            arrayOf(thread_id.toString()),
            null,
        ) { cursor -> cursor.moveToFirst() } ?: true
    }

    private fun store(graph: SmsGraph, address: String, body: String, now: Long, date_sent: Long, sub_id: Int, blocked: Boolean): Uri? {
        val first = try {
            graph.repository.insert_inbox(address, body, now, date_sent, sub_id, read = blocked)
        } catch (e: Exception) {
            SafeLog.e("inbox insert threw", e)
            null
        }
        if (first != null) return first
        return try {
            graph.repository.insert_inbox(address, body, now, date_sent, -1, read = blocked)
        } catch (e: Exception) {
            SafeLog.e("inbox fallback insert threw", e)
            null
        }
    }

    private suspend fun <T> guarded(fallback: T, label: String, block: suspend () -> T): T = try {
        withTimeoutOrNull(step_timeout_ms) { block() } ?: fallback.also { SafeLog.w("inbound $label timed out") }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SafeLog.w("inbound $label failed", e)
        fallback
    }

    companion object {
        const val step_timeout_ms = 3_000L

        fun sender_address(originating: String?, display: String?): String? =
            originating?.takeIf { it.isNotBlank() } ?: display?.takeIf { it.isNotBlank() && !it.contains('@') }

        fun message_text(raw: String?, display: String?): String = raw ?: display.orEmpty()
    }
}
