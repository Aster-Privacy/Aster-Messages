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

package org.astermail.messages.sms.recycle

interface recycle_entry_store {
    fun ids(): Set<String>
    fun delete_all(ids: Collection<String>)
    fun remove_files(id: String)
}

data class recycle_delete_result(
    val requested: Int,
    val deleted: Int,
    val already_gone: Int,
    val failed: Boolean,
) {
    val gone: Int get() = if (failed) 0 else deleted + already_gone
}

fun recycle_delete_all(store: recycle_entry_store, ids: Collection<String>): recycle_delete_result {
    val requested = ids.filter(RecycleRules::is_valid_id).distinct()
    if (requested.isEmpty()) return recycle_delete_result(0, 0, 0, failed = false)
    val present = try {
        store.ids()
    } catch (e: RuntimeException) {
        return recycle_delete_result(requested.size, 0, 0, failed = true)
    }
    val targets = requested.filter { it in present }
    try {
        if (targets.isNotEmpty()) store.delete_all(targets)
    } catch (e: RuntimeException) {
        return recycle_delete_result(requested.size, 0, 0, failed = true)
    }
    targets.forEach { id ->
        try {
            store.remove_files(id)
        } catch (e: RuntimeException) {
            Unit
        }
    }
    return recycle_delete_result(requested.size, targets.size, requested.size - targets.size, failed = false)
}

object recycle_selection {
    fun <T> all(live: Collection<T>): Set<T> = live.toHashSet()

    fun <T> can_select_all(selected: Set<T>, live: Collection<T>): Boolean = live.any { it !in selected }

    fun <T> toggle_all(selected: Set<T>, live: Collection<T>): Set<T> =
        if (can_select_all(selected, live)) selected + live else selected - live.toHashSet()

    fun <T> prune(selected: Set<T>, live: Collection<T>?): Set<T> {
        if (live == null || selected.isEmpty()) return selected
        val present = live.toHashSet()
        val kept = selected.filterTo(HashSet()) { it in present }
        return if (kept.size == selected.size) selected else kept
    }
}
