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
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.util.SafeLog
import java.util.concurrent.TimeUnit

class OtpCleanupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        val graph = SmsGraph.from(applicationContext)
        val deleted = graph.otp_cleanup.run()
        if (deleted > 0) graph.conversations.refresh()
        Result.success()
    } catch (e: RuntimeException) {
        SafeLog.w("otp cleanup failed", e)
        Result.success()
    }

    companion object {
        private const val unique_name = "otp_auto_delete"
        private const val interval_hours = 6L

        fun schedule(context: Context, enabled: Boolean) {
            try {
                val work = WorkManager.getInstance(context.applicationContext)
                if (enabled) {
                    val request = PeriodicWorkRequestBuilder<OtpCleanupWorker>(interval_hours, TimeUnit.HOURS).build()
                    work.enqueueUniquePeriodicWork(unique_name, ExistingPeriodicWorkPolicy.KEEP, request)
                } else {
                    work.cancelUniqueWork(unique_name)
                }
            } catch (e: RuntimeException) {
                SafeLog.w("otp cleanup schedule failed", e)
            }
        }
    }
}
