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

package org.astermail.messages.sms.linkpreview

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.astermail.messages.sms.util.SafeLog

internal class link_preview_queue<T : Any>(
    private val scope: CoroutineScope,
    max_parallel: Int,
    private val fetch: (url: String, is_current: () -> Boolean) -> T?,
    private val store: (url: String, result: T?) -> Unit,
    private val discard: (result: T) -> Unit,
) {
    private val lock = Any()
    private val permits = Semaphore(max_parallel)
    private val in_flight = HashMap<String, CompletableDeferred<T?>>()

    @Volatile
    private var generation = 0

    suspend fun load(url: String): T? {
        val fresh = CompletableDeferred<T?>()
        var queued_at = 0
        val existing = synchronized(lock) {
            queued_at = generation
            in_flight.putIfAbsent(url, fresh)
        }
        if (existing != null) return existing.await()
        val started_at = queued_at
        scope.launch {
            var result: T? = null
            try {
                result = run(url, started_at)
            } finally {
                synchronized(lock) { in_flight.remove(url, fresh) }
                fresh.complete(result)
            }
        }
        return fresh.await()
    }

    fun clear(clear_stored: () -> Unit) {
        synchronized(lock) {
            generation++
            in_flight.clear()
            clear_stored()
        }
    }

    private suspend fun run(url: String, queued_at: Int): T? {
        val is_current = { generation == queued_at }
        val result = try {
            permits.withPermit { if (is_current()) fetch(url, is_current) else null }
        } catch (e: RuntimeException) {
            SafeLog.w("link preview failed")
            null
        }
        return synchronized(lock) {
            if (is_current()) {
                store(url, result)
                result
            } else {
                if (result != null && !in_flight.containsKey(url)) discard(result)
                null
            }
        }
    }
}
