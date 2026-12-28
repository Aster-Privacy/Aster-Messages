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
import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.MmsInbound
import org.astermail.messages.sms.R
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.data.ConversationStore
import org.astermail.messages.sms.data.IncomingArchive
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.data.inbound_mms_others
import org.astermail.messages.sms.data.retrieved_mms_thread
import org.astermail.messages.sms.notify.MessageNotifier
import org.astermail.messages.sms.send.DeliveryReports
import org.astermail.messages.sms.send.SmsSender
import org.astermail.messages.sms.settings.AppSettings
import org.astermail.messages.sms.settings.LocalPrefs
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.addresses_match
import org.astermail.messages.sms.util.normalize_address
import java.io.File
import java.util.concurrent.TimeUnit

class MmsInboundHandler(
    private val context: Context,
    private val repository: SmsRepository,
    private val store: MmsStore,
    private val reader: MmsProviderReader,
    private val settings: AppSettings,
    private val notifier: MessageNotifier,
    private val conversations: ConversationStore,
    private val sms_sender: SmsSender,
) : MmsInbound {

    private val downloading_state = MutableStateFlow<Set<Long>>(emptySet())
    val downloading: StateFlow<Set<Long>> = downloading_state
    private val failure_store = MmsFailureStore(context)
    val failures: StateFlow<Map<Long, String>>
        get() = failure_store.failures

    override suspend fun on_wap_push(data: ByteArray, sub_id: Int) = withContext(Dispatchers.IO) {
        if (DeliveryReports.on_wap_push(SmsGraph.from(context), data)) return@withContext
        val received = MmsPdu.parse_notification_ind(data)
        if (received == null) {
            SafeLog.w("unparseable mms notification")
            return@withContext
        }
        val flags = carrier_flags(sub_id)
        val ind = received.copy(
            content_location = mms_download_url(received.content_location, received.transaction_id, flags.append_transaction_id),
        )
        if (!is_mms_fetch_location(ind.content_location)) {
            SafeLog.w("mms notification location refused")
            return@withContext
        }
        val from = MmsPdu.strip_address(ind.from)?.let { normalize_address(it) }?.takeIf { it.isNotEmpty() }
        val sender_blocked = MmsInboundFilter.is_blocked(SmsGraph.from(context).blocks, from, null)
        val marked_spam = !sender_blocked && MmsInboundFilter.is_marked_spam(context, from)
        val auto_download = mms_auto_download_allowed(settings.should_auto_download_mms(), sender_blocked, marked_spam)
        val existing = store.find_by_transaction(ind.transaction_id, ind.content_location)
        if (existing != null) {
            val row = store.row(existing)
            if (row != null && is_same_mms_origin(store.sender_of(existing), row.content_location, row.sub_id, from, ind.content_location, sub_id)) {
                retry_failed_duplicate(existing, ind.content_location, auto_download)
                return@withContext
            }
            SafeLog.d("mms notification reuses a transaction from another origin")
        }
        val thread_id = repository.get_or_create_thread_id(listOf(mms_notification_thread_address(from)))
        val was_archived = thread_id != null && IncomingArchive.is_archived(repository, thread_id)
        val message_id = store.insert_notification(ind, from, thread_id, sub_id)
        if (message_id == null) {
            SafeLog.e("mms notification could not be stored")
            return@withContext
        }
        failure_store.remove(message_id)
        if (sender_blocked) MmsInboundFilter.mark_read(context, message_id)
        if (was_archived && thread_id != null) {
            IncomingArchive.settle(repository, thread_id, true, LocalPrefs.keep_archived(context), sender_blocked)
        }
        conversations.refresh()
        if (auto_download) {
            download(message_id)
        } else if (!sender_blocked && !marked_spam) {
            val message = reader.message_by_id(message_id) ?: return@withContext
            notifier.notify_incoming(message.copy(body = context.getString(R.string.mms_download_prompt)))
        }
    }

    fun download(message_id: Long) {
        failure_store.remove(message_id)
        enqueue_download(message_id, 0, 0L)
    }

    private fun carrier_flags(sub_id: Int): MmsCarrierFlags = mms_carrier_flags { sms_sender.sms_manager_for(sub_id) }

    private suspend fun retry_failed_duplicate(message_id: Long, content_location: String, auto_download: Boolean) {
        val retryable = should_retry_failed_duplicate(
            store.row(message_id)?.message_type,
            downloading = message_id in downloading_state.value,
            failed = message_id in failures.value,
        )
        if (!retryable || !auto_download) {
            SafeLog.d("duplicate mms notification ignored")
            return
        }
        store.update_content_location(message_id, content_location)
        download(message_id)
    }

    private fun enqueue_download(message_id: Long, attempt: Int, delay_ms: Long) {
        downloading_state.update { it + message_id }
        val request = OneTimeWorkRequestBuilder<MmsDownloadWorker>()
            .setInputData(
                workDataOf(
                    MmsDownloadWorker.key_message_id to message_id,
                    MmsDownloadWorker.key_attempt to attempt,
                ),
            )
            .setInitialDelay(delay_ms, TimeUnit.MILLISECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(unique_name(message_id), ExistingWorkPolicy.REPLACE, request)
    }

    suspend fun on_download_failed(message_id: Long, attempt: Int, failure: MmsDownloadFailure) = withContext(Dispatchers.IO) {
        failure_store.put(message_id, failure.code)
        if (failure.auto_retry && should_retry_download(attempt)) {
            SafeLog.w("mms download attempt ${attempt + 1} failed, retrying")
            enqueue_download(message_id, attempt + 1, download_backoff_ms(attempt))
            return@withContext
        }
        mark_not_downloading(message_id)
        SafeLog.w("mms download gave up after ${attempt + 1} attempts")
        val message = reader.message_by_id(message_id) ?: return@withContext
        if (MmsInboundFilter.is_blocked(SmsGraph.from(context).blocks, message.address, null)) return@withContext
        if (MmsInboundFilter.is_marked_spam(context, message.address)) return@withContext
        val reason = mms_failure_reason(failure.code)
        val sim_name = mms_failure_sim_name(message.sub_id, SmsGraph.from(context).sims.active_sims())
        val body = context.with_mms_sim_name(context.getString(reason.notification_text), sim_name)
        notifier.notify_incoming(message.copy(body = body), settings_shortcut = reason.settings_shortcut())
    }

    fun mark_not_downloading(message_id: Long) {
        downloading_state.update { it - message_id }
    }

    suspend fun recover_failed_handling(message_id: Long, attempt: Int) = withContext(Dispatchers.IO) {
        if (store.row(message_id)?.message_type == MmsPduConstants.message_type_notification_ind) {
            on_download_failed(message_id, attempt, MmsDownloadFailures.handling)
        } else {
            mark_not_downloading(message_id)
        }
    }

    suspend fun on_download_result(
        message_id: Long,
        result_code: Int,
        file: File?,
        sub_id: Int,
        attempt: Int = 0,
        http_status: Int = 0,
    ) = withContext(Dispatchers.IO) {
        try {
            if (result_code != Activity.RESULT_OK) {
                SafeLog.w("mms download failed with result $result_code")
                on_download_failed(message_id, attempt, MmsDownloadFailures.platform(result_code, http_status))
                return@withContext
            }
            val bytes = file?.let { MmsFiles.read(it) }
            if (bytes == null || bytes.isEmpty()) {
                SafeLog.w("mms download produced no data")
                on_download_failed(message_id, attempt, MmsDownloadFailures.no_data)
                return@withContext
            }
            val conf = MmsPdu.parse_retrieve_conf(bytes)
            if (conf == null) {
                SafeLog.w("unparseable mms retrieve conf")
                on_download_failed(message_id, attempt, MmsDownloadFailures.unreadable)
                return@withContext
            }
            val refused = MmsDownloadFailures.retrieve(conf.retrieve_status)
            if (refused != null) {
                SafeLog.w("mms retrieve refused with status ${conf.retrieve_status}")
                on_download_failed(message_id, attempt, refused)
                return@withContext
            }
            mark_not_downloading(message_id)
            val placeholder = store.row(message_id)
            if (placeholder == null || placeholder.message_type != MmsPduConstants.message_type_notification_ind) return@withContext
            val from = MmsPdu.strip_address(conf.from)?.let { normalize_address(it) }?.takeIf { it.isNotEmpty() }
                ?: SmsRepository.unknown_sender_address
            val notified_from = store.sender_of(message_id)
            val to = conf.to.mapNotNull { MmsPdu.strip_address(it) }.map { normalize_address(it) }.filter { it.isNotEmpty() }
            val cc = conf.cc.mapNotNull { MmsPdu.strip_address(it) }.map { normalize_address(it) }.filter { it.isNotEmpty() }
            val others = inbound_mms_others(to, cc, repository.self_numbers(), from)
            val participants = LinkedHashSet<String>()
            participants.add(from)
            participants.addAll(others)
            val placeholder_thread = mms_placeholder_thread(placeholder.thread_id, notified_from, from)
            val thread_id = retrieved_mms_thread(placeholder_thread, others.size) { repository.get_or_create_thread_id(participants) }
            val stored_sub = if (sub_id >= 0) sub_id else placeholder.sub_id
            val was_archived = thread_id != null && IncomingArchive.is_archived(repository, thread_id)
            val new_id = store.insert_retrieved(conf, from, thread_id, stored_sub, placeholder?.content_location)
            if (new_id == null) {
                SafeLog.e("retrieved mms could not be stored")
                on_download_failed(message_id, attempt, MmsDownloadFailures.storage)
                return@withContext
            }
            store.delete(message_id)
            failure_store.remove(message_id)
            val transaction_id = placeholder.transaction_id ?: conf.transaction_id
            if (transaction_id != null) acknowledge(transaction_id, placeholder.content_location, stored_sub, new_id)
            val message = reader.message_by_id(new_id)
            val blocks = SmsGraph.from(context).blocks
            val blocked = MmsInboundFilter.is_blocked(blocks, from, message?.body) ||
                (notified_from != null && !addresses_match(notified_from, from) && MmsInboundFilter.is_blocked(blocks, notified_from, null))
            if (blocked) MmsInboundFilter.mark_read(context, new_id)
            val stored_thread = message?.thread_id?.takeIf { it > 0 } ?: thread_id
            if (was_archived && stored_thread != null) {
                IncomingArchive.settle(repository, stored_thread, true, LocalPrefs.keep_archived(context), blocked)
            }
            conversations.refresh()
            if (blocked) {
                SafeLog.d("blocked mms stored silently")
            } else if (MmsInboundFilter.looks_like_spam(SmsGraph.from(context), from, message?.body.orEmpty(), stored_thread ?: 0L)) {
                SafeLog.d("spam mms stored silently")
            } else if (message != null) {
                notifier.notify_incoming(message)
            }
        } finally {
            MmsFiles.release(context, file)
        }
    }

    private fun acknowledge(transaction_id: String, content_location: String?, sub_id: Int, message_id: Long) {
        val flags = carrier_flags(sub_id)
        val download_url = content_location?.let { mms_download_url(it, transaction_id, flags.append_transaction_id) }
        val location_url = mms_notify_location(download_url, flags.notify_wap_mmsc)
        val pdu = MmsPdu.encode_notify_resp_ind(transaction_id)
        val file = MmsFiles.write(context, "notify_$message_id.pdu", pdu) ?: return
        val uri = MmsFiles.phone_uri(context, file, writable = false)
        if (uri == null) {
            MmsFiles.release(context, null, file)
            return
        }
        val sent = MmsSentReceiver.pending_acknowledge(context, message_id, file.absolutePath)
        val handed_off = try {
            sms_sender.sms_manager_for(sub_id).sendMultimediaMessage(context, uri, location_url, null, sent)
            true
        } catch (e: SecurityException) {
            SafeLog.w("mms acknowledge denied", e)
            false
        } catch (e: IllegalArgumentException) {
            SafeLog.w("mms acknowledge rejected", e)
            false
        } catch (e: UnsupportedOperationException) {
            SafeLog.w("mms acknowledge unsupported", e)
            false
        }
        if (!handed_off) MmsFiles.release(context, uri, file)
    }

    companion object {
        const val max_download_attempts = 4
        private const val base_backoff_ms = 30_000L

        fun unique_name(message_id: Long): String = "mms_download_$message_id"

        fun should_retry_download(attempt: Int): Boolean = attempt + 1 < max_download_attempts

        fun download_backoff_ms(attempt: Int): Long = base_backoff_ms shl attempt.coerceIn(0, 6)
    }
}
