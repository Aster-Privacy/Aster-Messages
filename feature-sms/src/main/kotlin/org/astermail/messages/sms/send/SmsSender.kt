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

import android.os.Build
import android.app.PendingIntent
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.model.DeliveryState
import org.astermail.messages.sms.model.MessageBox
import org.astermail.messages.sms.receiver.SmsDeliveredReceiver
import org.astermail.messages.sms.receiver.SmsSentReceiver
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.normalize_address

sealed class SendResult {
    data class Queued(
        val message_id: Long,
        val thread_id: Long,
        val failed_recipients: List<String> = emptyList(),
        val fan_out: Boolean = false,
    ) : SendResult()
    data class Failed(val reason: String) : SendResult()
}

class SmsSender(
    private val context: Context,
    private val repository: SmsRepository,
) {
    private val guard = DispatchGuard()

    fun is_default_sms_app(): Boolean = holds_sms_role(context)

    @Suppress("DEPRECATION")
    fun sms_manager_for(sub_id: Int): SmsManager {
        val resolved = if (sub_id >= 0) sub_id else SubscriptionManager.getDefaultSmsSubscriptionId()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = context.getSystemService(SmsManager::class.java)
            if (base != null) return if (resolved >= 0) base.createForSubscriptionId(resolved) else base
        }
        return if (resolved >= 0) SmsManager.getSmsManagerForSubscriptionId(resolved) else SmsManager.getDefault()
    }

    suspend fun send_text(
        address: String,
        body: String,
        sub_id: Int,
        thread_id: Long?,
        delivery_report: Boolean,
    ): SendResult = withContext(Dispatchers.IO) {
        val target = normalize_address(address)
        if (target.isEmpty() || body.isEmpty()) return@withContext SendResult.Failed(reason_empty)
        if (!is_sms_destination(target)) return@withContext SendResult.Failed(reason_address)
        if (!is_default_sms_app()) return@withContext SendResult.Failed(reason_not_default)
        val resolved_thread = thread_id?.takeIf { repository.thread_exists(it) } ?: repository.get_or_create_thread_id(listOf(target))
        val message_id = repository.insert_outgoing(target, body, sub_id, resolved_thread, delivery_report)
            ?: return@withContext SendResult.Failed(reason_provider)
        val stored_thread = resolved_thread ?: repository.message_by_id(message_id)?.thread_id ?: 0L
        dispatch(message_id, target, body, sub_id, delivery_report)
        SendResult.Queued(message_id, stored_thread)
    }

    suspend fun retry(message_id: Long, automatic: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!is_default_sms_app()) return@withContext false
        guard.with_lock(message_id, busy = false) {
            val message = repository.message_by_id(message_id)
            when {
                message == null -> false
                !is_resendable(message.box, message.delivery) -> false
                !claim_for_resend(message_id, message.delivery != DeliveryState.none, refresh_date = true) -> false
                else -> {
                    DeliveryReports.reset(context, message_id, is_mms = false)
                    if (automatic) {
                        SendRetry.release(message_id)
                    } else {
                        SendRetry.forget(context, message_id)
                    }
                    dispatch(message_id, message.address, message.body, message.sub_id, message.delivery != DeliveryState.none)
                    true
                }
            }
        }
    }

    private fun claim_for_resend(message_id: Long, delivery_report: Boolean, refresh_date: Boolean): Boolean {
        val values = ContentValues().apply {
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
            if (refresh_date) put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.ERROR_CODE, 0)
            put(Telephony.Sms.STATUS, if (delivery_report) Telephony.Sms.STATUS_PENDING else Telephony.Sms.STATUS_NONE)
        }
        return try {
            context.contentResolver.update(
                ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, message_id),
                values,
                resendable_selection,
                null,
            ) == 1
        } catch (e: SecurityException) {
            SafeLog.w("resend claim denied", e)
            false
        } catch (e: IllegalArgumentException) {
            SafeLog.w("resend claim failed", e)
            false
        }
    }

    private fun dispatch(message_id: Long, address: String, body: String, sub_id: Int, delivery_report: Boolean) {
        if (!is_sms_destination(address)) {
            SafeLog.w("sms destination is not a phone number")
            repository.update_sms_type(message_id, Telephony.Sms.MESSAGE_TYPE_FAILED, error_code_invalid)
            return
        }
        val manager: SmsManager
        val parts: ArrayList<String>
        try {
            manager = sms_manager_for(sub_id)
            parts = manager.divideMessage(body)
        } catch (e: RuntimeException) {
            SafeLog.e("send setup failed", e)
            repository.update_sms_type(message_id, Telephony.Sms.MESSAGE_TYPE_FAILED, error_code_generic)
            return
        }
        if (satellite_sms_state(context, sub_id) == SatelliteSmsState.available) {
            repository.record_satellite_send(message_id)
            SatelliteTimeoutWorker.schedule(context, message_id)
        } else {
            repository.clear_satellite_send(message_id)
        }
        val count = parts.size
        val sent_intents = ArrayList<PendingIntent>(count)
        val delivered_intents = ArrayList<PendingIntent>(count)
        for (index in 0 until count) {
            sent_intents.add(pending(SmsSentReceiver::class.java, SmsSentReceiver.action, message_id, index, count, mutable = false))
            delivered_intents.add(pending(SmsDeliveredReceiver::class.java, SmsDeliveredReceiver.action, message_id, index, count, mutable = true))
        }
        try {
            manager.sendMultipartTextMessage(address, null, parts, sent_intents, if (delivery_report) delivered_intents else null)
            SafeLog.d("dispatched ${count} part(s) to ${SafeLog.redact_address(address)}")
        } catch (e: IllegalArgumentException) {
            SafeLog.e("send rejected", e)
            repository.update_sms_type(message_id, Telephony.Sms.MESSAGE_TYPE_FAILED, error_code_invalid)
        } catch (e: SecurityException) {
            SafeLog.e("send denied", e)
            repository.update_sms_type(message_id, Telephony.Sms.MESSAGE_TYPE_FAILED, error_code_denied)
        } catch (e: RuntimeException) {
            SafeLog.e("send failed", e)
            repository.update_sms_type(message_id, Telephony.Sms.MESSAGE_TYPE_FAILED, error_code_generic)
        }
    }

    private fun pending(receiver: Class<*>, action: String, message_id: Long, index: Int, count: Int, mutable: Boolean): PendingIntent {
        val intent = Intent(context, receiver).apply {
            this.action = action
            putExtra(extra_message_id, message_id)
            putExtra(extra_part_index, index)
            putExtra(extra_part_count, count)
            data = android.net.Uri.parse("aster-sms://message/$message_id/$index")
        }
        return PendingIntent.getBroadcast(context, (message_id * 64 + index).toInt(), intent, pending_flags(mutable, Build.VERSION.SDK_INT))
    }

    fun sweep_stuck_outbox(older_than_ms: Long = 120_000L): Int {
        if (!is_default_sms_app()) return 0
        val ids = repository.stuck_outbox_ids(older_than_ms).filterNot { guard.is_busy(it) }
        ids.forEach { repository.update_sms_type(it, Telephony.Sms.MESSAGE_TYPE_FAILED, error_code_timeout, only_if_type = Telephony.Sms.MESSAGE_TYPE_OUTBOX) }
        resume_auto_retries()
        return ids.size
    }

    fun resume_auto_retries(): Int {
        val cutoff = System.currentTimeMillis() - RetryPolicy.max_age_ms
        val found = ArrayList<Pair<Long, Int>>()
        repository.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms._ID, Telephony.Sms.ERROR_CODE, Telephony.Sms.CREATOR),
            "${Telephony.Sms.TYPE}=${Telephony.Sms.MESSAGE_TYPE_FAILED} AND ${Telephony.Sms.DATE}>?",
            arrayOf(cutoff.toString()),
            null,
        ) { cursor ->
            while (cursor.moveToNext()) {
                if (is_own_message(cursor.getString(2), context.packageName)) found.add(cursor.getLong(0) to cursor.getInt(1))
            }
        }
        val ledger = SendRetry.ledger(context)
        var queued = 0
        found.forEach { (id, code) ->
            if (RetryPolicy.is_transient(code) && ledger.attempts(id) == 0 && SendRetry.on_send_failed(context, id, code)) queued++
        }
        return queued
    }

    companion object {
        const val extra_message_id = "org.astermail.messages.extra.MESSAGE_ID"
        const val extra_part_index = "org.astermail.messages.extra.PART_INDEX"
        const val extra_part_count = "org.astermail.messages.extra.PART_COUNT"
        const val error_code_generic = 1
        const val error_code_invalid = 2
        const val error_code_denied = 3
        const val error_code_timeout = 4
        const val error_code_radio_off = 5
        const val error_code_no_service = 6
        const val reason_empty = "empty"
        const val reason_address = "address"

        fun is_own_message(creator: String?, own_package: String): Boolean = creator == own_package

        fun is_sms_destination(address: String): Boolean {
            val target = address.trim()
            if (target.isEmpty() || target.length > max_sms_destination_chars) return false
            val digits = if (target.startsWith('+')) target.substring(1) else target
            return digits.isNotEmpty() && digits.all { it in '0'..'9' }
        }

        private const val max_sms_destination_chars = 32
        const val reason_provider = "provider"
        const val reason_not_default = "not_default"
        const val reason_denied = "denied"
        private val resendable_selection =
            "${Telephony.Sms.TYPE} IN (${Telephony.Sms.MESSAGE_TYPE_FAILED}, ${Telephony.Sms.MESSAGE_TYPE_QUEUED}) OR " +
                "(${Telephony.Sms.TYPE}=${Telephony.Sms.MESSAGE_TYPE_SENT} AND ${Telephony.Sms.STATUS}>=${Telephony.Sms.STATUS_FAILED})"

        fun is_resendable(box: MessageBox, delivery: DeliveryState): Boolean =
            box == MessageBox.failed || box == MessageBox.queued || (box == MessageBox.sent && delivery == DeliveryState.failed)

        fun pending_flags(mutable: Boolean, sdk: Int): Int = when {
            !mutable -> PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            sdk >= Build.VERSION_CODES.S -> PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            else -> PendingIntent.FLAG_UPDATE_CURRENT
        }

        fun accepts_sent_result(box: MessageBox?, error_code: Int): Boolean = when (box) {
            null -> false
            MessageBox.failed -> error_code == error_code_timeout
            else -> true
        }
    }
}
