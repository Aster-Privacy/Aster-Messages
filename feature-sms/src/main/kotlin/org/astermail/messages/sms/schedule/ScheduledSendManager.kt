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

package org.astermail.messages.sms.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.ScheduledSend
import org.astermail.messages.sms.data.ConversationStore
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.local.ScheduledMessageDao
import org.astermail.messages.sms.local.ScheduledMessageEntity
import org.astermail.messages.sms.send.SendResult
import org.astermail.messages.sms.send.SmsSender
import org.astermail.messages.sms.settings.AppSettings
import org.astermail.messages.sms.settings.ParityPrefs
import org.astermail.messages.sms.util.SafeLog
import java.util.concurrent.TimeUnit

interface ScheduledMmsSender {
    suspend fun send(recipients: List<String>, body: String, attachments: List<String>, sub_id: Int, thread_id: Long?, subject: String? = null): SendResult
}

class ScheduledSendManager(
    private val context: Context,
    private val dao: ScheduledMessageDao,
    private val sender: SmsSender,
    private val repository: SmsRepository,
    private val settings: AppSettings,
    private val conversations: ConversationStore,
) : ScheduledSend {
    @Volatile
    var mms_sender: ScheduledMmsSender? = null

    @Volatile
    var converts_long_text: (suspend (text: String, recipient_count: Int, sub_id: Int) -> Boolean)? = null

    @Volatile
    var on_failed: ((ScheduledMessage, Boolean) -> Unit)? = null

    @Volatile
    var on_cleared: ((Long) -> Unit)? = null

    suspend fun schedule(
        recipients: List<String>,
        body: String,
        attachments: List<String>,
        sub_id: Int,
        send_at: Long,
        subject: String? = null,
        quote: String? = null,
    ): Long = withContext(Dispatchers.IO + NonCancellable) {
        val cleaned = recipients.map { it.trim() }.filter { it.isNotEmpty() }
        require(cleaned.isNotEmpty()) { "recipients" }
        require(body.isNotBlank() || attachments.isNotEmpty()) { "body" }
        val thread_id = ScheduleCodec.require_thread(repository.get_or_create_thread_id(cleaned))
        val now = System.currentTimeMillis()
        val id = dao.upsert(
            ScheduledMessageEntity(
                thread_id = thread_id,
                recipients_json = ScheduleCodec.encode_list(cleaned),
                body = body,
                attachments_json = ScheduleCodec.encode_list(attachments),
                sub_id = sub_id,
                send_at = send_at,
                state = ScheduledState.pending.name,
                created_at = now,
                state_changed_at = now,
                subject = subject?.trim().orEmpty(),
                quote = quote.orEmpty(),
            ),
        )
        adopt_attachments(id, attachments)
        enqueue(id, send_at)
        SafeLog.d("scheduled message $id")
        id
    }

    suspend fun cancel(id: Long): Boolean = withContext(Dispatchers.IO + NonCancellable) {
        val canceled = ScheduledState.canceled.name
        repeat(cancel_attempts) {
            val now = System.currentTimeMillis()
            val held = dao.transition(id, ScheduledState.pending.name, canceled, now) == 1 ||
                dao.transition(id, ScheduledState.failed.name, canceled, now) == 1
            if (held) {
                discard(id)
                return@withContext true
            }
            val row = dao.get(id)
            if (row == null || row.state == canceled) {
                discard(id)
                return@withContext true
            }
            if (row.state == ScheduledState.sent.name) return@withContext false
            if (row.state == ScheduledState.sending.name) {
                if (now - row.state_changed_at < stuck_sending_ms) return@withContext false
                if (dao.transition(id, ScheduledState.sending.name, canceled, now) == 1) {
                    discard(id)
                    return@withContext true
                }
            }
        }
        false
    }

    suspend fun cancel_thread(thread_id: Long): Int = withContext(Dispatchers.IO + NonCancellable) {
        ScheduleCodec.ids_for_thread(dao.retained(), thread_id).count { cancel(it) }
    }

    suspend fun cancel_threads(thread_ids: Collection<Long>): Int = withContext(Dispatchers.IO + NonCancellable) {
        if (thread_ids.isEmpty()) 0 else ScheduleCodec.ids_for_threads(dao.retained(), thread_ids).count { cancel(it) }
    }

    private suspend fun discard(id: Long) {
        cancel_jobs(id)
        dao.delete(id)
        ScheduledAttachments.release(context, id)
        on_cleared?.invoke(id)
    }

    suspend fun update(id: Long, body: String, send_at: Long, sub_id: Int? = null): Boolean = withContext(Dispatchers.IO) {
        val row = dao.get(id) ?: return@withContext false
        if (row.state != ScheduledState.pending.name) return@withContext false
        if (body.isBlank() && ScheduleCodec.decode_list(row.attachments_json).isEmpty()) return@withContext false
        val now = System.currentTimeMillis()
        if (dao.transition(id, ScheduledState.pending.name, ScheduledState.sending.name, now) != 1) return@withContext false
        cancel_jobs(id)
        val fresh = dao.get(id) ?: row
        withContext(NonCancellable) {
            dao.upsert(
                fresh.copy(
                    body = body,
                    send_at = send_at,
                    sub_id = sub_id ?: fresh.sub_id,
                    state = ScheduledState.pending.name,
                    state_changed_at = now,
                ),
            )
            enqueue(id, send_at)
        }
        SafeLog.d("rescheduled message $id")
        true
    }

    suspend fun requeue_if_early(id: Long): Boolean = withContext(Dispatchers.IO) {
        val row = dao.get(id) ?: return@withContext false
        if (row.state != ScheduledState.pending.name) return@withContext false
        if (ScheduleCodec.is_due(row.send_at, System.currentTimeMillis())) return@withContext false
        enqueue(id, row.send_at)
        true
    }

    fun can_schedule_exact(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val manager = context.getSystemService(AlarmManager::class.java) ?: return false
        return manager.canScheduleExactAlarms()
    }

    fun exact_alarm_settings_intent(): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun pending(thread_id: Long): Flow<List<ScheduledMessage>> =
        dao.pending_for_thread(thread_id).map { rows -> rows.map(ScheduleCodec::to_model) }

    fun all_pending(): Flow<List<ScheduledMessage>> =
        dao.pending_flow().map { rows -> rows.map(ScheduleCodec::to_model) }

    suspend fun referenced_attachments(): List<String> = withContext(Dispatchers.IO) {
        dao.retained().flatMap { ScheduleCodec.decode_list(it.attachments_json) }
    }

    suspend fun get(id: Long): ScheduledMessage? = withContext(Dispatchers.IO) { dao.get(id)?.let(ScheduleCodec::to_model) }

    suspend fun send_now(id: Long): SendResult = withContext(Dispatchers.IO) {
        val entity = dao.get(id) ?: return@withContext SendResult.Failed(reason_missing)
        if (!claim(id)) return@withContext SendResult.Failed(reason_not_pending)
        cancel_jobs(id)
        send_claimed(dao.get(id) ?: entity, notify_failure = false)
    }

    suspend fun retry(id: Long): Boolean = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (dao.transition(id, ScheduledState.failed.name, ScheduledState.pending.name, now) != 1) return@withContext false
        on_cleared?.invoke(id)
        enqueue(id, now)
        true
    }

    suspend fun expire(id: Long) = withContext(Dispatchers.IO) {
        val row = dao.get(id) ?: return@withContext
        val now = System.currentTimeMillis()
        if (dao.transition(id, ScheduledState.pending.name, ScheduledState.failed.name, now) != 1) return@withContext
        SafeLog.w("scheduled message $id expired while waiting")
        notify_failed(ScheduleCodec.to_model(row), false)
        conversations.refresh_async()
    }

    override suspend fun reschedule_all() = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        dao.stuck_sending(now - stuck_sending_ms).forEach { row ->
            if (dao.transition(row.id, ScheduledState.sending.name, ScheduledState.failed.name, now) == 1) {
                SafeLog.w("scheduled message ${row.id} was stuck sending")
                notify_failed(ScheduleCodec.to_model(row), false)
            }
        }
        val rows = dao.pending()
        rows.forEach { row ->
            adopt_attachments(row.id, ScheduleCodec.decode_list(row.attachments_json))
            enqueue(row.id, row.send_at)
        }
        val cutoff = now - TimeUnit.DAYS.toMillis(retention_days)
        dao.finished_ids(cutoff).forEach { ScheduledAttachments.release(context, it) }
        dao.purge_finished(cutoff)
        if (rows.isNotEmpty()) SafeLog.d("rescheduled ${rows.size} messages")
    }

    suspend fun perform_send(id: Long, notify_failure: Boolean = true): SendResult = withContext(Dispatchers.IO) {
        val entity = dao.get(id) ?: return@withContext SendResult.Failed(reason_missing)
        if (!claim(id)) return@withContext SendResult.Failed(reason_not_pending)
        send_claimed(dao.get(id) ?: entity, notify_failure)
    }

    private suspend fun claim(id: Long): Boolean =
        dao.transition(id, ScheduledState.pending.name, ScheduledState.sending.name, System.currentTimeMillis()) == 1

    private suspend fun send_claimed(entity: ScheduledMessageEntity, notify_failure: Boolean): SendResult {
        val id = entity.id
        val message = ScheduleCodec.to_model(entity)
        val result = try {
            if (ScheduledAttachments.missing(message.attachments)) {
                SendResult.Failed(reason_attachment_missing)
            } else {
                withContext(NonCancellable) { dispatch(message, ScheduleCodec.decode_list(entity.sent_json)) }
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                dao.transition(id, ScheduledState.sending.name, ScheduledState.pending.name, System.currentTimeMillis())
            }
            throw e
        } catch (e: Exception) {
            SafeLog.e("scheduled send failed", e)
            SendResult.Failed(if (e is SecurityException) reason_denied else reason_error)
        }
        withContext(NonCancellable) { finish(message, result, notify_failure) }
        return result
    }

    private suspend fun finish(message: ScheduledMessage, result: SendResult, notify_failure: Boolean) {
        val now = System.currentTimeMillis()
        when (result) {
            is SendResult.Queued -> {
                dao.set_state(message.id, ScheduledState.sent.name, now)
                ScheduledAttachments.release(context, message.id)
                on_cleared?.invoke(message.id)
            }
            is SendResult.Failed -> {
                val marked = dao.transition(message.id, ScheduledState.sending.name, ScheduledState.failed.name, now) == 1
                SafeLog.w("scheduled send ${message.id} failed: ${result.reason}")
                if (marked && notify_failure) notify_failed(message, result.reason == reason_attachment_missing)
            }
        }
        conversations.refresh_async()
    }

    private fun notify_failed(message: ScheduledMessage, missing_attachment: Boolean) {
        try {
            on_failed?.invoke(message, missing_attachment)
        } catch (e: RuntimeException) {
            SafeLog.w("scheduled failure notice failed", e)
        }
    }

    private suspend fun dispatch(message: ScheduledMessage, sent: List<String>): SendResult {
        val prefs = settings.state.first()
        val sub_id = if (message.sub_id >= 0) message.sub_id else prefs.default_sub_id
        val group_mms = uses_group_mms(prefs.group_mms, message.recipients.size, sent.size)
        if (message.has_attachments || message.has_subject || group_mms || long_text_as_mms(message, sent, sub_id)) {
            return send_with_attachments(message, sub_id, sent)
        }
        val single_thread = if (message.recipients.size == 1) live_thread_id(message) else null
        return send_each(message, sent, sub_id, single_thread, prefs.delivery_reports)
    }

    suspend fun send_with_attachments(message: ScheduledMessage, sub_id: Int, sent: List<String> = emptyList()): SendResult {
        val mms = mms_sender
        if (mms == null) {
            if (message.has_attachments) return SendResult.Failed(reason_mms_unavailable)
            return send_each(message, sent, sub_id, null, settings.state.first().delivery_reports)
        }
        return mms.send(message.recipients, ParityPrefs.outgoing_text(context, message.send_body), message.attachments, sub_id, live_thread_id(message), message.subject.takeIf { it.isNotBlank() })
    }

    private suspend fun long_text_as_mms(message: ScheduledMessage, sent: List<String>, sub_id: Int): Boolean {
        if (sent.isNotEmpty() || mms_sender == null) return false
        val check = converts_long_text ?: return false
        return try {
            check(ParityPrefs.outgoing_text(context, message.send_body), message.recipients.size, sub_id)
        } catch (e: RuntimeException) {
            SafeLog.w("long text check failed", e)
            false
        }
    }

    private fun live_thread_id(message: ScheduledMessage): Long? =
        repository.get_or_create_thread_id(message.recipients)?.takeIf { it > 0 } ?: message.thread_id.takeIf { it > 0 }

    private suspend fun send_each(
        message: ScheduledMessage,
        sent: List<String>,
        sub_id: Int,
        thread_id: Long?,
        delivery_reports: Boolean,
    ): SendResult {
        val done = sent.toMutableList()
        val remaining = ScheduleCodec.remaining_recipients(message.recipients, sent)
        if (remaining.isEmpty()) {
            return if (done.isEmpty()) SendResult.Failed(reason_empty) else SendResult.Queued(-1L, message.thread_id)
        }
        var last: SendResult = SendResult.Failed(reason_empty)
        val text = ParityPrefs.outgoing_text(context, message.send_body)
        for (recipient in remaining) {
            val result = sender.send_text(recipient, text, sub_id, thread_id, delivery_reports)
            if (result is SendResult.Failed) return result
            done += recipient
            withContext(NonCancellable) { dao.set_sent(message.id, ScheduleCodec.encode_list(done)) }
            last = result
        }
        return last
    }

    private suspend fun adopt_attachments(id: Long, attachments: List<String>) {
        if (attachments.isEmpty()) return
        val adopted = ScheduledAttachments.adopt(context, id, attachments)
        if (adopted != attachments) dao.set_attachments(id, ScheduleCodec.encode_list(adopted))
    }

    private fun enqueue(id: Long, send_at: Long) {
        val delay = ScheduleCodec.delay_ms(send_at, System.currentTimeMillis())
        val builder = OneTimeWorkRequestBuilder<ScheduledSendWorker>()
            .setInputData(workDataOf(ScheduledSendWorker.key_id to id))
            .addTag(work_tag)
        if (delay > 0) {
            builder.setInitialDelay(delay, TimeUnit.MILLISECONDS)
            set_alarm(id, send_at)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        }
        WorkManager.getInstance(context).enqueueUniqueWork(work_name(id), ExistingWorkPolicy.REPLACE, builder.build())
    }

    private fun cancel_jobs(id: Long) {
        val work = WorkManager.getInstance(context)
        work.cancelUniqueWork(work_name(id))
        work.cancelUniqueWork(alarm_work_name(id))
        cancel_alarm(id)
    }

    private fun set_alarm(id: Long, send_at: Long) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = alarm_intent(id, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, send_at, pending)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, send_at, pending)
            }
        } catch (e: SecurityException) {
            SafeLog.w("exact alarm denied", e)
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, send_at, pending)
        }
    }

    private fun cancel_alarm(id: Long) {
        val pending = alarm_intent(id, PendingIntent.FLAG_NO_CREATE) ?: return
        context.getSystemService(AlarmManager::class.java)?.cancel(pending)
        pending.cancel()
    }

    private fun alarm_intent(id: Long, flag: Int): PendingIntent? {
        val intent = Intent(context, ScheduledAlarmReceiver::class.java).apply {
            action = ScheduledAlarmReceiver.action_fire
            data = Uri.parse("aster-sms://scheduled/$id")
            putExtra(ScheduledSendWorker.key_id, id)
        }
        return PendingIntent.getBroadcast(context, alarm_request_code(id), intent, flag or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val work_tag = "scheduled_send"
        const val reason_missing = "missing"
        const val reason_not_pending = "not_pending"
        const val reason_attachment_missing = "attachment_missing"
        const val reason_mms_unavailable = "mms_unavailable"
        const val reason_denied = "denied"
        const val reason_error = "error"
        const val reason_empty = "empty"
        const val stuck_sending_ms = 10 * 60_000L
        const val cancel_attempts = 3
        const val overdue_ms = 6 * 60 * 60_000L
        const val retention_days = 7L

        fun uses_group_mms(enabled: Boolean, recipient_count: Int, sent_count: Int): Boolean =
            enabled && recipient_count > 1 && sent_count == 0

        fun work_name(id: Long): String = "scheduled_send_$id"

        fun alarm_work_name(id: Long): String = "scheduled_alarm_$id"

        fun alarm_request_code(id: Long): Int = (id and 0x7FFF_FFFFL).toInt()

        fun enqueue_alarm_work(context: Context, id: Long) {
            val builder = OneTimeWorkRequestBuilder<ScheduledSendWorker>()
                .setInputData(workDataOf(ScheduledSendWorker.key_id to id))
                .addTag(work_tag)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            }
            val request = builder.build()
            WorkManager.getInstance(context).enqueueUniqueWork(alarm_work_name(id), ExistingWorkPolicy.KEEP, request)
        }
    }
}
