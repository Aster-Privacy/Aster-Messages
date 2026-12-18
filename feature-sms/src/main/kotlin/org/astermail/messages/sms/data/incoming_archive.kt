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

import android.net.Uri
import org.astermail.messages.sms.util.SafeLog

object IncomingArchive {
    fun desired_state(was_archived: Boolean, keep_archived: Boolean, blocked: Boolean): Boolean? = when {
        !was_archived -> null
        keep_archived || blocked -> true
        else -> false
    }

    fun is_archived(repository: SmsRepository, thread_id: Long): Boolean {
        if (thread_id <= 0) return false
        return repository.query(
            Uri.parse("content://mms-sms/conversations?simple=true"),
            arrayOf("_id", "archived"),
            "_id=?",
            arrayOf(thread_id.toString()),
            null,
        ) { cursor ->
            val column = cursor.getColumnIndex("archived")
            cursor.moveToFirst() && column >= 0 && !cursor.isNull(column) && cursor.getInt(column) == 1
        } ?: false
    }

    fun prior_state(repository: SmsRepository, address: String): Pair<Long, Boolean>? {
        val thread_id = repository.thread_id_for_address(address) ?: return null
        return thread_id to is_archived(repository, thread_id)
    }

    fun settle(repository: SmsRepository, thread_id: Long, was_archived: Boolean, keep_archived: Boolean, blocked: Boolean) {
        if (thread_id <= 0) return
        val desired = desired_state(was_archived, keep_archived, blocked) ?: return
        if (is_archived(repository, thread_id) == desired) return
        if (!repository.set_archived(thread_id, desired)) SafeLog.w("archive state not applied for thread $thread_id")
    }
}
