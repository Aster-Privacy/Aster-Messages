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

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.SmsGraph

internal fun pending_delete_target.delete_thread_settled(thread_id: Long): Boolean =
    delete_thread(thread_id) || !thread_has_messages(thread_id)

internal suspend fun SmsGraph.delete_thread_now(thread_id: Long): Boolean {
    if (thread_id <= 0) return true
    val deleted = withContext(Dispatchers.IO) { repository.delete_thread_settled(thread_id) }
    if (deleted) {
        scheduled.cancel_thread(thread_id)
        notifier.forget_thread(thread_id)
    }
    return deleted
}
