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
import android.content.SharedPreferences
import android.provider.Settings
import android.provider.Telephony
import android.telephony.ServiceState
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import org.astermail.android.design.feedback.AsterFeedback
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.model.MessageBox
import org.astermail.messages.sms.util.SafeLog
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object RetryPolicy {
    const val max_attempts_no_service = 5
    const val max_attempts_generic = 1
    const val base_delay_ms = 30_000L
    const val max_delay_ms = 30 * 60_000L
    const val max_age_ms = 6 * 60 * 60_000L
    const val max_service_waits = 38

    fun max_attempts(error_code: Int): Int = when (error_code) {
        SmsSender.error_code_radio_off, SmsSender.error_code_no_service -> max_attempts_no_service
        SmsSender.error_code_generic -> max_attempts_generic
        else -> 0
    }

    fun is_transient(error_code: Int): Boolean = max_attempts(error_code) > 0

    fun should_auto_retry(error_code: Int, attempts: Int, failed_age_ms: Long): Boolean =
        attempts < max_attempts(error_code) && failed_age_ms in 0..max_age_ms

    fun is_within_age(failed_at: Long, now: Long): Boolean = now - failed_at in 0..max_age_ms

    fun delay_ms(attempt: Int): Long {
        val shift = attempt.coerceIn(0, 16)
        return (base_delay_ms shl shift).coerceAtMost(max_delay_ms)
    }
}

class DispatchGuard {
    private val in_flight = ConcurrentHashMap.newKeySet<Long>()

    fun try_acquire(message_id: Long): Boolean = in_flight.add(message_id)

    fun release(message_id: Long) {
        in_flight.remove(message_id)
    }

    fun is_busy(message_id: Long): Boolean = message_id in in_flight

    inline fun <T> with_lock(message_id: Long, busy: T, block: () -> T): T {
        if (!try_acquire(message_id)) return busy
        return try {
            block()
        } finally {
            release(message_id)
        }
    }
}

data class RetryEntry(val attempts: Int, val first_failed_at: Long)

interface RetryLedgerStore {
    fun read(message_id: Long): RetryEntry?
    fun write(message_id: Long, entry: RetryEntry)
    fun remove(message_id: Long)
    fun prune(before: Long)
}

class MemoryRetryLedgerStore : RetryLedgerStore {
    private val entries = ConcurrentHashMap<Long, RetryEntry>()
    override fun read(message_id: Long): RetryEntry? = entries[message_id]
    override fun write(message_id: Long, entry: RetryEntry) {
        entries[message_id] = entry
    }
    override fun remove(message_id: Long) {
        entries.remove(message_id)
    }
    override fun prune(before: Long) {
        entries.entries.removeIf { it.value.first_failed_at < before }
    }
}

class PrefsRetryLedgerStore(private val prefs: SharedPreferences) : RetryLedgerStore {
    override fun read(message_id: Long): RetryEntry? = decode(prefs.getString(message_id.toString(), null))

    override fun write(message_id: Long, entry: RetryEntry) {
        prefs.edit().putString(message_id.toString(), "${entry.attempts},${entry.first_failed_at}").apply()
    }

    override fun remove(message_id: Long) {
        prefs.edit().remove(message_id.toString()).apply()
    }

    override fun prune(before: Long) {
        val stale = prefs.all.filter { (_, raw) -> (decode(raw as? String)?.first_failed_at ?: 0L) < before }.keys
        if (stale.isEmpty()) return
        prefs.edit().apply { stale.forEach { remove(it) } }.apply()
    }

    private fun decode(raw: String?): RetryEntry? {
        val parts = raw?.split(',') ?: return null
        if (parts.size != 2) return null
        val attempts = parts[0].toIntOrNull() ?: return null
        val first = parts[1].toLongOrNull() ?: return null
        return RetryEntry(attempts, first)
    }
}

class RetryLedger(private val store: RetryLedgerStore, private val clock: () -> Long = System::currentTimeMillis) {
    @Synchronized
    fun plan(message_id: Long, error_code: Int): Long? {
        val now = clock()
        store.prune(now - (2 * RetryPolicy.max_age_ms))
        val entry = store.read(message_id) ?: RetryEntry(0, now)
        if (!RetryPolicy.should_auto_retry(error_code, entry.attempts, now - entry.first_failed_at)) return null
        store.write(message_id, entry.copy(attempts = entry.attempts + 1))
        return RetryPolicy.delay_ms(entry.attempts)
    }

    @Synchronized
    fun attempts(message_id: Long): Int = store.read(message_id)?.attempts ?: 0

    @Synchronized
    fun first_failed_at(message_id: Long): Long? = store.read(message_id)?.first_failed_at

    @Synchronized
    fun clear(message_id: Long) = store.remove(message_id)
}

object ServiceAvailability {
    internal fun can_send(airplane: Boolean, satellite: SatelliteSmsState, state: Int?): Boolean? = when {
        airplane || state == ServiceState.STATE_POWER_OFF || state == ServiceState.STATE_EMERGENCY_ONLY -> false
        satellite == SatelliteSmsState.available -> true
        satellite == SatelliteSmsState.restricted -> false
        state == ServiceState.STATE_IN_SERVICE -> true
        state == ServiceState.STATE_OUT_OF_SERVICE -> false
        else -> null
    }

    fun check(context: Context, sub_id: Int): Boolean? {
        val airplane = airplane_mode(context)
        if (airplane) return false
        return try {
            val base = context.getSystemService(TelephonyManager::class.java) ?: return null
            val resolved = if (sub_id >= 0) sub_id else SubscriptionManager.getDefaultSmsSubscriptionId()
            val manager = if (resolved >= 0) base.createForSubscriptionId(resolved) else base
            val state = if (android.os.Build.VERSION.SDK_INT >= 33) {
                manager.getServiceState(TelephonyManager.INCLUDE_LOCATION_DATA_NONE)
            } else manager.serviceState
            can_send(airplane, satellite_sms_state(context, resolved, state), state?.state)
        } catch (e: SecurityException) {
            SafeLog.w("service state denied", e)
            null
        } catch (e: RuntimeException) {
            SafeLog.w("service state unavailable", e)
            null
        }
    }

    private fun airplane_mode(context: Context): Boolean =
        Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
}

object SendRetry {
    private const val prefs_name = "send_retry_ledger"
    private const val work_prefix = "sms_auto_retry_"

    @Volatile
    private var ledger_instance: RetryLedger? = null

    private val scheduled = ConcurrentHashMap.newKeySet<Long>()

    fun ledger(context: Context): RetryLedger = ledger_instance ?: synchronized(this) {
        ledger_instance ?: RetryLedger(
            PrefsRetryLedgerStore(context.applicationContext.getSharedPreferences(prefs_name, Context.MODE_PRIVATE)),
        ).also { ledger_instance = it }
    }

    fun work_name(message_id: Long): String = work_prefix + message_id

    @Synchronized
    fun on_send_failed(context: Context, message_id: Long, error_code: Int): Boolean {
        if (message_id <= 0) return false
        if (message_id in scheduled) return true
        val delay = ledger(context).plan(message_id, error_code) ?: return false
        val request = OneTimeWorkRequestBuilder<SendRetryWorker>()
            .setInputData(workDataOf(SendRetryWorker.key_message_id to message_id))
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setBackoffCriteria(BackoffPolicy.LINEAR, RetryPolicy.base_delay_ms, TimeUnit.MILLISECONDS)
            .addTag(work_tag)
            .build()
        return try {
            WorkManager.getInstance(context).enqueueUniqueWork(work_name(message_id), ExistingWorkPolicy.REPLACE, request)
            scheduled.add(message_id)
            SafeLog.d("auto retry $message_id in ${delay}ms")
            true
        } catch (e: IllegalStateException) {
            SafeLog.w("auto retry enqueue failed", e)
            false
        }
    }

    fun release(message_id: Long) {
        scheduled.remove(message_id)
    }

    fun cancel(context: Context, message_id: Long) {
        scheduled.remove(message_id)
        try {
            WorkManager.getInstance(context).cancelUniqueWork(work_name(message_id))
        } catch (e: IllegalStateException) {
            SafeLog.w("auto retry cancel failed", e)
        }
    }

    fun forget(context: Context, message_id: Long) {
        cancel(context, message_id)
        ledger(context).clear(message_id)
    }

    const val work_tag = "sms_auto_retry"
}

class SatelliteTimeoutWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getLong(key_id, -1L)
        if (id <= 0) return Result.failure()
        val graph = SmsGraph.from(applicationContext)
        if (!graph.sender.is_default_sms_app()) return Result.success()
        val started = graph.repository.satellite_start(id)
        if (started <= 0L) return Result.success()
        val message = graph.repository.message_by_id(id) ?: return Result.success()
        if (message.box != MessageBox.outbox || message.date > started) return Result.success()
        if (message.satellite_pending) return Result.retry()
        graph.repository.update_sms_type(id, Telephony.Sms.MESSAGE_TYPE_FAILED, SmsSender.error_code_timeout, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
        graph.conversations.refresh()
        return Result.success()
    }

    companion object {
        private const val key_id = "message_id"

        fun schedule(context: Context, id: Long) {
            try {
                val request = OneTimeWorkRequestBuilder<SatelliteTimeoutWorker>()
                    .setInputData(workDataOf(key_id to id))
                    .setInitialDelay(SmsRepository.satellite_wait_ms, TimeUnit.MILLISECONDS)
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork("satellite_timeout_$id", ExistingWorkPolicy.REPLACE, request)
            } catch (e: IllegalStateException) {
                SafeLog.w("satellite timeout unavailable", e)
            }
        }
    }
}

class SendRetryWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val message_id = inputData.getLong(key_message_id, -1L)
        if (message_id <= 0) return Result.failure()
        SendRetry.release(message_id)
        val graph = SmsGraph.from(applicationContext)
        graph.role.refresh()
        if (!graph.role.state.value.is_default) return Result.success()
        val message = graph.repository.message_by_id(message_id) ?: return Result.success()
        if (message.box != MessageBox.failed && message.box != MessageBox.queued) return Result.success()
        val ledger = SendRetry.ledger(applicationContext)
        val failed_at = ledger.first_failed_at(message_id) ?: message.date
        if (!RetryPolicy.is_within_age(failed_at, System.currentTimeMillis())) {
            ledger.clear(message_id)
            give_up(graph, message_id)
            return Result.success()
        }
        when (ServiceAvailability.check(applicationContext, message.sub_id)) {
            false -> {
                if (runAttemptCount < RetryPolicy.max_service_waits) return Result.retry()
                give_up(graph, message_id)
                return Result.success()
            }
            else -> Unit
        }
        val resent = graph.sender.retry(message_id, automatic = true)
        if (resent) graph.conversations.refresh() else give_up(graph, message_id)
        return Result.success()
    }

    private fun give_up(graph: SmsGraph, message_id: Long) {
        val current = graph.repository.message_by_id(message_id) ?: return
        if (current.box != MessageBox.failed) return
        AsterFeedback.message_failed("sms:$message_id")
        graph.notifier.notify_send_failed(current)
    }

    companion object {
        const val key_message_id = "message_id"
    }
}
