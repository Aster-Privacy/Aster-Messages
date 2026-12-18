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

package org.astermail.messages.sms.spam

import org.astermail.messages.sms.local.UnknownDecisionEntity
import org.astermail.messages.sms.util.normalize_address

object LegacyNumberKeys {
    private const val min_digits = 7
    private const val tail_digits = 9

    fun legacy_key(address: String): String {
        val normalized = normalize_address(address)
        if (normalized.isEmpty() || normalized.any { it.isLetter() }) return ""
        val digits = normalized.filter { it in '0'..'9' }
        return if (digits.length >= min_digits) digits.takeLast(tail_digits) else ""
    }

    fun is_legacy_key(key: String): Boolean = key.length in min_digits..tail_digits && key.all { it in '0'..'9' }

    fun index(recipients: Collection<String>, new_key: (String) -> String): Map<String, Set<String>> {
        val out = LinkedHashMap<String, LinkedHashSet<String>>()
        for (address in recipients) {
            val old = legacy_key(address)
            if (old.isEmpty()) continue
            val fresh = new_key(address)
            if (fresh.isEmpty()) continue
            out.getOrPut(old) { LinkedHashSet() } += fresh
        }
        for (fresh in out.values.flatten().toList()) {
            if (is_legacy_key(fresh)) out.getOrPut(fresh) { LinkedHashSet() } += fresh
        }
        return out
    }

    fun rewrite(keys: Collection<String>, index: Map<String, Set<String>>): List<String> {
        val out = LinkedHashSet<String>()
        for (key in keys) {
            if (key.isEmpty()) continue
            if (!is_legacy_key(key)) {
                out += key
                continue
            }
            index[key]?.let { out += it }
        }
        return out.toList()
    }

    fun resolve_lists(not_spam: List<String>, marked_spam: List<String>): Pair<List<String>, List<String>> {
        val allowed = not_spam.toSet()
        return not_spam to marked_spam.filter { it !in allowed }
    }

    fun rewrite_decisions(rows: List<UnknownDecisionEntity>, index: Map<String, Set<String>>): List<UnknownDecisionEntity> {
        val out = LinkedHashMap<String, UnknownDecisionEntity>()
        for (row in rows) {
            if (row.address.isNotEmpty() && !is_legacy_key(row.address)) out[row.address] = row
        }
        for (row in rows) {
            if (!is_legacy_key(row.address)) continue
            for (fresh in index[row.address].orEmpty()) {
                val current = out[fresh]
                if (current == null || row.updated_at > current.updated_at) {
                    out[fresh] = row.copy(address = fresh)
                }
            }
        }
        return out.values.toList()
    }
}
