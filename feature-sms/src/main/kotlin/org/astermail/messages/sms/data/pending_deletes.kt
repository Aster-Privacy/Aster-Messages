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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.astermail.messages.sms.model.message_key
import org.astermail.messages.sms.util.SafeLog

interface pending_delete_store {
    fun read(): List<String>
    fun write(lines: List<String>)
}

class prefs_pending_delete_store(context: Context) : pending_delete_store {
    private val prefs = context.applicationContext.getSharedPreferences(prefs_name, Context.MODE_PRIVATE)

    override fun read(): List<String> =
        prefs.getString(entries_key, null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()

    override fun write(lines: List<String>) {
        prefs.edit().putString(entries_key, lines.joinToString("\n")).commit()
    }

    private companion object {
        const val prefs_name = "pending_deletes"
        const val entries_key = "entries"
    }
}

sealed interface pending_delete {
    val requested_at: Long
    val attempts: Int
    val identity: String
}

data class pending_thread_delete(
    val thread_id: Long,
    override val requested_at: Long,
    override val attempts: Int = 0,
) : pending_delete {
    override val identity: String get() = "t:$thread_id"
}

data class pending_message_delete(
    val id: Long,
    val is_mms: Boolean,
    val thread_id: Long,
    override val requested_at: Long,
    override val attempts: Int = 0,
) : pending_delete {
    override val identity: String get() = if (is_mms) "m:$id" else "s:$id"
}

internal fun encode_pending_delete(entry: pending_delete): String = when (entry) {
    is pending_thread_delete -> "t,${entry.thread_id},${entry.requested_at},${entry.attempts}"
    is pending_message_delete ->
        "m,${entry.id},${if (entry.is_mms) 1 else 0},${entry.thread_id},${entry.requested_at},${entry.attempts}"
}

internal fun decode_pending_delete(line: String): pending_delete? {
    val parts = line.trim().split(',')
    return when (parts.firstOrNull()) {
        "t" -> {
            if (parts.size != 4) return null
            val thread_id = parts[1].toLongOrNull() ?: return null
            val at = parts[2].toLongOrNull() ?: return null
            val attempts = parts[3].toIntOrNull() ?: return null
            pending_thread_delete(thread_id, at, attempts)
        }
        "m" -> {
            if (parts.size != 6) return null
            val id = parts[1].toLongOrNull() ?: return null
            val is_mms = when (parts[2]) {
                "1" -> true
                "0" -> false
                else -> return null
            }
            val thread_id = parts[3].toLongOrNull() ?: return null
            val at = parts[4].toLongOrNull() ?: return null
            val attempts = parts[5].toIntOrNull() ?: return null
            pending_message_delete(id, is_mms, thread_id, at, attempts)
        }
        else -> null
    }
}

class pending_delete_journal(private val store: pending_delete_store) {
    private val lock = Any()
    private var cache: LinkedHashMap<String, pending_delete>? = null

    private fun loaded(): LinkedHashMap<String, pending_delete> {
        cache?.let { return it }
        val read = try {
            store.read()
        } catch (e: RuntimeException) {
            SafeLog.w("pending delete journal read failed", e)
            emptyList()
        }
        val map = LinkedHashMap<String, pending_delete>()
        read.mapNotNull(::decode_pending_delete).forEach { map[it.identity] = it }
        cache = map
        return map
    }

    private fun persist(map: LinkedHashMap<String, pending_delete>) {
        try {
            store.write(map.values.map(::encode_pending_delete))
        } catch (e: RuntimeException) {
            SafeLog.w("pending delete journal write failed", e)
        }
    }

    fun entries(): List<pending_delete> = synchronized(lock) { loaded().values.toList() }

    fun is_empty(): Boolean = synchronized(lock) { loaded().isEmpty() }

    fun thread_ids(): Set<Long> = synchronized(lock) {
        loaded().values.filterIsInstance<pending_thread_delete>().mapTo(HashSet()) { it.thread_id }
    }

    fun add(items: Collection<pending_delete>) {
        if (items.isEmpty()) return
        synchronized(lock) {
            val map = loaded()
            items.forEach { map[it.identity] = it }
            persist(map)
        }
    }

    fun remove(items: Collection<pending_delete>) {
        if (items.isEmpty()) return
        synchronized(lock) {
            val map = loaded()
            var changed = false
            items.forEach { if (map.remove(it.identity) != null) changed = true }
            if (changed) persist(map)
        }
    }

    fun update(entry: pending_delete) {
        synchronized(lock) {
            val map = loaded()
            if (!map.containsKey(entry.identity)) return
            map[entry.identity] = entry
            persist(map)
        }
    }
}

interface pending_delete_target {
    fun received_since(thread_id: Long, since: Long): Boolean
    fun delete_thread(thread_id: Long): Boolean
    fun thread_has_messages(thread_id: Long): Boolean
    fun delete_message(id: Long, is_mms: Boolean): Boolean
    fun message_exists(id: Long, is_mms: Boolean): Boolean
}

data class pending_delete_outcome(
    val deleted: List<pending_delete> = emptyList(),
    val kept: List<pending_delete> = emptyList(),
    val failed: List<pending_delete> = emptyList(),
    val retrying: List<pending_delete> = emptyList(),
) {
    val deleted_threads: Set<Long>
        get() = deleted.filterIsInstance<pending_thread_delete>().mapTo(HashSet()) { it.thread_id }

    val kept_threads: Set<Long>
        get() = kept.filterIsInstance<pending_thread_delete>().mapTo(HashSet()) { it.thread_id }

    val failed_threads: Set<Long>
        get() = failed.filterIsInstance<pending_thread_delete>().mapTo(HashSet()) { it.thread_id }

    val restored_message_keys: Set<String>
        get() = (kept + failed).filterIsInstance<pending_message_delete>().mapTo(HashSet()) { message_key(it.id, it.is_mms) }

    val deleted_message_keys: Set<String>
        get() = deleted.filterIsInstance<pending_message_delete>().mapTo(HashSet()) { message_key(it.id, it.is_mms) }

    val touched_threads: Set<Long>
        get() = (deleted + kept + failed + retrying).mapTo(HashSet()) {
            when (it) {
                is pending_thread_delete -> it.thread_id
                is pending_message_delete -> it.thread_id
            }
        }

    val is_empty: Boolean get() = deleted.isEmpty() && kept.isEmpty() && failed.isEmpty() && retrying.isEmpty()
}

class pending_delete_runner(
    private val journal: pending_delete_journal,
    private val target: pending_delete_target,
    private val max_attempts: Int = default_max_attempts,
) {
    private val mutex = Mutex()

    suspend fun run(items: Collection<pending_delete>): pending_delete_outcome = mutex.withLock {
        val deleted = ArrayList<pending_delete>()
        val kept = ArrayList<pending_delete>()
        val failed = ArrayList<pending_delete>()
        val retrying = ArrayList<pending_delete>()
        val live = journal.entries().associateBy { it.identity }
        items.mapNotNull { live[it.identity] }.forEach { entry ->
            when (attempt(entry)) {
                step.deleted -> {
                    journal.remove(listOf(entry))
                    deleted.add(entry)
                }
                step.kept -> {
                    journal.remove(listOf(entry))
                    kept.add(entry)
                }
                step.failed -> {
                    val next = bump(entry)
                    if (next.attempts >= max_attempts) {
                        journal.remove(listOf(entry))
                        failed.add(entry)
                    } else {
                        journal.update(next)
                        retrying.add(next)
                    }
                }
            }
        }
        pending_delete_outcome(deleted, kept, failed, retrying)
    }

    suspend fun settle(items: Collection<pending_delete>): pending_delete_outcome {
        var outcome = run(items)
        var total = outcome.copy(retrying = emptyList())
        var rounds = 1
        while (outcome.retrying.isNotEmpty() && rounds < max_attempts) {
            outcome = run(outcome.retrying)
            total = pending_delete_outcome(
                deleted = total.deleted + outcome.deleted,
                kept = total.kept + outcome.kept,
                failed = total.failed + outcome.failed,
            )
            rounds++
        }
        return total.copy(retrying = outcome.retrying)
    }

    suspend fun replay(requested_before: Long): pending_delete_outcome =
        settle(journal.entries().filter { it.requested_at < requested_before })

    private enum class step { deleted, kept, failed }

    private fun attempt(entry: pending_delete): step = try {
        when (entry) {
            is pending_thread_delete -> when {
                target.received_since(entry.thread_id, entry.requested_at) -> step.kept
                target.delete_thread(entry.thread_id) -> step.deleted
                !target.thread_has_messages(entry.thread_id) -> step.deleted
                else -> step.failed
            }
            is pending_message_delete -> when {
                target.delete_message(entry.id, entry.is_mms) -> step.deleted
                !target.message_exists(entry.id, entry.is_mms) -> step.deleted
                else -> step.failed
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: RuntimeException) {
        SafeLog.w("pending delete failed", e)
        step.failed
    }

    private fun bump(entry: pending_delete): pending_delete = when (entry) {
        is pending_thread_delete -> entry.copy(attempts = entry.attempts + 1)
        is pending_message_delete -> entry.copy(attempts = entry.attempts + 1)
    }

    companion object {
        const val default_max_attempts = 3
    }
}
