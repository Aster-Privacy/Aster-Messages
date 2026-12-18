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
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.util.SafeLog

class MmsDownloadWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val message_id = inputData.getLong(key_message_id, -1L)
        if (message_id <= 0) return Result.failure()
        val attempt = inputData.getInt(key_attempt, 0)
        val graph = SmsGraph.from(applicationContext)
        val row = graph.mms_store.row(message_id)
        val location = row?.content_location
        if (row == null || location.isNullOrBlank()) {
            SafeLog.w("mms download target missing")
            graph.mms_inbound.mark_not_downloading(message_id)
            return Result.failure()
        }
        if (row.message_type != MmsPduConstants.message_type_notification_ind) {
            graph.mms_inbound.mark_not_downloading(message_id)
            return Result.success()
        }
        val file = MmsFiles.file(applicationContext, "download_$message_id.pdu")
        val uri = MmsFiles.phone_uri(applicationContext, file, writable = true)
        if (uri == null) {
            fail(graph, message_id, MmsDownloadFailures.file_access)
            return Result.failure()
        }
        val pending = MmsDownloadedReceiver.pending(applicationContext, message_id, file.absolutePath, row.sub_id, attempt)
        return try {
            val flags = mms_carrier_flags { graph.sender.sms_manager_for(row.sub_id) }
            val url = mms_download_url(location, row.transaction_id, flags.append_transaction_id)
            if (!is_mms_fetch_location(url)) {
                SafeLog.w("mms download location refused")
                MmsFiles.release(applicationContext, uri, file)
                fail(graph, message_id, MmsDownloadFailures.request)
                return Result.failure()
            }
            graph.sender.sms_manager_for(row.sub_id).downloadMultimediaMessage(applicationContext, url, uri, null, pending)
            SafeLog.d("mms download requested for $message_id")
            Result.success()
        } catch (e: SecurityException) {
            SafeLog.e("mms download denied", e)
            fail(graph, message_id, MmsDownloadFailures.request)
            Result.failure()
        } catch (e: IllegalArgumentException) {
            SafeLog.e("mms download rejected", e)
            fail(graph, message_id, MmsDownloadFailures.request)
            Result.failure()
        } catch (e: UnsupportedOperationException) {
            SafeLog.e("mms download unsupported", e)
            fail(graph, message_id, MmsDownloadFailures.request)
            Result.failure()
        } catch (e: RuntimeException) {
            SafeLog.e("mms download failed", e)
            if (runAttemptCount < 3) {
                Result.retry()
            } else {
                fail(graph, message_id, MmsDownloadFailures.request)
                Result.failure()
            }
        }
    }

    private suspend fun fail(graph: SmsGraph, message_id: Long, failure: MmsDownloadFailure) {
        graph.mms_inbound.on_download_failed(message_id, MmsInboundHandler.max_download_attempts, failure)
    }

    companion object {
        const val key_message_id = "message_id"
        const val key_attempt = "attempt"
    }
}
