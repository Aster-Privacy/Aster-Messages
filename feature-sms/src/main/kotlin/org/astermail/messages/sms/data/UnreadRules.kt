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

import org.astermail.messages.sms.util.addresses_match
import org.astermail.messages.sms.util.comparison_key

const val mms_type_notification_ind = 130
const val mms_type_retrieve_conf = 132
const val unread_mms_types = "$mms_type_notification_ind,$mms_type_retrieve_conf"
const val sms_type_inbox = 1
const val mms_box_inbox = 1

fun sms_counts_as_unread(read: Int, type: Int): Boolean = read == 0 && type == sms_type_inbox

fun mms_counts_as_unread(read: Int, box: Int, m_type: Int): Boolean =
    read == 0 && box == mms_box_inbox && (m_type == mms_type_notification_ind || m_type == mms_type_retrieve_conf)

fun tally_unread(thread_ids: Iterable<Long>): Map<Long, Int> {
    val out = HashMap<Long, Int>()
    thread_ids.forEach { id -> if (id > 0) out[id] = (out[id] ?: 0) + 1 }
    return out
}

class UnreadRow(val thread_id: Long, val date_ms: Long)

const val sms_outgoing_types = "2,4,5,6"
const val mms_outgoing_boxes = "2,4,5"

fun unread_after_reply(incoming: List<UnreadRow>, last_outgoing_ms: Map<Long, Long>): Map<Long, Int> {
    val out = HashMap<Long, Int>()
    incoming.forEach { row ->
        if (row.thread_id <= 0) return@forEach
        val replied = last_outgoing_ms[row.thread_id]
        if (replied == null || row.date_ms > replied) out[row.thread_id] = (out[row.thread_id] ?: 0) + 1
    }
    return out
}

fun inbound_mms_others(
    to: List<String>,
    cc: List<String>,
    self_numbers: Collection<String> = emptyList(),
    from: String? = null,
): List<String> {
    val lists_self = (to + cc).any { candidate -> self_numbers.any { addresses_match(candidate, it) } }
    val implied_self = if (lists_self) null else to.singleOrNull()?.let { address_identity(it) }
    val sender = from?.takeIf { it.isNotBlank() }
    return (to + cc)
        .filter { it.isNotEmpty() }
        .filter { address_identity(it) != implied_self }
        .filter { candidate -> self_numbers.none { addresses_match(candidate, it) } }
        .filter { candidate -> sender == null || !addresses_match(candidate, sender) }
        .distinctBy { address_identity(it) }
}

private fun address_identity(address: String): String = comparison_key(address).ifEmpty { address.trim().lowercase() }

fun retrieved_mms_thread(placeholder_thread: Long?, other_recipient_count: Int, lookup: () -> Long?): Long? {
    val placeholder = placeholder_thread?.takeIf { it > 0 }
    if (placeholder != null && other_recipient_count == 0) return placeholder
    return lookup() ?: placeholder
}
