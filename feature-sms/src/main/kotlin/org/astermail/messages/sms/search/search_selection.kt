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

package org.astermail.messages.sms.search

import org.astermail.messages.sms.data.pending_delete
import org.astermail.messages.sms.data.pending_delete_outcome
import org.astermail.messages.sms.data.pending_message_delete
import org.astermail.messages.sms.model.message_key

object search_selection {
    fun toggle(selected: Set<String>, key: String): Set<String> =
        if (key in selected) selected - key else selected + key

    fun can_select_all(selected: Set<String>, hits: List<MessageHit>): Boolean = hits.any { it.key !in selected }

    fun toggle_all(selected: Set<String>, hits: List<MessageHit>): Set<String> {
        val keys = hits.mapTo(HashSet()) { it.key }
        return if (can_select_all(selected, hits)) selected + keys else selected - keys
    }

    fun prune(selected: Set<String>, page: MessagePage?): Set<String> {
        if (page == null || selected.isEmpty()) return selected
        val live = page.hits.mapTo(HashSet()) { it.key }
        val kept = selected.filterTo(HashSet()) { it in live }
        return if (kept.size == selected.size) selected else kept
    }

    fun visible(page: MessagePage?, hidden: Set<String>): MessagePage? {
        if (page == null || hidden.isEmpty()) return page
        val hits = page.hits.filter { it.key !in hidden }
        if (hits.size == page.hits.size) return page
        return page.copy(hits = hits, total = (page.total - (page.hits.size - hits.size)).coerceAtLeast(hits.size))
    }

    fun targets(selected: Set<String>, hits: List<MessageHit>, requested_at: Long): List<pending_message_delete> =
        hits.asSequence()
            .filter { it.key in selected && it.message_id > 0 }
            .distinctBy { it.key }
            .map { pending_message_delete(it.message_id, it.is_mms, it.thread_id, requested_at) }
            .toList()

    fun pending_keys(entries: List<pending_delete>): Set<String> =
        entries.filterIsInstance<pending_message_delete>().mapTo(HashSet()) { message_key(it.id, it.is_mms) }
}

data class search_delete_result(
    val deleted: Set<String> = emptySet(),
    val restored: Set<String> = emptySet(),
    val retrying: Set<String> = emptySet(),
) {
    val failed: Boolean get() = restored.isNotEmpty()
}

class search_delete_flow(
    private val stage: (List<pending_message_delete>) -> Unit,
    private val commit: suspend (List<pending_delete>) -> pending_delete_outcome,
    private val forget: (Collection<String>) -> Unit,
) {
    suspend fun run(targets: List<pending_message_delete>): search_delete_result {
        if (targets.isEmpty()) return search_delete_result()
        stage(targets)
        val outcome = commit(targets)
        val deleted = search_selection.pending_keys(outcome.deleted)
        val retrying = search_selection.pending_keys(outcome.retrying)
        if (deleted.isNotEmpty()) forget(deleted)
        return search_delete_result(deleted = deleted, restored = outcome.restored_message_keys, retrying = retrying)
    }
}
