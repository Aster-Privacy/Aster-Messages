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

package org.astermail.messages.sms.send

import android.content.Context
import android.net.Uri
import android.telephony.SmsManager
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import org.astermail.android.design.feedback.AsterFeedback
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.model.DeliveryState
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.model.MessageBox
import org.astermail.messages.sms.settings.AppSettingsState
import org.astermail.messages.sms.settings.ParityPrefs
import org.astermail.messages.sms.settings.simple_characters
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.count_segments

object SendRouting {
    fun use_mms_for_length(
        recipients: Int,
        text: String?,
        attachments: Int,
        user_threshold: Int,
        carrier_threshold: Int,
    ): Boolean {
        if (attachments > 0 || recipients <= 0 || text.isNullOrEmpty()) return false
        return MmsConversion.should_convert(count_segments(text).segments, user_threshold, carrier_threshold)
    }
}

class SendPipeline(private val graph: SmsGraph) {
    private val context: Context = graph.app_context
    private val mms_guard = DispatchGuard()

    val prefs = SendPrefs(context)

    private val prefs_state: StateFlow<SendPrefsState?> = prefs.state.stateIn(graph.scope, SharingStarted.Eagerly, null)

    private val settings_state: StateFlow<AppSettingsState?> = graph.settings.state.stateIn(graph.scope, SharingStarted.Eagerly, null)

    private val carrier_thresholds = ConcurrentHashMap<Int, Int>()

    private suspend fun send_prefs(): SendPrefsState = prefs_state.value ?: prefs.state.first()

    private suspend fun app_settings(): AppSettingsState = settings_state.value ?: graph.settings.state.first()

    val undo_queue = UndoSendQueue(
        scope = graph.scope,
        journal = PrefsUndoJournal(context.getSharedPreferences(journal_name, Context.MODE_PRIVATE)),
        io = Dispatchers.IO,
        dispatch = { request -> dispatch_now(request) },
    )

    fun is_default_sms_app(): Boolean = graph.sender.is_default_sms_app()

    private fun prepared(original: OutgoingRequest): OutgoingRequest =
        original.text?.let { original.copy(text = ParityPrefs.outgoing_text(context, it)) } ?: original

    suspend fun submit(original: OutgoingRequest): UndoTicket {
        val request = prepared(original)
        val window = if (request.is_empty || !is_default_sms_app()) 0L else send_prefs().effective_undo_window_ms
        if (window > 0L) UndoRecoveryWorker.schedule(context, window)
        return undo_queue.submit(request, window)
    }

    fun undo(token: Long): OutgoingRequest? = undo_queue.undo(token)

    suspend fun dispatch_now(request: OutgoingRequest): SendResult {
        if (request.is_empty) return SendResult.Failed(SmsSender.reason_empty)
        val result = route(request)
        report(result)
        if (result is SendResult.Queued) graph.conversations.refresh()
        return result
    }

    suspend fun send_in_background(original: OutgoingRequest): SendResult {
        val request = prepared(original)
        if (request.is_empty) return SendResult.Failed(SmsSender.reason_empty)
        val result = route(request)
        if (result is SendResult.Queued) graph.conversations.refresh()
        return result
    }

    private suspend fun route(request: OutgoingRequest): SendResult {
        if (!is_default_sms_app()) return SendResult.Failed(SmsSender.reason_not_default)
        val settings = app_settings()
        val delivery = request.delivery_report || settings.delivery_reports
        val uris = request.attachments.map(Uri::parse)
        val as_mms = will_send_as_mms(request)
        val result = try {
            if (as_mms) {
                graph.mms_sender.send(request.recipients, request.text, uris, request.sub_id, request.thread_id.takeIf { it > 0 }, request.subject, delivery_report = delivery)
            } else {
                graph.outgoing.send(request.recipients, request.text, uris, request.sub_id, request.thread_id.takeIf { it > 0 }, delivery, request.subject)
            }
        } catch (e: SecurityException) {
            SafeLog.w("send denied", e)
            SendResult.Failed(if (is_default_sms_app()) SmsSender.reason_denied else SmsSender.reason_not_default)
        }
        return result
    }

    suspend fun will_send_as_mms(request: OutgoingRequest): Boolean {
        val text = request.text
        if (request.attachments.isNotEmpty() || request.recipients.isEmpty() || text.isNullOrEmpty()) return false
        return converts_long_text(count_segments(text).segments, request.recipients.count { it.isNotBlank() }, request.sub_id)
    }

    suspend fun converts_long_text(segments: Int, recipient_count: Int, sub_id: Int): Boolean {
        if (segments <= 1 || recipient_count <= 0) return false
        if (recipient_count > 1 && !app_settings().group_mms) return false
        return MmsConversion.should_convert(segments, long_text_part_limit(sub_id), 0)
    }

    suspend fun long_text_part_limit(sub_id: Int): Int {
        val user = send_prefs().mms_threshold
        if (user == MmsConversion.threshold_never) return MmsConversion.threshold_never
        return if (user == MmsConversion.threshold_carrier) carrier_mms_threshold(sub_id).coerceAtLeast(0) else user
    }

    suspend fun carrier_mms_threshold(sub_id: Int): Int {
        carrier_thresholds[sub_id]?.let { return it }
        val loaded = load_carrier_mms_threshold(sub_id)
        carrier_thresholds[sub_id] = loaded
        return loaded
    }

    private suspend fun load_carrier_mms_threshold(sub_id: Int): Int = withContext(Dispatchers.IO) {
        try {
            val values = graph.sender.sms_manager_for(sub_id).carrierConfigValues
            values?.getInt(SmsManager.MMS_CONFIG_SMS_TO_MMS_TEXT_THRESHOLD, -1)?.takeIf { it > 0 } ?: 0
        } catch (e: SecurityException) {
            SafeLog.w("carrier threshold denied", e)
            0
        } catch (e: RuntimeException) {
            SafeLog.w("carrier threshold unavailable", e)
            0
        }
    }

    suspend fun retry(message: Message): Boolean {
        if (!is_default_sms_app()) return false
        if (!message.is_outgoing) return false
        val ok = if (message.is_mms) retry_mms(message) else retry_sms(message)
        if (ok) {
            AsterFeedback.message_sent("retry:" + message.key)
            graph.conversations.refresh()
        }
        return ok
    }

    private suspend fun retry_sms(message: Message): Boolean {
        if (!SmsSender.is_resendable(message.box, message.delivery)) return false
        SendRetry.forget(context, message.id)
        return graph.sender.retry(message.id)
    }

    private suspend fun retry_mms(message: Message): Boolean {
        if (message.box != MessageBox.failed && message.delivery != DeliveryState.failed) return false
        if (!mms_guard.try_acquire(message.id)) return false
        return try {
            DeliveryReports.reset(context, message.id, is_mms = true)
            graph.mms_sender.retry(message.id)
        } finally {
            mms_guard.release(message.id)
        }
    }

    fun recover() {
        undo_queue.recover { entry -> recover_entry(entry) }
    }

    suspend fun recover_now() {
        undo_queue.recover_now { entry -> recover_entry(entry) }
    }

    private suspend fun recover_entry(entry: UndoJournalEntry): Boolean {
        val request = entry.request
        if (request.is_empty) return true
        if (UndoRecovery.keep_as_draft(entry, System.currentTimeMillis())) {
            when (save_as_draft(request)) {
                true -> return true
                null -> return false
                false -> Unit
            }
        }
        val result = dispatch_now(request)
        if (result is SendResult.Queued) clear_sent_draft(request, result)
        if (result !is SendResult.Failed) return true
        if (result.reason == SmsSender.reason_not_default) return false
        return save_as_draft(request) != null || UndoRecovery.is_abandoned(entry, System.currentTimeMillis())
    }

    private suspend fun save_as_draft(request: OutgoingRequest): Boolean? = withContext(Dispatchers.IO) {
        val text = request.text?.takeIf { it.isNotBlank() } ?: return@withContext false
        val targets = request.recipients.filter { it.isNotBlank() }
        if (targets.isEmpty()) return@withContext false
        val thread_id = graph.repository.live_thread_id(request.thread_id, targets)
        if (thread_id <= 0) return@withContext false
        val existing = graph.repository.draft_for(thread_id)
        if (!existing.isNullOrBlank() && !covers_draft(text, existing)) return@withContext null
        graph.repository.save_draft(thread_id, targets.first(), text)
        graph.conversations.refresh()
        true
    }

    private suspend fun clear_sent_draft(request: OutgoingRequest, result: SendResult.Queued) = withContext(Dispatchers.IO) {
        val thread_id = if (result.fan_out) request.thread_id else result.thread_id
        val address = request.recipients.firstOrNull { it.isNotBlank() }
        if (thread_id <= 0 || address == null) return@withContext
        val stored = graph.repository.draft_for(thread_id).orEmpty()
        if (stored.isBlank() || !covers_draft(request.text.orEmpty(), stored)) return@withContext
        graph.repository.save_draft(thread_id, address, "")
        graph.conversations.refresh()
    }

    private fun covers_draft(sent: String, stored: String): Boolean {
        val body = sent.trim()
        val draft = stored.trim()
        return covers_exact(body, draft) || covers_exact(body, simple_characters.apply(draft).trim())
    }

    private fun covers_exact(body: String, draft: String): Boolean {
        if (body == draft) return true
        if (!body.endsWith("\n" + draft)) return false
        val quote = body.dropLast(draft.length + 1)
        return quote.length >= 2 && quote.startsWith("\"") && quote.endsWith("\"")
    }

    private fun report(result: SendResult) {
        when (result) {
            is SendResult.Queued -> AsterFeedback.message_sent("send:" + result.message_id)
            is SendResult.Failed -> AsterFeedback.message_failed()
        }
    }

    companion object {
        const val journal_name = "undo_send_journal"
    }
}

object UndoRecovery {
    const val overdue_ms = 600_000L
    const val abandon_ms = 24 * 60 * 60_000L

    fun keep_as_draft(entry: UndoJournalEntry, now: Long): Boolean =
        entry.request.attachments.isEmpty() && now - entry.dispatch_at > overdue_ms

    fun is_abandoned(entry: UndoJournalEntry, now: Long): Boolean = now - entry.dispatch_at > abandon_ms
}

object SendServices {
    @Volatile
    private var instance: SendPipeline? = null

    fun pipeline(graph: SmsGraph): SendPipeline = instance ?: synchronized(this) {
        instance ?: SendPipeline(graph).also {
            instance = it
            it.recover()
        }
    }
}

val SmsGraph.send_pipeline: SendPipeline
    get() = SendServices.pipeline(this)
