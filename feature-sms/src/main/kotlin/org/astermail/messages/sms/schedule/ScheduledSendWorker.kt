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

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.send.SendResult
import org.astermail.messages.sms.util.SafeLog

class ScheduledSendWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getLong(key_id, -1L)
        if (id < 0) return Result.failure()
        val graph = SmsGraph.from(applicationContext)
        graph.role.refresh()
        if (!graph.role.state.value.is_default) {
            val message = graph.scheduled.get(id)
            if (message == null || message.state != ScheduledState.pending) return Result.success()
            if (System.currentTimeMillis() - message.send_at > ScheduledSendManager.overdue_ms) {
                graph.scheduled.expire(id)
                return Result.failure()
            }
            SafeLog.w("scheduled send waiting, not default")
            if (runAttemptCount == 0) graph.notifier.notify_scheduled_waiting(message.id, message.thread_id)
            return Result.retry()
        }
        if (graph.scheduled.requeue_if_early(id)) return Result.success()
        return when (val result = graph.scheduled.perform_send(id)) {
            is SendResult.Queued -> Result.success()
            is SendResult.Failed -> {
                if (result.reason == ScheduledSendManager.reason_not_pending) {
                    Result.success()
                } else {
                    SafeLog.w("scheduled send $id failed: ${result.reason}")
                    Result.failure()
                }
            }
        }
    }

    companion object {
        const val key_id = "scheduled_id"
    }
}
