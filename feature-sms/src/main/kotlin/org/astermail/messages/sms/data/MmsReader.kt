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

import org.astermail.messages.sms.model.Message

class MessagePage(val messages: List<Message>, val complete: Boolean)

interface MmsReader {
    fun messages(thread_id: Long): List<Message>

    fun recent_messages(thread_id: Long, limit: Int): MessagePage {
        val all = messages(thread_id)
        return MessagePage(all.takeLast(limit), all.size <= limit)
    }

    fun messages_before(thread_id: Long, before_date: Long, before_id: Long, limit: Int): MessagePage {
        val older = messages(thread_id).filter { it.date < before_date || (it.date == before_date && it.id < before_id) }
        return MessagePage(older.takeLast(limit), older.size <= limit)
    }
}

fun mms_before_selection(before_date_ms: Long, before_id: Long): Pair<String, Array<String>> {
    val seconds = Math.floorDiv(before_date_ms, 1000L)
    return if (Math.floorMod(before_date_ms, 1000L) != 0L) {
        "date<=?" to arrayOf(seconds.toString())
    } else {
        "(date<? OR (date=? AND _id<?))" to arrayOf(seconds.toString(), seconds.toString(), before_id.toString())
    }
}

fun sms_before_selection(before_date_ms: Long, before_id: Long): Pair<String, Array<String>> =
    "(date<? OR (date=? AND _id<?))" to arrayOf(before_date_ms.toString(), before_date_ms.toString(), before_id.toString())
