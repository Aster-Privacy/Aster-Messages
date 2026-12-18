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

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.SmsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.util.SafeLog
import java.io.File

class MmsDownloadedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != action) return
        val message_id = intent.getLongExtra(extra_message_id, -1L)
        if (message_id <= 0) return
        val path = mms_cache_file(context, intent.getStringExtra(extra_file))
        val sub_id = intent.getIntExtra(extra_sub_id, -1)
        val attempt = intent.getIntExtra(extra_attempt, 0)
        val result_code = resultCode
        val http_status = intent.getIntExtra(SmsManager.EXTRA_MMS_HTTP_STATUS, 0)
        val pending = goAsync()
        val graph = SmsGraph.from(context)
        val work = graph.scope.launch(Dispatchers.IO) { handle(graph, message_id, result_code, path, sub_id, attempt, http_status) }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (withTimeoutOrNull(receiver_window_ms) { work.join() } == null) {
                    SafeLog.w("mms download handling continues past the receiver window")
                }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(
        graph: SmsGraph,
        message_id: Long,
        result_code: Int,
        path: File?,
        sub_id: Int,
        attempt: Int,
        http_status: Int,
    ) {
        try {
            graph.mms_inbound.on_download_result(message_id, result_code, path, sub_id, attempt, http_status)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            SafeLog.w("mms download handling failed", e)
            try {
                graph.mms_inbound.recover_failed_handling(message_id, attempt)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                SafeLog.w("mms download recovery failed", e)
                graph.mms_inbound.mark_not_downloading(message_id)
            }
        }
    }

    companion object {
        const val action = "org.astermail.messages.action.MMS_DOWNLOADED"
        const val extra_message_id = "org.astermail.messages.extra.MMS_MESSAGE_ID"
        const val extra_file = "org.astermail.messages.extra.MMS_FILE"
        const val extra_sub_id = "org.astermail.messages.extra.MMS_SUB_ID"
        const val extra_attempt = "org.astermail.messages.extra.MMS_ATTEMPT"
        private const val receiver_window_ms = 9_000L

        fun pending(context: Context, message_id: Long, path: String, sub_id: Int, attempt: Int = 0): PendingIntent {
            val intent = Intent(context, MmsDownloadedReceiver::class.java).apply {
                this.action = MmsDownloadedReceiver.action
                putExtra(extra_message_id, message_id)
                putExtra(extra_file, path)
                putExtra(extra_sub_id, sub_id)
                putExtra(extra_attempt, attempt)
                data = Uri.parse("aster-mms://download/$message_id")
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            return PendingIntent.getBroadcast(context, (message_id % 1_000_000).toInt(), intent, flags)
        }
    }
}

internal fun mms_cache_file(context: Context, path: String?): File? {
    if (path.isNullOrEmpty()) return null
    return try {
        val root = File(context.cacheDir, "mms").canonicalFile
        val file = File(path).canonicalFile
        if (file.parentFile == root) file else null.also { SafeLog.w("mms path outside cache") }
    } catch (e: java.io.IOException) {
        SafeLog.w("mms path unreadable: ${e.javaClass.simpleName}")
        null
    }
}
