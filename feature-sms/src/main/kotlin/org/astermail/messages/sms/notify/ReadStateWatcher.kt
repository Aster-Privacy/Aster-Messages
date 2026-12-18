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
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.astermail.messages.sms.util.SafeLog
import java.util.concurrent.atomic.AtomicBoolean

class ReadStateWatcher(
    private val context: Context,
    private val watched_threads: () -> Set<Long>,
    private val unread_counts: () -> Map<Long, Int>?,
    private val on_read: (Long) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val registered = AtomicBoolean(false)
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var pending: Job? = null

    private val observer = object : ContentObserver(main) {
        override fun onChange(self_change: Boolean) {
            schedule()
        }
    }

    fun ensure_watching() {
        if (!registered.compareAndSet(false, true)) return
        try {
            context.contentResolver.registerContentObserver(watch_uri, true, observer)
        } catch (e: SecurityException) {
            registered.set(false)
            SafeLog.w("read state observer denied")
        }
    }

    fun resume() {
        scope.launch {
            try {
                if (watched_threads().isEmpty()) return@launch
                ensure_watching()
                reconcile()
            } catch (e: RuntimeException) {
                SafeLog.w("read state resume failed: ${e.javaClass.simpleName}")
            }
        }
    }

    fun stop_if_idle() {
        if (watched_threads().isNotEmpty()) return
        if (!registered.compareAndSet(true, false)) return
        pending?.cancel()
        try {
            context.contentResolver.unregisterContentObserver(observer)
        } catch (e: RuntimeException) {
            SafeLog.w("read state observer release failed: ${e.javaClass.simpleName}")
        }
    }

    private fun schedule() {
        pending?.cancel()
        pending = scope.launch {
            delay(debounce_ms)
            reconcile()
        }
    }

    private fun reconcile() {
        val threads = watched_threads()
        if (threads.isEmpty()) {
            stop_if_idle()
            return
        }
        val counts = try {
            unread_counts()
        } catch (e: RuntimeException) {
            SafeLog.w("unread count failed: ${e.javaClass.simpleName}")
            null
        } ?: return
        threads_read_elsewhere(threads, counts).forEach(on_read)
    }

    companion object {
        private val watch_uri: Uri by lazy { Uri.parse("content://mms-sms/") }
        private const val debounce_ms = 400L

        fun threads_read_elsewhere(watched: Set<Long>, unread: Map<Long, Int>): List<Long> =
            watched.filter { (unread[it] ?: 0) <= 0 }
    }
}
