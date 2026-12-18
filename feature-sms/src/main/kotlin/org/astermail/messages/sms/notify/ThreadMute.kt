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

package org.astermail.messages.sms.notify

import android.content.Context
import androidx.annotation.StringRes
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import org.astermail.messages.sms.R
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.util.SafeLog
import java.util.concurrent.TimeUnit

enum class MuteDuration(val millis: Long?, @StringRes val label: Int) {
    one_hour(3_600_000L, R.string.notify_mute_one_hour),
    eight_hours(28_800_000L, R.string.notify_mute_eight_hours),
    one_day(86_400_000L, R.string.notify_mute_one_day),
    always(null, R.string.notify_mute_always),
}

object ThreadMute {
    private const val prefs_name = "aster_notify_mute"
    private const val key_prefix = "until_"
    private const val work_prefix = "thread_unmute_"
    internal const val key_thread_id = "thread_id"

    fun expiry_for(duration: MuteDuration, now: Long): Long? = duration.millis?.let { now + it }

    fun is_expired(until: Long?, now: Long): Boolean = until != null && until <= now

    fun muted_until(context: Context, thread_id: Long): Long? {
        val value = prefs(context).getLong(key(thread_id), 0L)
        return value.takeIf { it > 0L }
    }

    suspend fun set(context: Context, thread_id: Long, duration: MuteDuration) {
        if (thread_id <= 0) return
        val app = context.applicationContext
        val until = expiry_for(duration, System.currentTimeMillis())
        val editor = prefs(app).edit()
        if (until == null) editor.remove(key(thread_id)) else editor.putLong(key(thread_id), until)
        editor.apply()
        SmsGraph.from(app).thread_prefs.set_muted(thread_id, true)
        val work = WorkManager.getInstance(app)
        if (until == null) {
            work.cancelUniqueWork(work_name(thread_id))
        } else {
            val request = OneTimeWorkRequestBuilder<ThreadUnmuteWorker>()
                .setInitialDelay(until - System.currentTimeMillis(), TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(key_thread_id to thread_id))
                .build()
            work.enqueueUniqueWork(work_name(thread_id), ExistingWorkPolicy.REPLACE, request)
        }
    }

    suspend fun clear(context: Context, thread_id: Long) {
        if (thread_id <= 0) return
        val app = context.applicationContext
        prefs(app).edit().remove(key(thread_id)).apply()
        WorkManager.getInstance(app).cancelUniqueWork(work_name(thread_id))
        SmsGraph.from(app).thread_prefs.set_muted(thread_id, false)
    }

    internal fun forget(context: Context, thread_id: Long) {
        prefs(context).edit().remove(key(thread_id)).apply()
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(prefs_name, Context.MODE_PRIVATE)

    private fun key(thread_id: Long) = "$key_prefix$thread_id"

    private fun work_name(thread_id: Long) = "$work_prefix$thread_id"
}

class ThreadUnmuteWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val thread_id = inputData.getLong(ThreadMute.key_thread_id, -1L)
        if (thread_id <= 0) return Result.success()
        val until = ThreadMute.muted_until(applicationContext, thread_id) ?: return Result.success()
        if (!ThreadMute.is_expired(until, System.currentTimeMillis())) return Result.success()
        return try {
            ThreadMute.forget(applicationContext, thread_id)
            SmsGraph.from(applicationContext).thread_prefs.set_muted(thread_id, false)
            Result.success()
        } catch (e: RuntimeException) {
            SafeLog.w("timed unmute failed: ${e.javaClass.simpleName}")
            Result.retry()
        }
    }
}
