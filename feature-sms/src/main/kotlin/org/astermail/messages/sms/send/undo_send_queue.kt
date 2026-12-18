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

import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.astermail.messages.sms.util.SafeLog
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

@Immutable
@Serializable
data class OutgoingRequest(
    val recipients: List<String>,
    val text: String?,
    val attachments: List<String> = emptyList(),
    val sub_id: Int = -1,
    val thread_id: Long = 0L,
    val subject: String? = null,
    val delivery_report: Boolean = false,
) {
    val is_empty: Boolean
        get() = text.isNullOrBlank() && attachments.isEmpty()
}

@Immutable
data class PendingSend(
    val token: Long,
    val request: OutgoingRequest,
    val dispatch_at: Long,
)

sealed class UndoOutcome {
    data class Dispatched(val token: Long, val result: SendResult) : UndoOutcome()
    data class Undone(val token: Long, val request: OutgoingRequest) : UndoOutcome()
}

class UndoTicket internal constructor(
    val token: Long,
    val dispatch_at: Long,
    private val outcome: CompletableDeferred<UndoOutcome>,
) {
    suspend fun await(): UndoOutcome = outcome.await()
}

@Serializable
data class UndoJournalEntry(
    val token: Long,
    val dispatch_at: Long,
    val request: OutgoingRequest,
)

interface UndoJournal {
    fun put(entry: UndoJournalEntry)
    fun remove(token: Long)
    fun all(): List<UndoJournalEntry>
}

class MemoryUndoJournal : UndoJournal {
    private val entries = ConcurrentHashMap<Long, UndoJournalEntry>()
    override fun put(entry: UndoJournalEntry) {
        entries[entry.token] = entry
    }
    override fun remove(token: Long) {
        entries.remove(token)
    }
    override fun all(): List<UndoJournalEntry> = entries.values.sortedBy { it.dispatch_at }
}

class PrefsUndoJournal(private val prefs: SharedPreferences) : UndoJournal {
    private val json = Json { ignoreUnknownKeys = true }

    override fun put(entry: UndoJournalEntry) {
        prefs.edit().putString(entry.token.toString(), json.encodeToString(UndoJournalEntry.serializer(), entry)).commit()
    }

    override fun remove(token: Long) {
        prefs.edit().remove(token.toString()).commit()
    }

    override fun all(): List<UndoJournalEntry> = prefs.all.values.mapNotNull { raw ->
        try {
            (raw as? String)?.let { json.decodeFromString(UndoJournalEntry.serializer(), it) }
        } catch (e: SerializationException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }.sortedBy { it.dispatch_at }

    fun clear() {
        prefs.edit().clear().commit()
    }
}

class UndoSendQueue(
    private val scope: CoroutineScope,
    private val journal: UndoJournal,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineContext = EmptyCoroutineContext,
    private val dispatch: suspend (OutgoingRequest) -> SendResult,
) {
    private class Entry(
        val pending: PendingSend,
        val claimed: AtomicBoolean,
        val go: CompletableDeferred<Unit>,
        val outcome: CompletableDeferred<UndoOutcome>,
    )

    private val entries = ConcurrentHashMap<Long, Entry>()
    private val recovery = Mutex()
    private val settled: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    private val next_token = AtomicLong(clock())
    private val _pending = MutableStateFlow<List<PendingSend>>(emptyList())

    val pending: StateFlow<List<PendingSend>> = _pending.asStateFlow()

    fun submit(request: OutgoingRequest, window_ms: Long): UndoTicket {
        val token = next_token.incrementAndGet()
        val window = window_ms.coerceAtLeast(0L)
        val pending_send = PendingSend(token, request, clock() + window)
        val outcome = CompletableDeferred<UndoOutcome>()
        val entry = Entry(pending_send, AtomicBoolean(false), CompletableDeferred(), outcome)
        if (window > 0L) {
            entries[token] = entry
            _pending.update { it + pending_send }
        }
        scope.launch {
            if (window > 0L) {
                write_journal(UndoJournalEntry(token, pending_send.dispatch_at, request))
                try {
                    withTimeoutOrNull(window) { entry.go.await() }
                } catch (e: CancellationException) {
                    if (!entry.go.isCancelled) throw e
                }
            }
            if (!entry.claimed.compareAndSet(false, true)) {
                if (window > 0L) remove_journal(token)
                return@launch
            }
            if (window > 0L) {
                settled.add(token)
                remove_journal(token)
            }
            finish_pending(token)
            val result = try {
                withContext(NonCancellable) { dispatch(request) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SafeLog.w("undoable send failed", e)
                SendResult.Failed(reason_error)
            }
            outcome.complete(UndoOutcome.Dispatched(token, result))
        }
        return UndoTicket(token, pending_send.dispatch_at, outcome)
    }

    fun undo(token: Long): OutgoingRequest? {
        val entry = entries[token] ?: return null
        if (!entry.claimed.compareAndSet(false, true)) return null
        settled.add(token)
        finish_pending(token)
        entry.go.cancel()
        remove_journal(token)
        entry.outcome.complete(UndoOutcome.Undone(token, entry.pending.request))
        return entry.pending.request
    }

    fun recover(handler: suspend (UndoJournalEntry) -> Boolean) {
        scope.launch { recover_now(handler) }
    }

    suspend fun recover_now(handler: suspend (UndoJournalEntry) -> Boolean) = recovery.withLock {
        val leftovers = try {
            withContext(io) { journal.all() }
        } catch (e: RuntimeException) {
            SafeLog.w("undo journal unreadable", e)
            emptyList()
        }
        leftovers.forEach { entry ->
            if (entries.containsKey(entry.token) || settled.contains(entry.token)) return@forEach
            try {
                withContext(NonCancellable) {
                    if (handler(entry)) remove_journal(entry.token)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SafeLog.w("undo journal recovery failed", e)
            }
        }
        if (leftovers.isNotEmpty()) SafeLog.d("recovered ${leftovers.size} unsent message(s)")
    }

    private fun finish_pending(token: Long) {
        entries.remove(token)
        _pending.update { list -> list.filterNot { it.token == token } }
    }

    private fun write_journal(entry: UndoJournalEntry) {
        try {
            journal.put(entry)
        } catch (e: RuntimeException) {
            SafeLog.w("undo journal write failed", e)
        }
    }

    private fun remove_journal(token: Long) {
        try {
            journal.remove(token)
        } catch (e: RuntimeException) {
            SafeLog.w("undo journal remove failed", e)
        }
    }

    companion object {
        const val reason_error = "error"
    }
}
