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
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.util.SafeLog

class UndoRecoveryWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val graph = SmsGraph.from(applicationContext)
        if (!graph.sender.is_default_sms_app()) return Result.success()
        SendServices.pipeline(graph).recover_now()
        return Result.success()
    }

    companion object {
        private const val work_name = "undo_send_recovery"
        private const val grace_ms = 5_000L

        fun schedule(context: Context, window_ms: Long) {
            val request = OneTimeWorkRequestBuilder<UndoRecoveryWorker>()
                .setInitialDelay(window_ms + grace_ms, TimeUnit.MILLISECONDS)
                .build()
            try {
                WorkManager.getInstance(context).enqueueUniqueWork(work_name, ExistingWorkPolicy.REPLACE, request)
            } catch (e: IllegalStateException) {
                SafeLog.w("undo recovery not scheduled", e)
            }
        }
    }
}
