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

package org.astermail.messages.sms.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.util.SafeLog
import java.util.concurrent.TimeUnit

class PendingDeleteWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        val graph = SmsGraph.from(applicationContext)
        if (graph.role.refresh().is_default && !graph.pending_deletes.is_empty()) {
            graph.replay_pending_deletes(System.currentTimeMillis() - settle_ms)
            if (!graph.pending_deletes.is_empty()) schedule(applicationContext)
        }
        Result.success()
    } catch (e: RuntimeException) {
        SafeLog.w("pending delete worker failed", e)
        Result.success()
    }

    companion object {
        private const val unique_name = "pending_deletes"
        private const val settle_ms = 60_000L
        private const val delay_seconds = 120L

        internal fun settled_before(process_started_at: Long, now: Long): Long = maxOf(process_started_at, now - settle_ms)

        fun schedule(context: Context) {
            try {
                val request = OneTimeWorkRequestBuilder<PendingDeleteWorker>()
                    .setInitialDelay(delay_seconds, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniqueWork(unique_name, ExistingWorkPolicy.REPLACE, request)
            } catch (e: RuntimeException) {
                SafeLog.w("pending delete schedule failed", e)
            }
        }
    }
}
