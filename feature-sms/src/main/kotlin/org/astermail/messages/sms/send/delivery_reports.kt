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

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.mms.MmsPdu
import org.astermail.messages.sms.mms.MmsPduConstants
import org.astermail.messages.sms.mms.PduFormatException
import org.astermail.messages.sms.mms.PduReader
import org.astermail.messages.sms.model.DeliveryState
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.model.MessageBox
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.addresses_match
import java.util.concurrent.ConcurrentHashMap

object SmsDeliveryAggregate {
    const val max_tracked_parts = 63

    data class PartState(val count: Int, val done_mask: Long, val failed: Boolean)

    sealed class Decision {
        data object keep : Decision()
        data class write(val status: Int, val state: PartState?) : Decision()
        data class track(val state: PartState) : Decision()
    }

    fun full_mask(count: Int): Long {
        val tracked = count.coerceIn(1, max_tracked_parts)
        return (1L shl tracked) - 1L
    }

    fun decide(previous: PartState?, index: Int, count: Int, status: Int): Decision {
        val safe_count = count.coerceAtLeast(1)
        val base = previous?.takeIf { it.count == safe_count } ?: PartState(safe_count, 0L, false)
        if (base.failed) return Decision.keep
        return when {
            status >= Telephony.Sms.STATUS_FAILED -> Decision.write(Telephony.Sms.STATUS_FAILED, base.copy(failed = true))
            status == Telephony.Sms.STATUS_COMPLETE -> {
                val bit = 1L shl index.coerceIn(0, max_tracked_parts - 1)
                val next = base.copy(done_mask = base.done_mask or bit)
                if ((next.done_mask and full_mask(safe_count)) == full_mask(safe_count)) {
                    Decision.write(Telephony.Sms.STATUS_COMPLETE, null)
                } else {
                    Decision.track(next)
                }
            }
            else -> if (previous == null) Decision.track(base) else Decision.keep
        }
    }
}

object MmsDeliveryAggregate {
    const val status_expired = 0x80
    const val status_retrieved = 0x81
    const val status_rejected = 0x82
    const val status_deferred = 0x83
    const val status_forwarded = 0x86
    const val status_unreachable = 0x87
    const val delivery_report_yes = 0x80

    fun outcome(x_mms_status: Int): DeliveryState = when (x_mms_status) {
        status_retrieved, status_forwarded -> DeliveryState.delivered
        status_expired, status_rejected, status_unreachable -> DeliveryState.failed
        else -> DeliveryState.pending
    }

    fun combine(per_recipient: Map<String, DeliveryState>, expected: Int): DeliveryState {
        if (per_recipient.values.any { it == DeliveryState.failed }) return DeliveryState.failed
        val delivered = per_recipient.values.count { it == DeliveryState.delivered }
        return if (expected > 0 && delivered >= expected) DeliveryState.delivered else DeliveryState.pending
    }

    fun recipient_key(reported: String?, recipients: List<String>): String? {
        if (recipients.isEmpty()) return null
        if (reported.isNullOrBlank()) return recipients.singleOrNull()
        val cleaned = reported.substringBefore("/TYPE=").trim()
        if (cleaned.isEmpty()) return null
        return recipients.firstOrNull { addresses_match(it, cleaned) }
    }

    fun provider_status(state: DeliveryState): Int? = when (state) {
        DeliveryState.delivered -> status_retrieved
        DeliveryState.failed -> status_unreachable
        else -> null
    }

    fun delivery_state(box: MessageBox, delivery_report: Int, st: Int): DeliveryState {
        if (delivery_report != delivery_report_yes) return if (box == MessageBox.failed) DeliveryState.failed else DeliveryState.none
        return when {
            box == MessageBox.failed -> DeliveryState.failed
            box != MessageBox.sent -> DeliveryState.pending
            else -> when (outcome(st)) {
                DeliveryState.delivered -> DeliveryState.delivered
                DeliveryState.failed -> DeliveryState.failed
                else -> DeliveryState.pending
            }
        }
    }
}

data class MmsDeliveryInd(val message_id: String, val recipient: String?, val status: Int)

object MmsDeliveryIndParser {
    fun message_type(bytes: ByteArray): Int? = try {
        val reader = PduReader(bytes)
        if (reader.has_more() && reader.read_byte() == MmsPduConstants.header_message_type) reader.read_byte() else null
    } catch (e: PduFormatException) {
        null
    } catch (e: IndexOutOfBoundsException) {
        null
    }

    fun parse(bytes: ByteArray): MmsDeliveryInd? = try {
        val reader = PduReader(bytes)
        var type = 0
        var message_id: String? = null
        var recipient: String? = null
        var status = -1
        while (reader.has_more()) {
            val field = reader.read_byte()
            if (field < 0x80) throw PduFormatException("header field $field")
            when (field) {
                MmsPduConstants.header_message_type -> type = reader.read_byte()
                MmsPduConstants.header_message_id -> message_id = reader.read_text_string()
                MmsPduConstants.header_to -> recipient = reader.read_encoded_string()
                MmsPduConstants.header_status -> status = reader.read_byte()
                MmsPduConstants.header_mms_version -> reader.read_byte()
                MmsPduConstants.header_date -> reader.read_long_int()
                else -> reader.skip_generic_value()
            }
        }
        val id = message_id?.trim()
        if (type != MmsPduConstants.message_type_delivery_ind || id.isNullOrEmpty() || status < 0) {
            null
        } else {
            MmsDeliveryInd(id, MmsPdu.strip_address(recipient), status)
        }
    } catch (e: PduFormatException) {
        null
    } catch (e: IndexOutOfBoundsException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

}

class DeliveryLedger(private val prefs: SharedPreferences, private val clock: () -> Long = System::currentTimeMillis) {
    private val locks = ConcurrentHashMap<String, Any>()

    fun sms_state(message_id: Long): SmsDeliveryAggregate.PartState? {
        val parts = prefs.getString(sms_key(message_id), null)?.split(',') ?: return null
        if (parts.size != 3) return null
        val count = parts[0].toIntOrNull() ?: return null
        val mask = parts[1].toLongOrNull() ?: return null
        return SmsDeliveryAggregate.PartState(count, mask, parts[2] == "1")
    }

    fun put_sms_state(message_id: Long, state: SmsDeliveryAggregate.PartState?) {
        val editor = prefs.edit()
        if (state == null) {
            editor.remove(sms_key(message_id))
        } else {
            editor.putString(sms_key(message_id), "${state.count},${state.done_mask},${if (state.failed) 1 else 0}")
        }
        editor.commit()
    }

    fun mms_recipients(message_id: Long): Map<String, DeliveryState> {
        val raw = prefs.getStringSet(mms_key(message_id), null) ?: return emptyMap()
        return raw.mapNotNull { entry ->
            val split = entry.lastIndexOf('|')
            if (split <= 0) return@mapNotNull null
            val state = DeliveryState.entries.firstOrNull { it.name == entry.substring(split + 1) } ?: return@mapNotNull null
            entry.substring(0, split) to state
        }.toMap()
    }

    fun put_mms_recipients(message_id: Long, states: Map<String, DeliveryState>) {
        prefs.edit().putStringSet(mms_key(message_id), states.map { (who, state) -> "$who|${state.name}" }.toSet()).commit()
    }

    fun mark_resolved(key: String) {
        prefs.edit().putLong(time_key(key), clock()).commit()
    }

    fun resolved_at(key: String): Long? = prefs.getLong(time_key(key), 0L).takeIf { it > 0L }

    fun reset_sms(message_id: Long) {
        prefs.edit().remove(sms_key(message_id)).remove(time_key(sms_message_key(message_id))).commit()
    }

    fun reset_mms(message_id: Long) {
        prefs.edit().remove(mms_key(message_id)).remove(time_key(mms_message_key(message_id))).commit()
    }

    fun <T> locked(key: String, block: () -> T): T = synchronized(locks.getOrPut(key) { Any() }) { block() }

    private fun sms_key(message_id: Long) = "sms_parts_$message_id"
    private fun mms_key(message_id: Long) = "mms_rcpt_$message_id"
    private fun time_key(key: String) = "at_$key"

    companion object {
        fun sms_message_key(message_id: Long) = "sms:$message_id"
        fun mms_message_key(message_id: Long) = "mms:$message_id"
    }
}

object DeliveryReports {
    private const val prefs_name = "delivery_reports_ledger"

    @Volatile
    private var ledger_instance: DeliveryLedger? = null

    fun ledger(context: Context): DeliveryLedger = ledger_instance ?: synchronized(this) {
        ledger_instance ?: DeliveryLedger(
            context.applicationContext.getSharedPreferences(prefs_name, Context.MODE_PRIVATE),
        ).also { ledger_instance = it }
    }

    suspend fun on_sms_part(graph: SmsGraph, message_id: Long, index: Int, count: Int, status: Int): Boolean = withContext(Dispatchers.IO) {
        if (message_id <= 0) return@withContext false
        val ledger = ledger(graph.app_context)
        val decision = ledger.locked(DeliveryLedger.sms_message_key(message_id)) {
            val decision = SmsDeliveryAggregate.decide(ledger.sms_state(message_id), index, count, status)
            when (decision) {
                is SmsDeliveryAggregate.Decision.write -> {
                    ledger.put_sms_state(message_id, decision.state)
                    ledger.mark_resolved(DeliveryLedger.sms_message_key(message_id))
                }
                is SmsDeliveryAggregate.Decision.track -> ledger.put_sms_state(message_id, decision.state)
                SmsDeliveryAggregate.Decision.keep -> Unit
            }
            decision
        }
        if (decision !is SmsDeliveryAggregate.Decision.write) return@withContext false
        graph.repository.update_sms_status(message_id, decision.status)
        SafeLog.d("sms delivery status ${decision.status} for $message_id")
        true
    }

    suspend fun on_wap_push(graph: SmsGraph, data: ByteArray): Boolean = withContext(Dispatchers.IO) {
        if (MmsDeliveryIndParser.message_type(data) != MmsPduConstants.message_type_delivery_ind) return@withContext false
        val ind = MmsDeliveryIndParser.parse(data)
        if (ind == null) {
            SafeLog.w("unparseable mms delivery report")
            return@withContext true
        }
        val changed = apply_mms(graph, ind)
        if (changed) graph.conversations.refresh()
        true
    }

    fun delivered_at(context: Context, message: Message): Long? {
        if (message.delivery != DeliveryState.delivered && message.delivery != DeliveryState.failed) return null
        val key = if (message.is_mms) DeliveryLedger.mms_message_key(message.id) else DeliveryLedger.sms_message_key(message.id)
        return ledger(context).resolved_at(key)
    }

    fun reset(context: Context, message_id: Long, is_mms: Boolean) {
        val ledger = ledger(context)
        if (is_mms) ledger.reset_mms(message_id) else ledger.reset_sms(message_id)
    }

    private fun apply_mms(graph: SmsGraph, ind: MmsDeliveryInd): Boolean {
        val row_id = graph.repository.query(
            Telephony.Mms.CONTENT_URI,
            arrayOf(Telephony.Mms._ID),
            "${Telephony.Mms.MESSAGE_ID}=? AND ${Telephony.Mms.MESSAGE_BOX}=${Telephony.Mms.MESSAGE_BOX_SENT}",
            arrayOf(ind.message_id),
            "${Telephony.Mms.DATE} DESC",
        ) { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
        if (row_id == null) {
            SafeLog.d("mms delivery report for unknown message")
            return false
        }
        val outcome = MmsDeliveryAggregate.outcome(ind.status)
        if (outcome == DeliveryState.pending) return false
        val recipients = graph.mms_store.addresses(row_id).filter { it.type == address_type_to }.map { it.address }
        val recipient = MmsDeliveryAggregate.recipient_key(ind.recipient, recipients)
        if (recipient == null) {
            SafeLog.d("mms delivery report for unknown recipient")
            return false
        }
        val expected = recipients.size.coerceAtLeast(1)
        val ledger = ledger(graph.app_context)
        val key = DeliveryLedger.mms_message_key(row_id)
        val combined = ledger.locked(key) {
            val states = ledger.mms_recipients(row_id).toMutableMap()
            states[recipient] = outcome
            ledger.put_mms_recipients(row_id, states)
            val combined = MmsDeliveryAggregate.combine(states, expected)
            if (combined != DeliveryState.pending) ledger.mark_resolved(key)
            combined
        }
        val status = MmsDeliveryAggregate.provider_status(combined) ?: return false
        return try {
            val values = ContentValues().apply { put(Telephony.Mms.STATUS, status) }
            graph.app_context.contentResolver.update(ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, row_id), values, null, null) > 0
        } catch (e: SecurityException) {
            SafeLog.w("mms delivery status denied", e)
            false
        } catch (e: IllegalArgumentException) {
            SafeLog.w("mms delivery status failed", e)
            false
        }
    }

    private const val address_type_to = 151
}
