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

package org.astermail.messages.sms.local

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.model.message_key
import org.astermail.messages.sms.util.SafeLog

class StarredRepository(private val dao: StarredMessageDao) {
    fun keys(): Flow<Set<String>> = dao.keys()
        .map { it.toSet() }
        .distinctUntilChanged()
        .catch { error ->
            SafeLog.w("starred read failed", error)
            emit(emptySet())
        }
        .flowOn(Dispatchers.IO)

    fun thread_keys(thread_id: Long): Flow<Set<String>> = dao.thread_keys(thread_id)
        .map { it.toSet() }
        .distinctUntilChanged()
        .catch { error ->
            SafeLog.w("starred read failed", error)
            emit(emptySet())
        }
        .flowOn(Dispatchers.IO)

    fun starred_messages(): Flow<List<StarredMessageEntity>> = dao.all()
        .catch { error ->
            SafeLog.w("starred read failed", error)
            emit(emptyList())
        }
        .flowOn(Dispatchers.IO)

    suspend fun is_starred(message: Message): Boolean = withContext(Dispatchers.IO) {
        try {
            dao.count(message.key) > 0
        } catch (e: RuntimeException) {
            SafeLog.w("starred read failed", e)
            false
        }
    }

    suspend fun set_starred(message: Message, starred: Boolean): Boolean = withContext(Dispatchers.IO + NonCancellable) {
        try {
            if (starred) {
                dao.upsert(
                    StarredMessageEntity(
                        message_key = message_key(message.id, message.is_mms),
                        thread_id = message.thread_id,
                        message_id = message.id,
                        is_mms = message.is_mms,
                        date = message.date,
                        starred_at = System.currentTimeMillis(),
                    ),
                )
            } else {
                dao.delete(message_key(message.id, message.is_mms))
            }
            true
        } catch (e: RuntimeException) {
            SafeLog.w("starred write failed", e)
            false
        }
    }

    suspend fun toggle(message: Message): Boolean {
        val next = !is_starred(message)
        set_starred(message, next)
        return next
    }

    suspend fun forget_thread(thread_id: Long) = withContext(Dispatchers.IO + NonCancellable) {
        try {
            dao.delete_thread(thread_id)
        } catch (e: RuntimeException) {
            SafeLog.w("starred write failed", e)
        }
    }

    suspend fun forget(message_key: String) = withContext(Dispatchers.IO + NonCancellable) {
        try {
            dao.delete(message_key)
        } catch (e: RuntimeException) {
            SafeLog.w("starred write failed", e)
        }
    }

    suspend fun key_set(): Set<String> = withContext(Dispatchers.IO) {
        try {
            dao.key_list().toSet()
        } catch (e: RuntimeException) {
            SafeLog.w("starred read failed", e)
            emptySet()
        }
    }
}
