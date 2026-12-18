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

import android.content.Context
import android.provider.Telephony
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.send.SmsSender
import org.astermail.messages.sms.util.SafeLog

class MmsSendWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val message_id = inputData.getLong(key_message_id, -1L)
        if (message_id <= 0) return Result.failure()
        val graph = SmsGraph.from(applicationContext)
        val store = graph.mms_store
        val row = store.row(message_id)
        if (row == null) {
            SafeLog.w("mms send target missing")
            return Result.failure()
        }
        if (row.box != Telephony.Mms.MESSAGE_BOX_OUTBOX) return Result.success()
        when (MmsFiles.send_in_flight(applicationContext, message_id)) {
            MmsFiles.send_state.waiting -> return Result.retry()
            MmsFiles.send_state.expired -> {
                MmsFiles.clear_send_files(applicationContext, message_id)
                fail(graph, message_id, SmsSender.error_code_timeout)
                return Result.failure()
            }
            MmsFiles.send_state.none -> MmsFiles.clear_send_files(applicationContext, message_id)
        }
        val recipients = store.addresses(message_id).filter { it.type == MmsStore.type_to }.map { it.address }
        if (recipients.isEmpty()) {
            fail(graph, message_id, SmsSender.error_code_invalid)
            return Result.failure()
        }
        val parts = build_send_parts(store.parts_for(message_id)) { store.part_bytes(it) }
        if (parts == null) {
            fail(graph, message_id, SmsSender.error_code_invalid)
            return Result.failure()
        }
        val has_smil = parts.any { it.mime.equals(MmsPduConstants.mime_smil, ignoreCase = true) }
        val request = SendReq(
            transaction_id = "T${message_id}_${System.currentTimeMillis() / 1000L}",
            to = recipients,
            subject = row.subject,
            date_seconds = System.currentTimeMillis() / 1000L,
            expiry_seconds = if (row.expiry_seconds > 0) row.expiry_seconds else MmsStore.default_expiry_seconds,
            parts = parts,
            related_start_id = if (has_smil) MmsSender.smil_content_id else null,
            delivery_report = row.delivery_report == MmsPduConstants.value_yes,
        )
        val pdu = MmsPdu.encode_send_req(request)
        val file = MmsFiles.write(applicationContext, MmsSentReceiver.pdu_file_name(message_id, System.currentTimeMillis()), pdu)
        val uri = file?.let { MmsFiles.phone_uri(applicationContext, it, writable = false) }
        if (file == null || uri == null) {
            fail(graph, message_id, SmsSender.error_code_generic)
            return Result.failure()
        }
        val pending = MmsSentReceiver.pending(applicationContext, message_id, file.absolutePath)
        var requested = false
        MmsFiles.mark_handed(file)
        val result = try {
            graph.sender.sms_manager_for(row.sub_id).sendMultimediaMessage(applicationContext, uri, null, null, pending)
            requested = true
            SafeLog.d("mms send requested for $message_id")
            Result.success()
        } catch (e: SecurityException) {
            SafeLog.e("mms send denied", e)
            fail(graph, message_id, SmsSender.error_code_denied)
            Result.failure()
        } catch (e: IllegalArgumentException) {
            SafeLog.e("mms send rejected", e)
            fail(graph, message_id, SmsSender.error_code_invalid)
            Result.failure()
        } catch (e: UnsupportedOperationException) {
            SafeLog.e("mms send unsupported", e)
            fail(graph, message_id, SmsSender.error_code_no_service)
            Result.failure()
        } catch (e: RuntimeException) {
            SafeLog.e("mms send failed", e)
            if (runAttemptCount < 3) {
                Result.retry()
            } else {
                fail(graph, message_id, SmsSender.error_code_generic)
                Result.failure()
            }
        }
        if (!requested) {
            pending.cancel()
            MmsFiles.release(applicationContext, uri, file)
        }
        return result
    }

    private fun fail(graph: SmsGraph, message_id: Long, error_code: Int) {
        val failed_now = graph.mms_store.update_box(message_id, MmsStore.box_failed, error_code, only_if_box = Telephony.Mms.MESSAGE_BOX_OUTBOX)
        graph.conversations.refresh()
        if (failed_now) graph.mms_reader.message_by_id(message_id)?.let { graph.notifier.notify_send_failed(it) }
    }

    companion object {
        const val key_message_id = "message_id"

        internal fun build_send_parts(stored: List<MmsPartRow>, read: (Long) -> ByteArray?): List<PduPart>? {
            if (stored.isEmpty()) return null
            val built = ArrayList<PduPart>(stored.size)
            for (part in stored) {
                val data = part.text?.toByteArray(Charsets.UTF_8) ?: read(part.id) ?: return null
                val params = if (part.text != null) mapOf("charset" to MmsPduConstants.charset_utf8.toString()) else emptyMap()
                built += PduPart(PduContentType(part.content_type, params), part.content_id?.trim('<', '>'), part.name, data)
            }
            return built
        }
    }
}
